package com.ticketvault.domain;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Table(
    name = "seats",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_seat_event_label",
        columnNames = {"event_id", "label"})
)
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Seat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    /** e.g. "A-12" */
    @Column(nullable = false, length = 16)
    private String label;

    @Column(nullable = false)
    private Integer priceCents;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private SeatStatus status;

    /** Set when status is HELD or BOOKED. */
    @Column(name = "booking_id")
    private Long bookingId;

    /** Wall-clock deadline for a HELD seat to be paid for. */
    @Column(name = "hold_expires_at")
    private Instant holdExpiresAt;

    /**
     * Optimistic lock. Hibernate appends "AND version = ?" to every UPDATE
     * and throws if zero rows were affected — i.e. someone else got here first.
     */
    @Version
    @Column(nullable = false)
    private Long version;
}
