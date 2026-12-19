package com.studybloom.examination;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PyqQuestionRepository extends JpaRepository<PyqQuestion, UUID> {
    List<PyqQuestion> findByUserIdAndSubjectIdOrderByCreatedAtDesc(UUID userId, UUID subjectId);
    List<PyqQuestion> findByUserIdAndTopicIdOrderByCreatedAtDesc(UUID userId, UUID topicId);
}
