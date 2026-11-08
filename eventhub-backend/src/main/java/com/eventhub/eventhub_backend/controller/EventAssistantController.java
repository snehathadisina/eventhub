package com.eventhub.eventhub_backend.controller;

import com.eventhub.eventhub_backend.ai.EventAssistantService;
import com.eventhub.eventhub_backend.dto.AskRequest;
import com.eventhub.eventhub_backend.dto.AskResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequiredArgsConstructor
public class EventAssistantController {

    private final EventAssistantService assistantService;

    // Lets event pages hide the box when no API key is set
    @GetMapping("/api/ai/status")
    public Map<String, Boolean> status() {
        return Map.of("enabled", assistantService.isEnabled());
    }

    // Open to visitors who are not logged in. Limits are per user, or per IP address for guests.
    @PostMapping("/api/events/{eventId}/ask")
    public AskResponse ask(@PathVariable Long eventId,
                           @Valid @RequestBody AskRequest request,
                           @AuthenticationPrincipal Jwt jwt,
                           HttpServletRequest http) {
        String caller = jwt != null ? "user:" + jwt.getSubject() : "ip:" + http.getRemoteAddr();
        return new AskResponse(assistantService.ask(eventId, request.question(), caller));
    }
}