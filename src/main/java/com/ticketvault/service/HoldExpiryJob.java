package com.ticketvault.service;

import com.ticketvault.domain.*;
import com.ticketvault.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class HoldExpiryJob {

    private final SeatRepository seatRepository;
    private final BookingRepository bookingRepository;

    /**
     * Returns lapsed holds to the pool every 30s.
     *
     * Note this job is an optimisation, not a correctness requirement:
     * createBooking() already treats a lapsed hold as bookable. That matters
     * because on a multi-instance deployment this @Scheduled method runs on
     * every instance — without a shared lock (ShedLock) it can run concurrently.
     * Because the work is idempotent, a duplicate run is harmless.
     */
    @Scheduled(fixedDelayString = "PT30S")
    @Transactional
    public void releaseExpiredHolds() {
        List<Seat> expired = seatRepository.findExpiredHolds(SeatStatus.HELD, Instant.now());
        if (expired.isEmpty()) return;

        expired.forEach(seat -> {
            Long bookingId = seat.getBookingId();
            seat.setStatus(SeatStatus.AVAILABLE);
            seat.setBookingId(null);
            seat.setHoldExpiresAt(null);

            if (bookingId != null) {
                bookingRepository.findById(bookingId).ifPresent(b -> {
                    if (b.getStatus() == BookingStatus.PENDING) {
                        b.setStatus(BookingStatus.EXPIRED);
                        bookingRepository.save(b);
                    }
                });
            }
        });
        seatRepository.saveAll(expired);
        log.info("Released {} expired seat hold(s)", expired.size());
    }
}
