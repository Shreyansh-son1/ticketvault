package com.ticketvault;

import com.ticketvault.domain.*;
import com.ticketvault.dto.BookingDtos.CreateBookingRequest;
import com.ticketvault.repository.*;
import com.ticketvault.service.BookingService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class BookingConcurrencyTest {

    @Autowired BookingService bookingService;
    @Autowired SeatRepository seatRepository;
    @Autowired EventRepository eventRepository;
    @Autowired UserRepository userRepository;

    private Long eventId;
    private Long seatId;
    private final int THREADS = 20;

    @BeforeEach
    void setUp() {
        Event event = eventRepository.save(Event.builder()
                .name("Contention Test").venue("Lab")
                .startsAt(Instant.now().plus(7, ChronoUnit.DAYS)).build());
        eventId = event.getId();

        Seat seat = seatRepository.save(Seat.builder()
                .event(event).label("A-1").priceCents(100)
                .status(SeatStatus.AVAILABLE).build());
        seatId = seat.getId();

        for (int i = 0; i < THREADS; i++) {
            userRepository.save(User.builder()
                    .email("racer" + i + "@test.com").passwordHash("x")
                    .fullName("Racer " + i).role("ROLE_USER").build());
        }
    }

    @Test
    @DisplayName("20 threads booking the same seat: exactly one succeeds")
    void onlyOneThreadWinsTheSeat() throws Exception {
        var request = new CreateBookingRequest(eventId, List.of(seatId));
        var startGate = new CountDownLatch(1);
        var done = new CountDownLatch(THREADS);
        var successes = new AtomicInteger();
        var failures = new AtomicInteger();

        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        List<User> users = userRepository.findAll();

        for (int i = 0; i < THREADS; i++) {
            Long userId = users.get(i).getId();
            pool.submit(() -> {
                try {
                    startGate.await();                       // release all at once
                    bookingService.createBooking(userId, request, null);
                    successes.incrementAndGet();
                } catch (Exception ex) {
                    failures.incrementAndGet();              // 409 / lock failure
                } finally {
                    done.countDown();
                }
            });
        }

        startGate.countDown();
        assertThat(done.await(30, TimeUnit.SECONDS)).isTrue();
        pool.shutdown();

        assertThat(successes.get()).isEqualTo(1);
        assertThat(failures.get()).isEqualTo(THREADS - 1);

        Seat seat = seatRepository.findById(seatId).orElseThrow();
        assertThat(seat.getStatus()).isEqualTo(SeatStatus.HELD);
        assertThat(seat.getBookingId()).isNotNull();
    }

    @Test
    @DisplayName("Same Idempotency-Key returns the same booking, holds seats once")
    void idempotentRetryReturnsSameBooking() {
        var user = userRepository.findAll().get(0);
        var request = new CreateBookingRequest(eventId, List.of(seatId));

        var first  = bookingService.createBooking(user.getId(), request, "key-abc-123");
        var second = bookingService.createBooking(user.getId(), request, "key-abc-123");

        assertThat(second.bookingId()).isEqualTo(first.bookingId());
        assertThat(seatRepository.findByBookingId(first.bookingId())).hasSize(1);
    }
}
