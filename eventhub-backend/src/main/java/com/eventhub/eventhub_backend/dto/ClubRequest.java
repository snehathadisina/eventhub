package com.eventhub.eventhub_backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ClubRequest(@NotBlank @Size(min = 3, max = 100) String name,
                          @Size(max = 1000) String description) {}