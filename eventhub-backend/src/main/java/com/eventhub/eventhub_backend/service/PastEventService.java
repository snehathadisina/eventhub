package com.eventhub.eventhub_backend.service;

import com.eventhub.eventhub_backend.dto.CommentResponse;
import com.eventhub.eventhub_backend.dto.PageResponse;
import com.eventhub.eventhub_backend.dto.PastEventDetail;
import com.eventhub.eventhub_backend.dto.PastEventSummary;
import com.eventhub.eventhub_backend.dto.PhotoResponse;
import com.eventhub.eventhub_backend.dto.PublicEventResponse;
import com.eventhub.eventhub_backend.dto.ReactionSummary;
import com.eventhub.eventhub_backend.entity.Event;
import com.eventhub.eventhub_backend.entity.EventComment;
import com.eventhub.eventhub_backend.entity.EventPhoto;
import com.eventhub.eventhub_backend.entity.EventReaction;
import com.eventhub.eventhub_backend.enums.EventStatus;
import com.eventhub.eventhub_backend.enums.ReactionType;
import com.eventhub.eventhub_backend.ratelimit.RateLimiter;
import com.eventhub.eventhub_backend.repository.EventCommentRepository;
import com.eventhub.eventhub_backend.repository.EventPhotoRepository;
import com.eventhub.eventhub_backend.repository.EventReactionRepository;
import com.eventhub.eventhub_backend.repository.EventRepository;
import com.eventhub.eventhub_backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PastEventService {

    static final int COMMENTS_PER_MINUTE = 3;
    static final int COMMENTS_PER_HOUR = 20;
    static final int MAX_PHOTOS_PER_EVENT = 20;
    private static final int MAX_PAGE_SIZE = 30;
    private static final int MAX_COMMENT_LENGTH = 1000;

    private final EventRepository eventRepository;
    private final EventPhotoRepository photoRepository;
    private final EventCommentRepository commentRepository;
    private final EventReactionRepository reactionRepository;
    private final UserRepository userRepository;
    private final RateLimiter rateLimiter;
    private final Clock clock;

    // ---------- public reading ----------

    private static final java.util.regex.Pattern UPLOADED =
            java.util.regex.Pattern.compile("^/uploads/[A-Za-z0-9-]+\\.(jpg|png|gif|webp)$");

    @Transactional(readOnly = true)
    public PageResponse<PastEventSummary> list(int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                Sort.by(Sort.Order.desc("startTime"), Sort.Order.desc("id")));
        LocalDateTime now = LocalDateTime.now(clock);
        Specification<Event> spec = (root, query, cb) -> cb.and(
                cb.equal(root.get("status"), EventStatus.PUBLISHED),
                cb.lessThan(root.<LocalDateTime>get("startTime"), now));

        Page<Event> events = eventRepository.findAll(spec, pageable);
        List<Long> ids = events.getContent().stream().map(Event::getId).toList();
        Map<Long, long[]> reactions = reactionCounts(ids);
        Map<Long, Long> comments = commentCounts(ids);

        return PageResponse.from(events.map(e -> {
            long[] r = reactions.getOrDefault(e.getId(), new long[2]);
            return new PastEventSummary(PublicEventResponse.from(e), r[0], r[1],
                    comments.getOrDefault(e.getId(), 0L));
        }));
    }

    @Transactional(readOnly = true)
    public PastEventDetail detail(Long eventId, Long viewerId) {
        Event event = pastEvent(eventId);
        List<PhotoResponse> photos = photoRepository.findByEventIdOrderByIdAsc(eventId).stream()
                .map(p -> new PhotoResponse(p.getId(), p.getUrl(), p.getCaption())).toList();
        String mine = viewerId == null ? null
                : reactionRepository.findByEventIdAndUserId(eventId, viewerId)
                .map(r -> r.getType().name()).orElse(null);

        return new PastEventDetail(PublicEventResponse.from(event), event.getOrganizer().getName(), photos,
                reactionRepository.countByEventIdAndType(eventId, ReactionType.LIKE),
                reactionRepository.countByEventIdAndType(eventId, ReactionType.DISLIKE),
                commentRepository.countByEventId(eventId), mine);
    }

    @Transactional(readOnly = true)
    public PageResponse<CommentResponse> comments(Long eventId, Long viewerId, int page, int size) {
        Event event = pastEvent(eventId);
        Long organizerId = event.getOrganizer().getId();
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));

        return PageResponse.from(commentRepository.findByEventIdOrderByIdDesc(eventId, pageable).map(c -> {
            boolean mine = viewerId != null && viewerId.equals(c.getUser().getId());
            boolean canDelete = mine || (viewerId != null && viewerId.equals(organizerId));
            return new CommentResponse(c.getId(), c.getUser().getName(), c.getText(), c.getCreatedAt(),
                    mine, canDelete);
        }));
    }

    // ---------- reactions and comments (logged in) ----------

    @Transactional
    public ReactionSummary react(Long eventId, Long userId, ReactionType type) {
        Event event = pastEvent(eventId);
        Optional<EventReaction> existing = reactionRepository.findByEventIdAndUserId(eventId, userId);
        String mine;

        if (existing.isPresent() && existing.get().getType() == type) {
            reactionRepository.delete(existing.get()); // same button again takes it back
            mine = null;
        } else if (existing.isPresent()) {
            existing.get().setType(type);
            mine = type.name();
        } else {
            EventReaction reaction = new EventReaction();
            reaction.setEvent(event);
            reaction.setUser(userRepository.getReferenceById(userId));
            reaction.setType(type);
            try {
                reactionRepository.saveAndFlush(reaction);
            } catch (org.springframework.dao.DataIntegrityViolationException e) {
                // a double click raced us: the unique constraint stopped the duplicate
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Please try again");
            }
            mine = type.name();
        }

        return new ReactionSummary(
                reactionRepository.countByEventIdAndType(eventId, ReactionType.LIKE),
                reactionRepository.countByEventIdAndType(eventId, ReactionType.DISLIKE), mine);
    }

    @Transactional
    public CommentResponse addComment(Long eventId, Long userId, String text) {
        Event event = pastEvent(eventId);
        String clean = cleanComment(text);
        if (clean.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Comment cannot be empty");
        }
        if (!rateLimiter.tryAcquire("comment:min:" + userId, COMMENTS_PER_MINUTE, Duration.ofMinutes(1))
                || !rateLimiter.tryAcquire("comment:hour:" + userId, COMMENTS_PER_HOUR, Duration.ofHours(1))) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "You are commenting too quickly. Please wait a moment");
        }

        EventComment comment = new EventComment();
        comment.setEvent(event);
        comment.setUser(userRepository.getReferenceById(userId));
        comment.setText(clean);
        comment.setCreatedAt(LocalDateTime.now(clock));
        EventComment saved = commentRepository.save(comment);

        return new CommentResponse(saved.getId(), saved.getUser().getName(), saved.getText(),
                saved.getCreatedAt(), true, true);
    }

    @Transactional
    public void deleteComment(Long commentId, Long userId) {
        EventComment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Comment not found"));
        boolean author = userId.equals(comment.getUser().getId());
        boolean organizer = userId.equals(comment.getEvent().getOrganizer().getId());
        if (!author && !organizer) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only the author or the event's organizer can delete a comment");
        }
        commentRepository.delete(comment);
    }

    // ---------- organizer photos ----------

    @Transactional(readOnly = true)
    public List<PhotoResponse> photos(Long eventId, Long organizerId) {
        ownedEvent(eventId, organizerId);
        return photoRepository.findByEventIdOrderByIdAsc(eventId).stream()
                .map(p -> new PhotoResponse(p.getId(), p.getUrl(), p.getCaption())).toList();
    }

    @Transactional
    public PhotoResponse addPhoto(Long eventId, Long organizerId, String url, String caption) {
        Event event = ownedEvent(eventId, organizerId);
        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cancelled events cannot have photos");
        }
        if (photoRepository.countByEventId(eventId) >= MAX_PHOTOS_PER_EVENT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "An event can have at most " + MAX_PHOTOS_PER_EVENT + " photos");
        }
        EventPhoto photo = new EventPhoto();
        photo.setEvent(event);
        photo.setUrl(validUrl(url));
        String cleanCaption = caption == null ? "" : caption.replaceAll("[\\p{Cntrl}]", " ")
                .replaceAll("\\s+", " ").trim();
        photo.setCaption(cleanCaption.isEmpty() ? null : cleanCaption);
        EventPhoto saved = photoRepository.save(photo);
        return new PhotoResponse(saved.getId(), saved.getUrl(), saved.getCaption());
    }

    @Transactional
    public void deletePhoto(Long photoId, Long organizerId) {
        EventPhoto photo = photoRepository.findById(photoId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Photo not found"));
        if (!photo.getEvent().getOrganizer().getId().equals(organizerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only manage your own events");
        }
        photoRepository.delete(photo);
    }

    // ---------- helpers ----------

    // Past = published and already started. The public event list shows the rest.
    private Event pastEvent(Long eventId) {
        return eventRepository.findById(eventId)
                .filter(e -> e.getStatus() == EventStatus.PUBLISHED)
                .filter(e -> e.getStartTime().isBefore(LocalDateTime.now(clock)))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Past event not found"));
    }

    private Event ownedEvent(Long eventId, Long organizerId) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));
        if (!event.getOrganizer().getId().equals(organizerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only manage your own events");
        }
        return event;
    }

    private String validUrl(String raw) {
        String url = raw == null ? "" : raw.trim();
        if (UPLOADED.matcher(url).matches()) {
            return url; // a picture uploaded through our own server
        }
        String message = "Enter a valid image link starting with http:// or https://";
        try {
            URI uri = new URI(url);
            String scheme = uri.getScheme();
            boolean web = "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme);
            if (!web || uri.getHost() == null || url.length() > 1000) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
            }
            return url;
        } catch (URISyntaxException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
        }
    }

    private String cleanComment(String text) {
        String clean = (text == null ? "" : text).replace("\r\n", "\n").replace("\r", "\n")
                .replaceAll("[\\p{Cntrl}&&[^\n]]", "")
                .replaceAll("[ \\t]+", " ")
                .replaceAll("\n{3,}", "\n\n")
                .trim();
        return clean.length() > MAX_COMMENT_LENGTH ? clean.substring(0, MAX_COMMENT_LENGTH).trim() : clean;
    }

    private Map<Long, long[]> reactionCounts(List<Long> ids) {
        Map<Long, long[]> map = new HashMap<>();
        if (ids.isEmpty()) {
            return map;
        }
        for (Object[] row : reactionRepository.countByEventIds(ids)) {
            long[] counts = map.computeIfAbsent(((Number) row[0]).longValue(), k -> new long[2]);
            counts[row[1] == ReactionType.LIKE ? 0 : 1] = ((Number) row[2]).longValue();
        }
        return map;
    }

    private Map<Long, Long> commentCounts(List<Long> ids) {
        Map<Long, Long> map = new HashMap<>();
        if (ids.isEmpty()) {
            return map;
        }
        for (Object[] row : commentRepository.countByEventIds(ids)) {
            map.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        return map;
    }
}