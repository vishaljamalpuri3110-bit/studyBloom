package com.studybloom.battles;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "battle_participants")
public class BattleParticipant {

    @Id
    private UUID id;

    @Column(name = "room_id", nullable = false)
    private UUID roomId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "display_name", nullable = false, length = 120)
    private String displayName;

    @Column(nullable = false)
    private int score = 0;

    @Column(nullable = false)
    private boolean ready = false;

    @Column(name = "last_answered_idx", nullable = false)
    private int lastAnsweredIdx = -1;

    @Column(name = "answers_json", nullable = false, columnDefinition = "TEXT")
    private String answersJson = "[]";

    @Column(name = "joined_at", nullable = false)
    private Instant joinedAt;

    protected BattleParticipant() {}

    public BattleParticipant(UUID roomId, UUID userId, String displayName) {
        this.id = UUID.randomUUID();
        this.roomId = roomId;
        this.userId = userId;
        this.displayName = displayName;
        this.answersJson = "[]";
        this.joinedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getRoomId() { return roomId; }
    public UUID getUserId() { return userId; }
    public String getDisplayName() { return displayName; }
    public int getScore() { return score; }
    public void setScore(int score) { this.score = score; }
    public boolean isReady() { return ready; }
    public void setReady(boolean ready) { this.ready = ready; }
    public int getLastAnsweredIdx() { return lastAnsweredIdx; }
    public void setLastAnsweredIdx(int lastAnsweredIdx) { this.lastAnsweredIdx = lastAnsweredIdx; }
    public String getAnswersJson() { return answersJson; }
    public void setAnswersJson(String answersJson) { this.answersJson = answersJson != null ? answersJson : "[]"; }
}
