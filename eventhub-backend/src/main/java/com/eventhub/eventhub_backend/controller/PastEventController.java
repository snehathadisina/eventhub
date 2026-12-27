package com.eventhub.eventhub_backend.controller;

import com.eventhub.eventhub_backend.dto.CommentRequest;
import com.eventhub.eventhub_backend.dto.CommentResponse;
import com.eventhub.eventhub_backend.dto.PageResponse;
import com.eventhub.eventhub_backend.dto.PastEventDetail;
import com.eventhub.eventhub_backend.dto.PastEventSummary;
import com.eventhub.eventhub_backend.dto.ReactionRequest;
import com.eventhub.eventhub_backend.dto.ReactionSummary;
import com.eventhub.eventhub_backend.service.PastEventService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class PastEventController {

    private final PastEventService pastEventService;

    @GetMapping("/api/past-events")
    public PageResponse<PastEventSummary> list(@RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "9") int size) {
        return pastEventService.list(page, size);
    }

    @GetMapping("/api/past-events/{eventId}")
    public PastEventDetail detail(@PathVariable Long eventId, @AuthenticationPrincipal Jwt jwt) {
        return pastEventService.detail(eventId, viewerId(jwt));
    }

    @GetMapping("/api/past-events/{eventId}/comments")
    public PageResponse<CommentResponse> comments(@PathVariable Long eventId,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "10") int size,
                                                  @AuthenticationPrincipal Jwt jwt) {
        return pastEventService.comments(eventId, viewerId(jwt), page, size);
    }

    @PostMapping("/api/past-events/{eventId}/comments")
    public CommentResponse addComment(@PathVariable Long eventId,
                                      @Valid @RequestBody CommentRequest request,
                                      @AuthenticationPrincipal Jwt jwt) {
        return pastEventService.addComment(eventId, viewerId(jwt), request.text());
    }

    @PutMapping("/api/past-events/{eventId}/reaction")
    public ReactionSummary react(@PathVariable Long eventId,
                                 @Valid @RequestBody ReactionRequest request,
                                 @AuthenticationPrincipal Jwt jwt) {
        return pastEventService.react(eventId, viewerId(jwt), request.type());
    }

    @DeleteMapping("/api/comments/{commentId}")
    public ResponseEntity<Void> deleteComment(@PathVariable Long commentId, @AuthenticationPrincipal Jwt jwt) {
        pastEventService.deleteComment(commentId, viewerId(jwt));
        return ResponseEntity.noContent().build();
    }

    // null for visitors who are not logged in
    private static Long viewerId(Jwt jwt) {
        return jwt == null ? null : Long.valueOf(jwt.getSubject());
    }
}