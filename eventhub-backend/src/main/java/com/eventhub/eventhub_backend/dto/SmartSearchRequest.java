package com.eventhub.eventhub_backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SmartSearchRequest(
        @NotBlank @Size(min = 3, max = 200) String query
) {}