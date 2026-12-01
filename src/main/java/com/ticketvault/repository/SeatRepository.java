package com.ticketvault.repository;

import com.ticketvault.domain.Seat;
import com.ticketvault.domain.SeatStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface SeatRepository extends JpaRepository<Seat, Long> {

    List<Seat> findByEventIdOrderByLabelAsc(Long eventId);

    @Query("select s from Seat s where s.id in :ids and s.event.id = :eventId")
    List<Seat> findAllByIdsAndEvent(@Param("ids") Collection<Long> ids,
                                    @Param("eventId") Long eventId);

    List<Seat> findByBookingId(Long bookingId);

    @Query("""
           select s from Seat s
           where s.status = :status
             and s.holdExpiresAt is not null
             and s.holdExpiresAt < :now
           """)
    List<Seat> findExpiredHolds(@Param("status") SeatStatus status,
                                @Param("now") Instant now);
}
