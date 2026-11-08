package com.eventhub.eventhub_backend.ai;

import com.eventhub.eventhub_backend.entity.Event;
import com.eventhub.eventhub_backend.enums.EventStatus;
import com.eventhub.eventhub_backend.repository.EventRepository;
import com.eventhub.eventhub_backend.repository.TicketTypeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Component
@RequiredArgsConstructor
public class EventFactsLoader {

    private final EventRepository eventRepository;
    private final TicketTypeRepository ticketTypeRepository;

    @Transactional(readOnly = true)
    public EventFacts load(Long eventId) {
        // Same rule as the public event page: drafts and cancelled events don't exist for visitors
        Event event = eventRepository.findById(eventId)
                .filter(e -> e.getStatus() == EventStatus.PUBLISHED)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));

        List<EventFacts.TicketFact> tickets = ticketTypeRepository.findByEventId(eventId).stream()
                .map(t -> new EventFacts.TicketFact(t.getName(), t.getPrice(),
                        t.getAvailableQuantity(), t.getTotalQuantity()))
                .toList();

        return new EventFacts(event.getId(), event.getTitle(), event.getDescription(), event.getCategory(),
                event.getVenue(), event.getCity(), event.getStartTime(), event.getEndTime(),
                event.getOrganizer().getName(), tickets);
    }
}