package com.eventhub.eventhub_backend.controller;

import com.eventhub.eventhub_backend.dto.PhotoRequest;
import com.eventhub.eventhub_backend.dto.PhotoResponse;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/organizer")
@RequiredArgsConstructor
public class OrganizerPhotoController {

    private final PastEventService pastEventService;

    @GetMapping("/events/{eventId}/photos")
    public List<PhotoResponse> list(@PathVariable Long eventId, @AuthenticationPrincipal Jwt jwt) {
        return pastEventService.photos(eventId, Long.valueOf(jwt.getSubject()));
    }

    @PostMapping("/events/{eventId}/photos")
    public PhotoResponse add(@PathVariable Long eventId, @Valid @RequestBody PhotoRequest request,
                             @AuthenticationPrincipal Jwt jwt) {
        return pastEventService.addPhoto(eventId, Long.valueOf(jwt.getSubject()),
                request.url(), request.caption());
    }

    @DeleteMapping("/photos/{photoId}")
    public ResponseEntity<Void> delete(@PathVariable Long photoId, @AuthenticationPrincipal Jwt jwt) {
        pastEventService.deletePhoto(photoId, Long.valueOf(jwt.getSubject()));
        return ResponseEntity.noContent().build();
    }
}