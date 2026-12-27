package com.eventhub.eventhub_backend.dto;

import com.eventhub.eventhub_backend.enums.ReactionType;
import jakarta.validation.constraints.NotNull;

public record ReactionRequest(@NotNull ReactionType type) {}