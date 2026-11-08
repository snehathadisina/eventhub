package com.eventhub.eventhub_backend.ai;

import java.time.Clock;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

public class TtlCache<V> {

    private record Entry<T>(T value, long expiresAtMillis) {}

    private final long ttlMillis;
    private final Clock clock;
    private final Map<String, Entry<V>> entries;

    public TtlCache(Duration ttl, int maxEntries) {
        this(ttl, maxEntries, Clock.systemUTC());
    }

    // Tests pass a clock they can move forward
    TtlCache(Duration ttl, int maxEntries, Clock clock) {
        this.ttlMillis = ttl.toMillis();
        this.clock = clock;
        // Insertion ordered: when the cache is full, the oldest entry is dropped
        this.entries = Collections.synchronizedMap(new LinkedHashMap<String, Entry<V>>() {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Entry<V>> eldest) {
                return size() > maxEntries;
            }
        });
    }

    public Optional<V> get(String key) {
        Entry<V> entry = entries.get(key);
        if (entry == null) {
            return Optional.empty();
        }
        if (entry.expiresAtMillis() <= clock.millis()) {
            entries.remove(key);
            return Optional.empty();
        }
        return Optional.of(entry.value());
    }

    public void put(String key, V value) {
        entries.put(key, new Entry<>(value, clock.millis() + ttlMillis));
    }
}