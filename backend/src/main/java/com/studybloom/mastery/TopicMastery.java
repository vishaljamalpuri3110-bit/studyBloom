package com.studybloom.mastery;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "topic_mastery")
public class TopicMastery {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "subject_id", nullable = false)
    private UUID subjectId;

    @Column(name = "topic_id", nullable = false)
    private UUID topicId;

    @Column(name = "mastery_score", nullable = false)
    private double masteryScore = 0.0;

    @Column(name = "status_band", nullable = false, length = 16)
    private String statusBand = "RED";

    @Column(name = "mistake_count", nullable = false)
    private int mistakeCount = 0;

    @Column(name = "attempts_count", nullable = false)
    private int attemptsCount = 0;

    @Column(name = "lesson_completed", nullable = false)
    private boolean lessonCompleted = false;

    @Column(name = "last_practiced_at")
    private Instant lastPracticedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected TopicMastery() {}

    public TopicMastery(UUID userId, UUID subjectId, UUID topicId) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.subjectId = subjectId;
        this.topicId = topicId;
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public UUID getSubjectId() { return subjectId; }
    public UUID getTopicId() { return topicId; }
    public double getMasteryScore() { return masteryScore; }
    public void setMasteryScore(double masteryScore) { this.masteryScore = masteryScore; this.updatedAt = Instant.now(); }
    public String getStatusBand() { return statusBand; }
    public void setStatusBand(String statusBand) { this.statusBand = statusBand; }
    public int getMistakeCount() { return mistakeCount; }
    public void setMistakeCount(int mistakeCount) { this.mistakeCount = mistakeCount; }
    public int getAttemptsCount() { return attemptsCount; }
    public void setAttemptsCount(int attemptsCount) { this.attemptsCount = attemptsCount; }
    public boolean isLessonCompleted() { return lessonCompleted; }
    public void setLessonCompleted(boolean lessonCompleted) { this.lessonCompleted = lessonCompleted; }
    public Instant getLastPracticedAt() { return lastPracticedAt; }
    public void setLastPracticedAt(Instant lastPracticedAt) { this.lastPracticedAt = lastPracticedAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
