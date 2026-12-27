package com.eventhub.eventhub_backend.repository;

import com.eventhub.eventhub_backend.entity.EventReaction;
import com.eventhub.eventhub_backend.enums.ReactionType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface EventReactionRepository extends JpaRepository<EventReaction, Long> {

    Optional<EventReaction> findByEventIdAndUserId(Long eventId, Long userId);

    long countByEventIdAndType(Long eventId, ReactionType type);

    // rows of [eventId, type, count]
    @Query("select r.event.id, r.type, count(r) from EventReaction r "
            + "where r.event.id in :ids group by r.event.id, r.type")
    List<Object[]> countByEventIds(@Param("ids") Collection<Long> ids);
}