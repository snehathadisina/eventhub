package com.eventhub.eventhub_backend.controller;

import com.eventhub.eventhub_backend.ai.SmartSearchService;
import com.eventhub.eventhub_backend.dto.SmartSearchRequest;
import com.eventhub.eventhub_backend.dto.SmartSearchResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class SmartSearchController {

    private final SmartSearchService smartSearchService;

    // Open to visitors who are not logged in. Limits are per user, or per IP address for guests.
    @PostMapping("/api/ai/smart-search")
    public SmartSearchResponse search(@Valid @RequestBody SmartSearchRequest request,
                                      @AuthenticationPrincipal Jwt jwt,
                                      HttpServletRequest http) {
        String caller = jwt != null ? "user:" + jwt.getSubject() : "ip:" + http.getRemoteAddr();
        return smartSearchService.search(request.query(), caller);
    }
}