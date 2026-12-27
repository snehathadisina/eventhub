package com.eventhub.eventhub_backend.service;

import com.eventhub.eventhub_backend.dto.AdminClubResponse;
import com.eventhub.eventhub_backend.dto.ClubRequest;
import com.eventhub.eventhub_backend.dto.ClubResponse;
import com.eventhub.eventhub_backend.dto.OwnClubResponse;
import com.eventhub.eventhub_backend.entity.Club;
import com.eventhub.eventhub_backend.enums.ClubStatus;
import com.eventhub.eventhub_backend.enums.EventStatus;
import com.eventhub.eventhub_backend.repository.ClubRepository;
import com.eventhub.eventhub_backend.repository.EventRepository;
import com.eventhub.eventhub_backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ClubService {

    private final ClubRepository clubRepository;
    private final EventRepository eventRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    // ---------- organizer ----------

    @Transactional(readOnly = true)
    public OwnClubResponse mine(Long ownerId) {
        return own(clubRepository.findByOwnerId(ownerId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "You have not registered a club yet")));
    }

    @Transactional
    public OwnClubResponse save(Long ownerId, ClubRequest request) {
        String name = oneLine(request.name());
        String description = clean(request.description());
        if (name.length() < 3) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Club name must be at least 3 characters");
        }
        if (clubRepository.existsByNameIgnoreCaseAndOwnerIdNot(name, ownerId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A club with this name already exists");
        }

        Optional<Club> existing = clubRepository.findByOwnerId(ownerId);
        Club club;
        if (existing.isEmpty()) {
            club = new Club();
            club.setOwner(userRepository.getReferenceById(ownerId));
            club.setName(name);
            club.setDescription(description);
            club.setStatus(ClubStatus.PENDING);
        } else {
            club = existing.get();
            boolean changed = !club.getName().equals(name) || !Objects.equals(club.getDescription(), description);
            if (changed) {
                club.setName(name);
                club.setDescription(description);
                club.setStatus(ClubStatus.PENDING); // any change needs a fresh approval
                club.setDecisionNote(null);
                club.setDecidedAt(null);
            }
        }
        return own(clubRepository.save(club));
    }

    // ---------- public ----------

    @Transactional(readOnly = true)
    public List<ClubResponse> approvedClubs() {
        return clubRepository.findByStatusOrderByNameAsc(ClubStatus.APPROVED).stream()
                .map(c -> new ClubResponse(c.getId(), c.getName(), c.getDescription())).toList();
    }

    /** The approved club behind a published event's organizer, if there is one. */
    @Transactional(readOnly = true)
    public Optional<ClubResponse> badgeFor(Long eventId) {
        return eventRepository.findById(eventId)
                .filter(e -> e.getStatus() == EventStatus.PUBLISHED)
                .flatMap(e -> clubRepository.findByOwnerIdAndStatus(e.getOrganizer().getId(), ClubStatus.APPROVED))
                .map(c -> new ClubResponse(c.getId(), c.getName(), c.getDescription()));
    }

    // ---------- admin ----------

    @Transactional(readOnly = true)
    public List<AdminClubResponse> listForAdmin(ClubStatus status) {
        return clubRepository.findByStatusOrderByCreatedAtAsc(status).stream().map(this::admin).toList();
    }

    @Transactional
    public AdminClubResponse approve(Long clubId) {
        Club club = find(clubId);
        club.setStatus(ClubStatus.APPROVED);
        club.setDecisionNote(null);
        club.setDecidedAt(LocalDateTime.now(clock));
        return admin(club);
    }

    @Transactional
    public AdminClubResponse reject(Long clubId, String note) {
        String reason = oneLine(note);
        if (reason.length() < 3) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Give a short reason so the organizer knows what to fix");
        }
        Club club = find(clubId);
        club.setStatus(ClubStatus.REJECTED);
        club.setDecisionNote(reason.length() > 300 ? reason.substring(0, 300) : reason);
        club.setDecidedAt(LocalDateTime.now(clock));
        return admin(club);
    }

    // ---------- helpers ----------

    private Club find(Long clubId) {
        return clubRepository.findById(clubId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Club not found"));
    }

    private OwnClubResponse own(Club c) {
        return new OwnClubResponse(c.getId(), c.getName(), c.getDescription(), c.getStatus().name(),
                c.getDecisionNote());
    }

    private AdminClubResponse admin(Club c) {
        return new AdminClubResponse(c.getId(), c.getName(), c.getDescription(), c.getStatus().name(),
                c.getDecisionNote(), c.getOwner().getName(), c.getCreatedAt());
    }

    private String oneLine(String value) {
        return value == null ? "" : value.replaceAll("[\\p{Cntrl}]", " ").replaceAll("\\s+", " ").trim();
    }

    private String clean(String value) {
        String text = value == null ? "" : value.replaceAll("[\\p{Cntrl}&&[^\n]]", "").trim();
        return text.isEmpty() ? null : text;
    }
}