
package com.eventhub.eventhub_backend.dto;

import java.util.List;

public record PastEventDetail(PublicEventResponse event, String organizerName, List<PhotoResponse> photos,
                              long likes, long dislikes, long comments, String myReaction) {}