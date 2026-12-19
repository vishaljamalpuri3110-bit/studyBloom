package com.studybloom.documents;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "study_notes")
public class StudyNote {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "subject_id", nullable = false)
    private UUID subjectId;

    @Column(name = "topic_id")
    private UUID topicId;

    @Column(name = "source_type", nullable = false, length = 24)
    private String sourceType;

    @Column(name = "source_reference", nullable = false, length = 500)
    private String sourceReference;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String summary;

    @Column(name = "structured_markdown", nullable = false, columnDefinition = "TEXT")
    private String structuredMarkdown;

    @Column(name = "ai_source", nullable = false, length = 32)
    private String aiSource;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected StudyNote() {}

    public StudyNote(
            UUID userId,
            UUID subjectId,
            UUID topicId,
            String sourceType,
            String sourceReference,
            String title,
            String summary,
            String structuredMarkdown,
            String aiSource
    ) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.subjectId = subjectId;
        this.topicId = topicId;
        this.sourceType = sourceType;
        this.sourceReference = sourceReference;
        this.title = title;
        this.summary = summary;
        this.structuredMarkdown = structuredMarkdown;
        this.aiSource = aiSource;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public UUID getSubjectId() { return subjectId; }
    public UUID getTopicId() { return topicId; }
    public String getSourceType() { return sourceType; }
    public String getSourceReference() { return sourceReference; }
    public String getTitle() { return title; }
    public String getSummary() { return summary; }
    public String getStructuredMarkdown() { return structuredMarkdown; }
    public String getAiSource() { return aiSource; }
    public Instant getCreatedAt() { return createdAt; }
}
