package com.eventhub.eventhub_backend.controller;

import com.eventhub.eventhub_backend.dto.ClubRequest;
import com.eventhub.eventhub_backend.dto.ClubResponse;
import com.eventhub.eventhub_backend.dto.OwnClubResponse;
import com.eventhub.eventhub_backend.service.ClubService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class ClubController {

    private final ClubService clubService;

    @GetMapping("/api/clubs")
    public List<ClubResponse> approved() {
        return clubService.approvedClubs();
    }

    // 204 when the event's organizer has no approved club
    @GetMapping("/api/events/{eventId}/club")
    public ResponseEntity<ClubResponse> forEvent(@PathVariable Long eventId) {
        return clubService.badgeFor(eventId).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/api/organizer/club")
    public OwnClubResponse mine(@AuthenticationPrincipal Jwt jwt) {
        return clubService.mine(Long.valueOf(jwt.getSubject()));
    }

    @PutMapping("/api/organizer/club")
    public OwnClubResponse save(@Valid @RequestBody ClubRequest request, @AuthenticationPrincipal Jwt jwt) {
        return clubService.save(Long.valueOf(jwt.getSubject()), request);
    }
}