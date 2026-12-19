package com.studybloom.coder;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CodingChallengeRepository extends JpaRepository<CodingChallenge, UUID> {
    List<CodingChallenge> findByUserIdAndSubjectIdOrderByCreatedAtDesc(UUID userId, UUID subjectId);
    List<CodingChallenge> findByUserIdAndTopicIdOrderByCreatedAtDesc(UUID userId, UUID topicId);
    List<CodingChallenge> findByUserIdOrderByCreatedAtDesc(UUID userId);
}
