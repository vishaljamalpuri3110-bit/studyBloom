package com.studybloom.assessment;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface QuestionRepository extends JpaRepository<Question, UUID> {
    List<Question> findByUserIdAndTopicIdOrderByCreatedAtAsc(UUID userId, UUID topicId);
    List<Question> findByUserIdAndTopicIdAndDifficulty(UUID userId, UUID topicId, int difficulty);
    List<Question> findByUserIdAndSubjectIdOrderByCreatedAtAsc(UUID userId, UUID subjectId);
}
