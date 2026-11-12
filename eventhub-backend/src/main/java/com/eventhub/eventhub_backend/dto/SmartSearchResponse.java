package com.eventhub.eventhub_backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record SmartSearchResponse(
        String q,
        String city,
        String category,
        BigDecimal maxPrice,
        LocalDate from,
        LocalDate to,
        String summary
) {}