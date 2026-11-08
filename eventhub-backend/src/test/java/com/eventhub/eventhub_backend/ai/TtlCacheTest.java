package com.eventhub.eventhub_backend.ai;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class TtlCacheTest {

    private static class MutableClock extends Clock {
        private Instant now = Instant.parse("2030-01-01T00:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    @Test
    void returnsWhatWasStored() {
        TtlCache<String> cache = new TtlCache<>(Duration.ofMinutes(5), 10, new MutableClock());

        cache.put("a", "answer");

        assertThat(cache.get("a")).contains("answer");
        assertThat(cache.get("missing")).isEmpty();
    }

    @Test
    void entriesExpire() {
        MutableClock clock = new MutableClock();
        TtlCache<String> cache = new TtlCache<>(Duration.ofMinutes(5), 10, clock);
        cache.put("a", "answer");

        clock.advance(Duration.ofMinutes(6));

        assertThat(cache.get("a")).isEmpty();
    }

    @Test
    void whenFull_theOldestEntryIsDropped() {
        TtlCache<String> cache = new TtlCache<>(Duration.ofMinutes(5), 2, new MutableClock());

        cache.put("first", "1");
        cache.put("second", "2");
        cache.put("third", "3");

        assertThat(cache.get("first")).isEmpty();
        assertThat(cache.get("second")).contains("2");
        assertThat(cache.get("third")).contains("3");
    }
}