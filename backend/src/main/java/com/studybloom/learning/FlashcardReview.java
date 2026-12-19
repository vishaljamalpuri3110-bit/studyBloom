package com.studybloom.learning;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "flashcard_reviews")
public class FlashcardReview {

    @Id
    private UUID id;

    @Column(name = "flashcard_id", nullable = false, unique = true)
    private UUID flashcardId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false)
    private int repetition = 0;

    @Column(name = "interval_days", nullable = false)
    private int intervalDays = 0;

    @Column(name = "ease_factor", nullable = false)
    private double easeFactor = 2.5;

    @Column(name = "next_review_at", nullable = false)
    private Instant nextReviewAt;

    @Column(name = "last_rating", length = 16)
    private String lastRating;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    protected FlashcardReview() {}

    public FlashcardReview(UUID flashcardId, UUID userId) {
        this.id = UUID.randomUUID();
        this.flashcardId = flashcardId;
        this.userId = userId;
        this.nextReviewAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getFlashcardId() { return flashcardId; }
    public UUID getUserId() { return userId; }
    public int getRepetition() { return repetition; }
    public void setRepetition(int repetition) { this.repetition = repetition; }
    public int getIntervalDays() { return intervalDays; }
    public void setIntervalDays(int intervalDays) { this.intervalDays = intervalDays; }
    public double getEaseFactor() { return easeFactor; }
    public void setEaseFactor(double easeFactor) { this.easeFactor = easeFactor; }
    public Instant getNextReviewAt() { return nextReviewAt; }
    public void setNextReviewAt(Instant nextReviewAt) { this.nextReviewAt = nextReviewAt; }
    public String getLastRating() { return lastRating; }
    public void setLastRating(String lastRating) { this.lastRating = lastRating; }
    public Instant getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(Instant reviewedAt) { this.reviewedAt = reviewedAt; }
}
