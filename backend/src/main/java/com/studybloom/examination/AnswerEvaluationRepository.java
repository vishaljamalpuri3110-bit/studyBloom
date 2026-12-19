package com.studybloom.examination;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AnswerEvaluationRepository extends JpaRepository<AnswerEvaluation, UUID> {
    List<AnswerEvaluation> findByUserIdOrderByCreatedAtDesc(UUID userId);
}
