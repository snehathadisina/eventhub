package com.eventhub.eventhub_backend.dto;

import java.time.LocalDateTime;

public record AdminClubResponse(Long id, String name, String description, String status,
                                String decisionNote, String ownerName, LocalDateTime createdAt) {

}