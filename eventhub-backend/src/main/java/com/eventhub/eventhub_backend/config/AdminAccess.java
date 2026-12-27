package com.eventhub.eventhub_backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A simple admin check: the user ids listed in app.admin-user-ids. Ids can't be claimed by
 * signing up, unlike an email address, because nobody can choose their own id.
 */
@Component
public class AdminAccess {

    private final Set<Long> adminIds;

    public AdminAccess(@Value("${app.admin-user-ids:}") String ids) {
        this.adminIds = Arrays.stream(ids.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(Long::valueOf)
                .collect(Collectors.toUnmodifiableSet());
    }

    public boolean isAdmin(Long userId) {
        return userId != null && adminIds.contains(userId);
    }

    public void require(Long userId) {
        if (!isAdmin(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admins only");
        }
    }
}