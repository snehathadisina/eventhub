package com.eventhub.eventhub_backend.repository;

import com.eventhub.eventhub_backend.entity.Club;
import com.eventhub.eventhub_backend.enums.ClubStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ClubRepository extends JpaRepository<Club, Long> {
    Optional<Club> findByOwnerId(Long ownerId);
    Optional<Club> findByOwnerIdAndStatus(Long ownerId, ClubStatus status);
    boolean existsByNameIgnoreCaseAndOwnerIdNot(String name, Long ownerId);
    List<Club> findByStatusOrderByNameAsc(ClubStatus status);
    List<Club> findByStatusOrderByCreatedAtAsc(ClubStatus status);
}