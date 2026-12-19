package com.studybloom.coder;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface CodingSubmissionRepository extends JpaRepository<CodingSubmission, UUID> {
    List<CodingSubmission> findByUserIdOrderByCreatedAtDesc(UUID userId);
    long countByUserIdAndCreatedAtAfter(UUID userId, Instant since);
}
