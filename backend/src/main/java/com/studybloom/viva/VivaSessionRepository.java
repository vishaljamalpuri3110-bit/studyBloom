package com.studybloom.viva;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface VivaSessionRepository extends JpaRepository<VivaSession, UUID> {
    List<VivaSession> findByUserIdOrderByCreatedAtDesc(UUID userId);
}
