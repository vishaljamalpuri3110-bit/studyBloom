package com.studybloom.planner;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface StudyPlanItemRepository extends JpaRepository<StudyPlanItem, UUID> {
    List<StudyPlanItem> findByPlanIdOrderByScheduledDateAscPriorityScoreDesc(UUID planId);
    List<StudyPlanItem> findByUserIdAndScheduledDateOrderByPriorityScoreDesc(UUID userId, LocalDate scheduledDate);
    List<StudyPlanItem> findByUserIdAndCompletedFalseAndScheduledDateBefore(UUID userId, LocalDate date);
}
