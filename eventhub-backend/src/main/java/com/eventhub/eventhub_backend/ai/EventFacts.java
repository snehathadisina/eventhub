package com.eventhub.eventhub_backend.ai;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record EventFacts(
        Long id,
        String title,
        String description,
        String category,
        String venue,
        String city,
        LocalDateTime start,
        LocalDateTime end,
        String organizerName,
        List<TicketFact> tickets
) {
    public record TicketFact(String name, BigDecimal price, int available, int total) {}
}