package com.ticketvault.dto;

import java.time.Instant;
import java.util.List;

public class EventDtos {

    public record SeatView(Long id, String label, Integer priceCents, String status) { }

    public record EventView(Long id, String name, String venue,
                            Instant startsAt, List<SeatView> seats) { }
}
