package com.studybloom.examination;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "pyq_papers")
public class PyqPaper {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "subject_id", nullable = false)
    private UUID subjectId;

    @Column(name = "document_id")
    private UUID documentId;

    @Column(name = "exam_year")
    private Integer examYear;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "ai_source", nullable = false, length = 32)
    private String aiSource = "GEMINI";

    @Column(nullable = false, length = 32)
    private String status = "ANALYZED";

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected PyqPaper() {}

    public PyqPaper(UUID userId, UUID subjectId, UUID documentId, Integer examYear, String title, String aiSource) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.subjectId = subjectId;
        this.documentId = documentId;
        this.examYear = examYear;
        this.title = title;
        this.aiSource = aiSource;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public UUID getSubjectId() { return subjectId; }
    public UUID getDocumentId() { return documentId; }
    public Integer getExamYear() { return examYear; }
    public String getTitle() { return title; }
    public String getAiSource() { return aiSource; }
    public String getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
}
