
package com.eventhub.eventhub_backend.dto;

public record PastEventSummary(PublicEventResponse event, long likes, long dislikes, long comments) {}