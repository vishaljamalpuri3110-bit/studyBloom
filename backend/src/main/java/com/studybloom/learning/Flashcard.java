package com.studybloom.learning;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "flashcards")
public class Flashcard {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "subject_id", nullable = false)
    private UUID subjectId;

    @Column(name = "topic_id")
    private UUID topicId;

    @Column(name = "front_text", nullable = false, columnDefinition = "TEXT")
    private String frontText;

    @Column(name = "back_text", nullable = false, columnDefinition = "TEXT")
    private String backText;

    @Column(name = "source_type", nullable = false, length = 32)
    private String sourceType = "MANUAL";

    @Column(name = "source_label", length = 255)
    private String sourceLabel;

    @Column(nullable = false)
    private int difficulty = 2;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Flashcard() {}

    public Flashcard(UUID userId, UUID subjectId, UUID topicId, String frontText, String backText, String sourceType, String sourceLabel, int difficulty) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.subjectId = subjectId;
        this.topicId = topicId;
        this.frontText = frontText.trim();
        this.backText = backText.trim();
        this.sourceType = sourceType != null ? sourceType : "MANUAL";
        this.sourceLabel = sourceLabel;
        this.difficulty = Math.max(1, Math.min(3, difficulty <= 0 ? 2 : difficulty));
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public UUID getSubjectId() { return subjectId; }
    public UUID getTopicId() { return topicId; }
    public String getFrontText() { return frontText; }
    public void setFrontText(String frontText) { this.frontText = frontText.trim(); }
    public String getBackText() { return backText; }
    public void setBackText(String backText) { this.backText = backText.trim(); }
    public String getSourceType() { return sourceType; }
    public String getSourceLabel() { return sourceLabel; }
    public int getDifficulty() { return difficulty; }
    public void setDifficulty(int difficulty) { this.difficulty = Math.max(1, Math.min(3, difficulty)); }
    public Instant getCreatedAt() { return createdAt; }
}
