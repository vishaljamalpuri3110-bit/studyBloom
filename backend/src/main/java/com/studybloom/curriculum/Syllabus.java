package com.studybloom.curriculum;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "syllabi")
public class Syllabus {

    @Id
    private UUID id;

    @Column(name = "subject_id", nullable = false)
    private UUID subjectId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "document_id")
    private UUID documentId;

    @Column(nullable = false, length = 32)
    private String status = "DRAFT";

    @Column(name = "ai_source", nullable = false, length = 32)
    private String aiSource = "GEMINI";

    @Column(name = "raw_structure_json", nullable = false, columnDefinition = "TEXT")
    private String rawStructureJson;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Syllabus() {}

    public Syllabus(UUID subjectId, UUID userId, UUID documentId, String aiSource, String rawStructureJson) {
        this.id = UUID.randomUUID();
        this.subjectId = subjectId;
        this.userId = userId;
        this.documentId = documentId;
        this.status = "DRAFT";
        this.aiSource = aiSource;
        this.rawStructureJson = rawStructureJson;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public UUID getId() { return id; }
    public UUID getSubjectId() { return subjectId; }
    public UUID getUserId() { return userId; }
    public UUID getDocumentId() { return documentId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; this.updatedAt = Instant.now(); }
    public String getAiSource() { return aiSource; }
    public String getRawStructureJson() { return rawStructureJson; }
    public void setRawStructureJson(String rawStructureJson) { this.rawStructureJson = rawStructureJson; this.updatedAt = Instant.now(); }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
