package com.studybloom.planner;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "study_plans")
public class StudyPlan {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "subject_id", nullable = false)
    private UUID subjectId;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "exam_date")
    private LocalDate examDate;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected StudyPlan() {}

    public StudyPlan(UUID userId, UUID subjectId, String title, LocalDate examDate) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.subjectId = subjectId;
        this.title = title;
        this.examDate = examDate;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public UUID getSubjectId() { return subjectId; }
    public String getTitle() { return title; }
    public LocalDate getExamDate() { return examDate; }
    public Instant getCreatedAt() { return createdAt; }
}
