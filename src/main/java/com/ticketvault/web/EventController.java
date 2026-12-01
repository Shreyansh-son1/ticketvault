package com.ticketvault.web;

import com.ticketvault.dto.EventDtos.*;
import com.ticketvault.error.ApiException;
import com.ticketvault.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/events")
@RequiredArgsConstructor
public class EventController {

    private final EventRepository eventRepository;
    private final SeatRepository seatRepository;

    @GetMapping
    public List<EventView> all() {
        return eventRepository.findAll().stream()
                .map(e -> new EventView(e.getId(), e.getName(), e.getVenue(),
                        e.getStartsAt(), List.of()))
                .toList();
    }

    @GetMapping("/{id}")
    public EventView one(@PathVariable Long id) {
        var event = eventRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Event not found"));
        var seats = seatRepository.findByEventIdOrderByLabelAsc(id).stream()
                .map(s -> new SeatView(s.getId(), s.getLabel(),
                        s.getPriceCents(), s.getStatus().name()))
                .toList();
        return new EventView(event.getId(), event.getName(), event.getVenue(),
                event.getStartsAt(), seats);
    }
}
