package com.studybloom.learning;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface FlashcardRepository extends JpaRepository<Flashcard, UUID> {
    List<Flashcard> findByUserIdOrderByCreatedAtDesc(UUID userId);
    List<Flashcard> findByUserIdAndSubjectIdOrderByCreatedAtDesc(UUID userId, UUID subjectId);
    List<Flashcard> findByUserIdAndTopicIdOrderByCreatedAtDesc(UUID userId, UUID topicId);
}
