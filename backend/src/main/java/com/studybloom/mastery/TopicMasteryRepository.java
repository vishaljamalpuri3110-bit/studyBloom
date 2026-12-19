package com.studybloom.mastery;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TopicMasteryRepository extends JpaRepository<TopicMastery, UUID> {
    Optional<TopicMastery> findByUserIdAndTopicId(UUID userId, UUID topicId);
    List<TopicMastery> findByUserIdAndSubjectId(UUID userId, UUID subjectId);
    List<TopicMastery> findByUserId(UUID userId);
}
