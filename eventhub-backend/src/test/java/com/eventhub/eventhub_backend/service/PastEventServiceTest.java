package com.eventhub.eventhub_backend.service;

import com.eventhub.eventhub_backend.dto.CommentResponse;
import com.eventhub.eventhub_backend.dto.ReactionSummary;
import com.eventhub.eventhub_backend.entity.Event;
import com.eventhub.eventhub_backend.entity.EventComment;
import com.eventhub.eventhub_backend.entity.EventPhoto;
import com.eventhub.eventhub_backend.entity.EventReaction;
import com.eventhub.eventhub_backend.entity.User;
import com.eventhub.eventhub_backend.enums.EventStatus;
import com.eventhub.eventhub_backend.enums.ReactionType;
import com.eventhub.eventhub_backend.ratelimit.RateLimiter;
import com.eventhub.eventhub_backend.repository.EventCommentRepository;
import com.eventhub.eventhub_backend.repository.EventPhotoRepository;
import com.eventhub.eventhub_backend.repository.EventReactionRepository;
import com.eventhub.eventhub_backend.repository.EventRepository;
import com.eventhub.eventhub_backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PastEventServiceTest {

    private EventRepository eventRepository;
    private EventPhotoRepository photoRepository;
    private EventCommentRepository commentRepository;
    private EventReactionRepository reactionRepository;
    private UserRepository userRepository;
    private PastEventService service;

    private User organizer;
    private User author;
    private Event past;

    @BeforeEach
    void setUp() {
        eventRepository = mock(EventRepository.class);
        photoRepository = mock(EventPhotoRepository.class);
        commentRepository = mock(EventCommentRepository.class);
        reactionRepository = mock(EventReactionRepository.class);
        userRepository = mock(UserRepository.class);

        // Friday 13 November 2026, 11:30 in India
        Clock clock = Clock.fixed(Instant.parse("2026-11-13T06:00:00Z"), ZoneId.of("Asia/Kolkata"));
        service = new PastEventService(eventRepository, photoRepository, commentRepository,
                reactionRepository, userRepository, new RateLimiter(), clock);

        organizer = mock(User.class);
        when(organizer.getId()).thenReturn(9L);
        when(organizer.getName()).thenReturn("Asha Rao");
        author = mock(User.class);
        when(author.getId()).thenReturn(5L);
        when(author.getName()).thenReturn("Ravi");

        past = event(EventStatus.PUBLISHED, LocalDateTime.of(2026, 11, 1, 18, 0));
        when(eventRepository.findById(1L)).thenReturn(Optional.of(past));
        when(userRepository.getReferenceById(5L)).thenReturn(author);
        when(reactionRepository.countByEventIdAndType(1L, ReactionType.LIKE)).thenReturn(1L);
        when(reactionRepository.countByEventIdAndType(1L, ReactionType.DISLIKE)).thenReturn(0L);
    }

    @Test
    void upcomingEventsAreNotFound() {
        Event upcoming = event(EventStatus.PUBLISHED, LocalDateTime.of(2026, 12, 1, 18, 0));
        when(eventRepository.findById(2L)).thenReturn(Optional.of(upcoming));

        assertFailure(404, () -> service.react(2L, 5L, ReactionType.LIKE));
        assertFailure(404, () -> service.addComment(2L, 5L, "Hello"));
    }

    @Test
    void draftEventsAreNotFound() {
        Event draft = event(EventStatus.DRAFT, LocalDateTime.of(2026, 11, 1, 18, 0));
        when(eventRepository.findById(3L)).thenReturn(Optional.of(draft));

        assertFailure(404, () -> service.detail(3L, null));
    }

    @Test
    void firstReactionIsSaved() {
        when(reactionRepository.findByEventIdAndUserId(1L, 5L)).thenReturn(Optional.empty());

        ReactionSummary summary = service.react(1L, 5L, ReactionType.LIKE);

        verify(reactionRepository).saveAndFlush(any(EventReaction.class));
        assertThat(summary.myReaction()).isEqualTo("LIKE");
        assertThat(summary.likes()).isEqualTo(1);
    }

    @Test
    void sameReactionAgainRemovesIt() {
        EventReaction existing = reaction(ReactionType.LIKE);
        when(reactionRepository.findByEventIdAndUserId(1L, 5L)).thenReturn(Optional.of(existing));

        ReactionSummary summary = service.react(1L, 5L, ReactionType.LIKE);

        verify(reactionRepository).delete(existing);
        assertThat(summary.myReaction()).isNull();
    }

    @Test
    void otherReactionSwitches() {
        EventReaction existing = reaction(ReactionType.LIKE);
        when(reactionRepository.findByEventIdAndUserId(1L, 5L)).thenReturn(Optional.of(existing));

        ReactionSummary summary = service.react(1L, 5L, ReactionType.DISLIKE);

        assertThat(existing.getType()).isEqualTo(ReactionType.DISLIKE);
        verify(reactionRepository, never()).delete(any(EventReaction.class));
        assertThat(summary.myReaction()).isEqualTo("DISLIKE");
    }

    @Test
    void commentsAreCleanedAndSaved() {
        when(commentRepository.save(any(EventComment.class))).thenAnswer(inv -> inv.getArgument(0));

        CommentResponse comment = service.addComment(1L, 5L, "  Great\u0007 event!  ");

        assertThat(comment.text()).isEqualTo("Great event!");
        assertThat(comment.author()).isEqualTo("Ravi");
        assertThat(comment.mine()).isTrue();
    }

    @Test
    void anEmptyCommentIsRejected() {
        assertFailure(400, () -> service.addComment(1L, 5L, "\u0007  \u0007"));

        verify(commentRepository, never()).save(any(EventComment.class));
    }

    @Test
    void commentingTooQuicklyIsLimited() {
        when(commentRepository.save(any(EventComment.class))).thenAnswer(inv -> inv.getArgument(0));
        for (int i = 0; i < PastEventService.COMMENTS_PER_MINUTE; i++) {
            service.addComment(1L, 5L, "Comment " + i);
        }

        assertFailure(429, () -> service.addComment(1L, 5L, "One more"));
    }

    @Test
    void onlyTheAuthorOrTheOrganizerCanDeleteAComment() {
        EventComment comment = new EventComment();
        comment.setEvent(past);
        comment.setUser(author);
        when(commentRepository.findById(3L)).thenReturn(Optional.of(comment));

        service.deleteComment(3L, 5L); // the author
        service.deleteComment(3L, 9L); // the event's organizer
        verify(commentRepository, times(2)).delete(comment);

        assertFailure(403, () -> service.deleteComment(3L, 7L)); // a stranger
        verify(commentRepository, times(2)).delete(comment);
    }

    @Test
    void onlyTheOwnerCanAddPhotos() {
        assertFailure(403, () -> service.addPhoto(1L, 77L, "https://example.com/a.jpg", null));
    }

    @Test
    void photoLinksMustBeHttp() {
        for (String bad : new String[]{"javascript:alert(1)", "ftp://example.com/a.png", "not a url",
                "//example.com/a.png"}) {
            assertFailure(400, () -> service.addPhoto(1L, 9L, bad, null));
        }
        verify(photoRepository, never()).save(any(EventPhoto.class));
    }

    @Test
    void anEventHasAPhotoLimit() {
        when(photoRepository.countByEventId(1L)).thenReturn((long) PastEventService.MAX_PHOTOS_PER_EVENT);

        assertFailure(409, () -> service.addPhoto(1L, 9L, "https://example.com/a.jpg", null));
    }

    @Test
    void aValidPhotoIsSaved() {
        when(photoRepository.save(any(EventPhoto.class))).thenAnswer(inv -> inv.getArgument(0));

        var photo = service.addPhoto(1L, 9L, " https://example.com/a.jpg ", "  Opening   talk ");

        assertThat(photo.url()).isEqualTo("https://example.com/a.jpg");
        assertThat(photo.caption()).isEqualTo("Opening talk");
    }

    private Event event(EventStatus status, LocalDateTime start) {
        Event event = mock(Event.class);
        when(event.getId()).thenReturn(1L);
        when(event.getStatus()).thenReturn(status);
        when(event.getStartTime()).thenReturn(start);
        when(event.getOrganizer()).thenReturn(organizer);
        return event;
    }

    private EventReaction reaction(ReactionType type) {
        EventReaction reaction = new EventReaction();
        reaction.setType(type);
        return reaction;
    }

    private void assertFailure(int expectedStatus, org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode().value()).isEqualTo(expectedStatus));
    }
}