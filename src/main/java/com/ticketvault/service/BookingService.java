package com.ticketvault.service;

import com.ticketvault.domain.*;
import com.ticketvault.dto.BookingDtos.*;
import com.ticketvault.error.ApiException;
import com.ticketvault.error.SeatUnavailableException;
import com.ticketvault.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class BookingService {

    private static final Duration HOLD_WINDOW = Duration.ofMinutes(10);

    private final SeatRepository seatRepository;
    private final BookingRepository bookingRepository;
    private final EventRepository eventRepository;
    private final IdempotencyRepository idempotencyRepository;

    /**
     * Places a time-bound hold on the requested seats.
     *
     * Concurrency strategy
     * --------------------
     * Each Seat carries an @Version column. When two requests read the same
     * seat row (version = 3) and both try to flip it to HELD, Hibernate issues
     *     UPDATE seats SET status=?, version=4 WHERE id=? AND version=3
     * The first commit wins; the second updates 0 rows and Hibernate raises
     * OptimisticLockingFailureException. We surface that as HTTP 409.
     *
     * Why optimistic and not SELECT ... FOR UPDATE?
     * Contention is low in the common case (most seats are picked by one user
     * at a time) and optimistic locking holds no row locks, so a slow client
     * cannot block the rest of the venue. Pessimistic locking would serialise
     * every request touching a popular row and risks lock-wait timeouts under
     * a flash sale.
     *
     * REQUIRES_NEW + @Retryable: the retry must begin a fresh transaction,
     * because the failed one is already marked rollback-only and its entities
     * are stale.
     */
    @Retryable(
        retryFor = OptimisticLockingFailureException.class,
        maxAttempts = 3,
        backoff = @Backoff(delay = 40, multiplier = 2.0))
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public BookingResponse createBooking(Long userId,
                                         CreateBookingRequest request,
                                         String idempotencyKey) {

        // 1. Idempotency: a retried POST (flaky network, impatient user double-tap)
        //    must return the original booking rather than holding a second set of seats.
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            var existing = idempotencyRepository.findById(idempotencyKey);
            if (existing.isPresent()) {
                var record = existing.get();
                if (!record.getUserId().equals(userId)) {
                    throw new ApiException(HttpStatus.FORBIDDEN,
                            "Idempotency key belongs to another user");
                }
                log.info("Idempotent replay for key={} -> booking {}",
                        idempotencyKey, record.getBookingId());
                return toResponse(bookingRepository.findById(record.getBookingId())
                        .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                                "Dangling idempotency record")));
            }
        }

        var event = eventRepository.findById(request.eventId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Event not found"));

        if (event.getStartsAt().isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Event has already started");
        }

        // 2. Load the requested seats, scoped to the event so a caller cannot
        //    mix seat ids across events.
        List<Seat> seats = seatRepository.findAllByIdsAndEvent(request.seatIds(), event.getId());
        if (seats.size() != request.seatIds().size()) {
            throw new ApiException(HttpStatus.NOT_FOUND,
                    "One or more seats do not exist for this event");
        }

        // 3. Validate availability. A HELD seat whose hold has lapsed is treated
        //    as available — this makes the system correct even if the sweeper job
        //    is lagging, rather than depending on it for correctness.
        Instant now = Instant.now();
        for (Seat seat : seats) {
            boolean freeable = seat.getStatus() == SeatStatus.AVAILABLE
                    || (seat.getStatus() == SeatStatus.HELD
                        && seat.getHoldExpiresAt() != null
                        && seat.getHoldExpiresAt().isBefore(now));
            if (!freeable) {
                throw new SeatUnavailableException(
                        "Seat " + seat.getLabel() + " is no longer available");
            }
        }

        int total = seats.stream().mapToInt(Seat::getPriceCents).sum();

        Booking booking = bookingRepository.save(Booking.builder()
                .userId(userId)
                .eventId(event.getId())
                .status(BookingStatus.PENDING)
                .totalCents(total)
                .createdAt(now)
                .expiresAt(now.plus(HOLD_WINDOW))
                .build());

        // 4. Flip the seats. This is where the optimistic lock fires on conflict.
        for (Seat seat : seats) {
            seat.setStatus(SeatStatus.HELD);
            seat.setBookingId(booking.getId());
            seat.setHoldExpiresAt(now.plus(HOLD_WINDOW));
        }
        seatRepository.saveAll(seats);
        seatRepository.flush();   // force the UPDATEs now so the conflict is
                                  // raised inside this method, not at commit time

        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            idempotencyRepository.save(IdempotencyRecord.builder()
                    .key(idempotencyKey)
                    .userId(userId)
                    .bookingId(booking.getId())
                    .createdAt(now)
                    .build());
        }

        log.info("Held {} seat(s) for user {} under booking {}",
                seats.size(), userId, booking.getId());
        return toResponse(booking, seats);
    }

    /** Simulates a successful payment callback and converts HELD -> BOOKED. */
    @Transactional
    public BookingResponse confirmBooking(Long userId, Long bookingId) {
        Booking booking = loadOwned(userId, bookingId);

        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            return toResponse(booking);   // confirming twice is a no-op, not an error
        }
        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Booking is " + booking.getStatus() + " and cannot be confirmed");
        }
        if (booking.getExpiresAt().isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.GONE, "Hold expired; please rebook");
        }

        List<Seat> seats = seatRepository.findByBookingId(bookingId);
        for (Seat seat : seats) {
            seat.setStatus(SeatStatus.BOOKED);
            seat.setHoldExpiresAt(null);
        }
        seatRepository.saveAll(seats);

        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setExpiresAt(null);
        return toResponse(bookingRepository.save(booking), seats);
    }

    @Transactional
    public BookingResponse cancelBooking(Long userId, Long bookingId) {
        Booking booking = loadOwned(userId, bookingId);

        if (booking.getStatus() == BookingStatus.CANCELLED) {
            return toResponse(booking);
        }
        releaseSeatsOf(bookingId);
        booking.setStatus(BookingStatus.CANCELLED);
        booking.setExpiresAt(null);
        return toResponse(bookingRepository.save(booking));
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> myBookings(Long userId) {
        return bookingRepository.findByUserIdOrderByCreatedAtDesc(userId)
                .stream().map(this::toResponse).toList();
    }

    @Transactional
    public void releaseSeatsOf(Long bookingId) {
        List<Seat> seats = seatRepository.findByBookingId(bookingId);
        for (Seat seat : seats) {
            seat.setStatus(SeatStatus.AVAILABLE);
            seat.setBookingId(null);
            seat.setHoldExpiresAt(null);
        }
        seatRepository.saveAll(seats);
    }

    private Booking loadOwned(Long userId, Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found"));
        if (!booking.getUserId().equals(userId)) {
            // 404 rather than 403: do not leak the existence of other users' bookings
            throw new ApiException(HttpStatus.NOT_FOUND, "Booking not found");
        }
        return booking;
    }

    private BookingResponse toResponse(Booking b) {
        return toResponse(b, seatRepository.findByBookingId(b.getId()));
    }

    private BookingResponse toResponse(Booking b, List<Seat> seats) {
        return new BookingResponse(
                b.getId(), b.getEventId(), b.getStatus().name(), b.getTotalCents(),
                seats.stream().map(Seat::getLabel).sorted().toList(),
                b.getExpiresAt());
    }
}
