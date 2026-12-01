package com.ticketvault.web;

import com.ticketvault.dto.BookingDtos.*;
import com.ticketvault.service.BookingService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/bookings")
@RequiredArgsConstructor
public class BookingController {

    private final BookingService bookingService;

    @PostMapping
    public ResponseEntity<BookingResponse> create(
            @Valid @RequestBody CreateBookingRequest req,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            HttpServletRequest http) {

        Long userId = (Long) http.getAttribute("uid");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(bookingService.createBooking(userId, req, idempotencyKey));
    }

    @PostMapping("/{id}/confirm")
    public BookingResponse confirm(@PathVariable Long id, HttpServletRequest http) {
        return bookingService.confirmBooking((Long) http.getAttribute("uid"), id);
    }

    @PostMapping("/{id}/cancel")
    public BookingResponse cancel(@PathVariable Long id, HttpServletRequest http) {
        return bookingService.cancelBooking((Long) http.getAttribute("uid"), id);
    }

    @GetMapping("/me")
    public List<BookingResponse> mine(HttpServletRequest http) {
        return bookingService.myBookings((Long) http.getAttribute("uid"));
    }
}
