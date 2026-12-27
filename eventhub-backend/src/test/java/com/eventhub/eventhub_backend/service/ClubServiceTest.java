package com.eventhub.eventhub_backend.service;

import com.eventhub.eventhub_backend.dto.ClubRequest;
import com.eventhub.eventhub_backend.entity.Club;
import com.eventhub.eventhub_backend.entity.Event;
import com.eventhub.eventhub_backend.entity.User;
import com.eventhub.eventhub_backend.enums.ClubStatus;
import com.eventhub.eventhub_backend.enums.EventStatus;
import com.eventhub.eventhub_backend.repository.ClubRepository;
import com.eventhub.eventhub_backend.repository.EventRepository;
import com.eventhub.eventhub_backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ClubServiceTest {

    private ClubRepository clubRepository;
    private EventRepository eventRepository;
    private UserRepository userRepository;
    private ClubService service;
    private User owner;

    @BeforeEach
    void setUp() {
        clubRepository = mock(ClubRepository.class);
        eventRepository = mock(EventRepository.class);
        userRepository = mock(UserRepository.class);
        Clock clock = Clock.fixed(Instant.parse("2026-11-13T06:00:00Z"), ZoneId.of("Asia/Kolkata"));
        service = new ClubService(clubRepository, eventRepository, userRepository, clock);

        owner = mock(User.class);
        when(owner.getId()).thenReturn(9L);
        when(owner.getName()).thenReturn("Asha Rao");
        when(userRepository.getReferenceById(9L)).thenReturn(owner);
        when(clubRepository.save(any(Club.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void aNewClubWaitsForApproval() {
        when(clubRepository.findByOwnerId(9L)).thenReturn(Optional.empty());

        var saved = service.save(9L, new ClubRequest("  Code   Club ", "We code."));

        assertThat(saved.name()).isEqualTo("Code Club");
        assertThat(saved.status()).isEqualTo("PENDING");
    }

    @Test
    void editingAnApprovedClubSendsItBackForApproval() {
        Club club = approvedClub();
        when(clubRepository.findByOwnerId(9L)).thenReturn(Optional.of(club));

        service.save(9L, new ClubRequest("Code Club Hyderabad", "We code."));

        assertThat(club.getStatus()).isEqualTo(ClubStatus.PENDING);
        assertThat(club.getDecidedAt()).isNull();
    }

    @Test
    void savingTheSameDetailsKeepsTheApproval() {
        Club club = approvedClub();
        when(clubRepository.findByOwnerId(9L)).thenReturn(Optional.of(club));

        service.save(9L, new ClubRequest("Code Club", "We code."));

        assertThat(club.getStatus()).isEqualTo(ClubStatus.APPROVED);
    }

    @Test
    void aNameUsedByAnotherOwnerIsRefused() {
        when(clubRepository.existsByNameIgnoreCaseAndOwnerIdNot("Code Club", 9L)).thenReturn(true);

        assertFailure(409, () -> service.save(9L, new ClubRequest("Code Club", null)));
    }

    @Test
    void rejectingNeedsAReason() {
        Club club = approvedClub();
        when(clubRepository.findById(1L)).thenReturn(Optional.of(club));

        assertFailure(400, () -> service.reject(1L, "  "));
        assertThat(club.getStatus()).isEqualTo(ClubStatus.APPROVED);
    }

    @Test
    void approveAndRejectRecordTheDecision() {
        Club club = new Club();
        club.setOwner(owner);
        club.setName("Code Club");
        when(clubRepository.findById(1L)).thenReturn(Optional.of(club));

        service.reject(1L, "Please add a description");
        assertThat(club.getStatus()).isEqualTo(ClubStatus.REJECTED);
        assertThat(club.getDecisionNote()).isEqualTo("Please add a description");
        assertThat(club.getDecidedAt()).isNotNull();

        service.approve(1L);
        assertThat(club.getStatus()).isEqualTo(ClubStatus.APPROVED);
        assertThat(club.getDecisionNote()).isNull();
    }

    @Test
    void theBadgeAppearsOnlyForApprovedClubsOfPublishedEvents() {
        Event published = mock(Event.class);
        when(published.getStatus()).thenReturn(EventStatus.PUBLISHED);
        when(published.getOrganizer()).thenReturn(owner);
        Event draft = mock(Event.class);
        when(draft.getStatus()).thenReturn(EventStatus.DRAFT);
        when(draft.getOrganizer()).thenReturn(owner);
        when(eventRepository.findById(1L)).thenReturn(Optional.of(published));
        when(eventRepository.findById(2L)).thenReturn(Optional.of(draft));
        when(clubRepository.findByOwnerIdAndStatus(9L, ClubStatus.APPROVED)).thenReturn(Optional.of(approvedClub()));

        assertThat(service.badgeFor(1L)).isPresent();
        assertThat(service.badgeFor(2L)).isEmpty();
        assertThat(service.badgeFor(3L)).isEmpty();
        when(clubRepository.findByOwnerIdAndStatus(anyLong(), any(ClubStatus.class))).thenReturn(Optional.empty());
        assertThat(service.badgeFor(1L)).isEmpty();
    }

    private Club approvedClub() {
        Club club = new Club();
        club.setOwner(owner);
        club.setName("Code Club");
        club.setDescription("We code.");
        club.setStatus(ClubStatus.APPROVED);
        club.setDecidedAt(java.time.LocalDateTime.now());
        return club;
    }

    private void assertFailure(int expectedStatus, org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode().value()).isEqualTo(expectedStatus));
    }
}