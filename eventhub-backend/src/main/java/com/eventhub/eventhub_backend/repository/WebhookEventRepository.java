package com.eventhub.eventhub_backend.repository;

import com.eventhub.eventhub_backend.entity.WebhookEvent;
import org.springframework.data.jpa.repository.JpaRepository;


public interface WebhookEventRepository
        extends JpaRepository<WebhookEvent, Long> {

    boolean existsByEventId(String eventId);
}