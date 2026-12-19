package com.studybloom.planner;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface StudyPlanRepository extends JpaRepository<StudyPlan, UUID> {
    List<StudyPlan> findByUserIdAndSubjectIdOrderByCreatedAtDesc(UUID userId, UUID subjectId);
}
