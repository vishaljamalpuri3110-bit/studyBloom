package com.studybloom.assessment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "quiz_attempts")
public class QuizAttempt {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "subject_id", nullable = false)
    private UUID subjectId;

    @Column(name = "topic_id")
    private UUID topicId;

    @Column(nullable = false, length = 24)
    private String mode;

    @Column(nullable = false)
    private int score = 0;

    @Column(nullable = false)
    private int total = 0;

    @Column(name = "current_difficulty", nullable = false)
    private int currentDifficulty = 1;

    @Column(name = "consecutive_correct", nullable = false)
    private int consecutiveCorrect = 0;

    @Column(name = "consecutive_wrong", nullable = false)
    private int consecutiveWrong = 0;

    @Column(name = "visibility_warnings", nullable = false)
    private int visibilityWarnings = 0;

    @Column(name = "answers_json", nullable = false, columnDefinition = "TEXT")
    private String answersJson = "[]";

    @Column(nullable = false, length = 24)
    private String status = "IN_PROGRESS";

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected QuizAttempt() {}

    public QuizAttempt(UUID userId, UUID subjectId, UUID topicId, String mode, int total, int initialDifficulty) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.subjectId = subjectId;
        this.topicId = topicId;
        this.mode = mode;
        this.total = total;
        this.currentDifficulty = initialDifficulty;
        this.startedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public UUID getSubjectId() { return subjectId; }
    public UUID getTopicId() { return topicId; }
    public String getMode() { return mode; }
    public int getScore() { return score; }
    public void setScore(int score) { this.score = score; }
    public int getTotal() { return total; }
    public void setTotal(int total) { this.total = total; }
    public int getCurrentDifficulty() { return currentDifficulty; }
    public void setCurrentDifficulty(int currentDifficulty) { this.currentDifficulty = currentDifficulty; }
    public int getConsecutiveCorrect() { return consecutiveCorrect; }
    public void setConsecutiveCorrect(int consecutiveCorrect) { this.consecutiveCorrect = consecutiveCorrect; }
    public int getConsecutiveWrong() { return consecutiveWrong; }
    public void setConsecutiveWrong(int consecutiveWrong) { this.consecutiveWrong = consecutiveWrong; }
    public int getVisibilityWarnings() { return visibilityWarnings; }
    public void setVisibilityWarnings(int visibilityWarnings) { this.visibilityWarnings = visibilityWarnings; }
    public String getAnswersJson() { return answersJson; }
    public void setAnswersJson(String answersJson) { this.answersJson = answersJson; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
}
