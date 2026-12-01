package com.ticketvault.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;

public class BookingDtos {

    public record CreateBookingRequest(
            @NotNull Long eventId,
            @NotEmpty @Size(max = 8, message = "at most 8 seats per booking")
            List<Long> seatIds) { }

    public record BookingResponse(
            Long bookingId,
            Long eventId,
            String status,
            Integer totalCents,
            List<String> seatLabels,
            Instant expiresAt) { }
}
