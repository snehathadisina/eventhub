package com.eventhub.eventhub_backend.repository;

import com.eventhub.eventhub_backend.entity.EventComment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface EventCommentRepository extends JpaRepository<EventComment, Long> {

    @EntityGraph(attributePaths = "user")
    Page<EventComment> findByEventIdOrderByIdDesc(Long eventId, Pageable pageable);

    long countByEventId(Long eventId);

    // rows of [eventId, count]
    @Query("select c.event.id, count(c) from EventComment c where c.event.id in :ids group by c.event.id")
    List<Object[]> countByEventIds(@Param("ids") Collection<Long> ids);
}