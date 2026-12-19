package com.studybloom.battles;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "battle_rooms")
public class BattleRoom {

    @Id
    private UUID id;

    @Column(name = "host_user_id", nullable = false)
    private UUID hostUserId;

    @Column(name = "subject_id")
    private UUID subjectId;

    @Column(name = "room_code", nullable = false, unique = true, length = 16)
    private String roomCode;

    @Column(nullable = false, length = 160)
    private String title;

    @Column(nullable = false, length = 24)
    private String status = "WAITING";

    @Column(name = "questions_json", nullable = false, columnDefinition = "TEXT")
    private String questionsJson = "[]";

    @Column(name = "current_question_idx", nullable = false)
    private int currentQuestionIdx = 0;

    @Column(name = "question_started_at")
    private Instant questionStartedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected BattleRoom() {}

    public BattleRoom(UUID hostUserId, UUID subjectId, String roomCode, String title, String questionsJson) {
        this.id = UUID.randomUUID();
        this.hostUserId = hostUserId;
        this.subjectId = subjectId;
        this.roomCode = roomCode;
        this.title = title;
        this.questionsJson = questionsJson;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getHostUserId() { return hostUserId; }
    public UUID getSubjectId() { return subjectId; }
    public String getRoomCode() { return roomCode; }
    public String getTitle() { return title; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getQuestionsJson() { return questionsJson; }
    public int getCurrentQuestionIdx() { return currentQuestionIdx; }
    public void setCurrentQuestionIdx(int currentQuestionIdx) { this.currentQuestionIdx = currentQuestionIdx; }
    public Instant getQuestionStartedAt() { return questionStartedAt; }
    public void setQuestionStartedAt(Instant questionStartedAt) { this.questionStartedAt = questionStartedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
