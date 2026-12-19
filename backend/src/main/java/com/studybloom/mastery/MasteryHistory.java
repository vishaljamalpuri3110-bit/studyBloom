package com.studybloom.mastery;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "mastery_history")
public class MasteryHistory {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "subject_id", nullable = false)
    private UUID subjectId;

    @Column(name = "topic_id", nullable = false)
    private UUID topicId;

    @Column(name = "mastery_score", nullable = false)
    private double masteryScore;

    @Column(name = "trigger_source", nullable = false, length = 40)
    private String triggerSource;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    protected MasteryHistory() {}

    public MasteryHistory(UUID userId, UUID subjectId, UUID topicId, double masteryScore, String triggerSource) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.subjectId = subjectId;
        this.topicId = topicId;
        this.masteryScore = masteryScore;
        this.triggerSource = triggerSource;
        this.recordedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getTopicId() { return topicId; }
    public double getMasteryScore() { return masteryScore; }
    public String getTriggerSource() { return triggerSource; }
    public Instant getRecordedAt() { return recordedAt; }
}
