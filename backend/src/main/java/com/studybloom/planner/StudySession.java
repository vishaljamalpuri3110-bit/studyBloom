package com.studybloom.planner;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "study_sessions")
public class StudySession {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "subject_id", nullable = false)
    private UUID subjectId;

    @Column(name = "topic_id")
    private UUID topicId;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    @Column(name = "activity_type", nullable = false, length = 32)
    private String activityType;

    @Column(nullable = false, length = 240)
    private String label;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    protected StudySession() {}

    public StudySession(UUID userId, UUID subjectId, UUID topicId, int durationMinutes, String activityType, String label) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.subjectId = subjectId;
        this.topicId = topicId;
        this.durationMinutes = durationMinutes;
        this.activityType = activityType;
        this.label = label;
        this.startedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public UUID getSubjectId() { return subjectId; }
    public UUID getTopicId() { return topicId; }
    public int getDurationMinutes() { return durationMinutes; }
    public String getActivityType() { return activityType; }
    public String getLabel() { return label; }
    public Instant getStartedAt() { return startedAt; }
}
