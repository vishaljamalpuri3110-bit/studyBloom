package com.studybloom.gamification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "student_badges")
public class StudentBadge {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "badge_id", nullable = false)
    private UUID badgeId;

    @Column(name = "earned_at", nullable = false)
    private Instant earnedAt;

    protected StudentBadge() {}

    public StudentBadge(UUID userId, UUID badgeId) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.badgeId = badgeId;
        this.earnedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public UUID getBadgeId() { return badgeId; }
    public Instant getEarnedAt() { return earnedAt; }
}
