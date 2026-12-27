package com.eventhub.eventhub_backend.controller;

import com.eventhub.eventhub_backend.config.AdminAccess;
import com.eventhub.eventhub_backend.dto.AdminClubResponse;
import com.eventhub.eventhub_backend.dto.RejectRequest;
import com.eventhub.eventhub_backend.enums.ClubStatus;
import com.eventhub.eventhub_backend.service.ClubService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminAccess adminAccess;
    private final ClubService clubService;

    // Lets the page know whether to show the panel. Never 403s, so it is safe to call for anyone logged in.
    @GetMapping("/me")
    public Map<String, Boolean> me(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("admin", adminAccess.isAdmin(Long.valueOf(jwt.getSubject())));
    }

    @GetMapping("/clubs")
    public List<AdminClubResponse> clubs(@RequestParam(defaultValue = "PENDING") ClubStatus status,
                                         @AuthenticationPrincipal Jwt jwt) {
        adminAccess.require(Long.valueOf(jwt.getSubject()));
        return clubService.listForAdmin(status);
    }

    @PostMapping("/clubs/{clubId}/approve")
    public AdminClubResponse approve(@PathVariable Long clubId, @AuthenticationPrincipal Jwt jwt) {
        adminAccess.require(Long.valueOf(jwt.getSubject()));
        return clubService.approve(clubId);
    }

    @PostMapping("/clubs/{clubId}/reject")
    public AdminClubResponse reject(@PathVariable Long clubId, @Valid @RequestBody RejectRequest request,
                                    @AuthenticationPrincipal Jwt jwt) {
        adminAccess.require(Long.valueOf(jwt.getSubject()));
        return clubService.reject(clubId, request.note());
    }
}