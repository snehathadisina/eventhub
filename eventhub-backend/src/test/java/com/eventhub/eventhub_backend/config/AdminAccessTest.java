package com.eventhub.eventhub_backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AdminAccessTest {

    @Test
    void listedIdsAreAdmins() {
        AdminAccess access = new AdminAccess("1, 2");

        assertThat(access.isAdmin(1L)).isTrue();
        assertThat(access.isAdmin(2L)).isTrue();
        assertThat(access.isAdmin(3L)).isFalse();
        assertThat(access.isAdmin(null)).isFalse();
    }

    @Test
    void anEmptySettingMeansNobodyIsAdmin() {
        assertThat(new AdminAccess("").isAdmin(1L)).isFalse();
    }

    @Test
    void requireBlocksEveryoneElse() {
        AdminAccess access = new AdminAccess("1");

        access.require(1L);
        assertThatThrownBy(() -> access.require(5L)).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode().value()).isEqualTo(403));
    }
}