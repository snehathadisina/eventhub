package com.eventhub.eventhub_backend.repository;

import com.eventhub.eventhub_backend.entity.EventPhoto;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EventPhotoRepository extends JpaRepository<EventPhoto, Long> {
    List<EventPhoto> findByEventIdOrderByIdAsc(Long eventId);
    long countByEventId(Long eventId);
}