
package com.eventhub.eventhub_backend.dto;

import java.time.LocalDateTime;

public record CommentResponse(Long id, String author, String text, LocalDateTime createdAt,
                              boolean mine, boolean canDelete) {}