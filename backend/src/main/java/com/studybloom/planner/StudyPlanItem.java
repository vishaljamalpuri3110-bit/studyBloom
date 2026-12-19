package com.studybloom.planner;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "study_plan_items")
public class StudyPlanItem {

    @Id
    private UUID id;

    @Column(name = "plan_id", nullable = false)
    private UUID planId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "subject_id", nullable = false)
    private UUID subjectId;

    @Column(name = "topic_id", nullable = false)
    private UUID topicId;

    @Column(name = "scheduled_date", nullable = false)
    private LocalDate scheduledDate;

    @Column(name = "priority_score", nullable = false)
    private double priorityScore;

    @Column(name = "planned_minutes", nullable = false)
    private int plannedMinutes;

    @Column(nullable = false)
    private boolean completed = false;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected StudyPlanItem() {}

    public StudyPlanItem(
            UUID planId,
            UUID userId,
            UUID subjectId,
            UUID topicId,
            LocalDate scheduledDate,
            double priorityScore,
            int plannedMinutes
    ) {
        this.id = UUID.randomUUID();
        this.planId = planId;
        this.userId = userId;
        this.subjectId = subjectId;
        this.topicId = topicId;
        this.scheduledDate = scheduledDate;
        this.priorityScore = priorityScore;
        this.plannedMinutes = plannedMinutes;
    }

    public UUID getId() { return id; }
    public UUID getPlanId() { return planId; }
    public UUID getUserId() { return userId; }
    public UUID getSubjectId() { return subjectId; }
    public UUID getTopicId() { return topicId; }
    public LocalDate getScheduledDate() { return scheduledDate; }
    public void setScheduledDate(LocalDate scheduledDate) { this.scheduledDate = scheduledDate; }
    public double getPriorityScore() { return priorityScore; }
    public int getPlannedMinutes() { return plannedMinutes; }
    public boolean isCompleted() { return completed; }
    public void setCompleted(boolean completed) {
        this.completed = completed;
        this.completedAt = completed ? Instant.now() : null;
    }
    public Instant getCompletedAt() { return completedAt; }
}
