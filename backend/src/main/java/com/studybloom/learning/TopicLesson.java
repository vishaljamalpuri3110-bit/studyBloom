package com.studybloom.learning;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "topic_lessons")
public class TopicLesson {

    @Id
    private UUID id;

    @Column(name = "topic_id", nullable = false, unique = true)
    private UUID topicId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "subject_id", nullable = false)
    private UUID subjectId;

    @Column(name = "concept_explanation", nullable = false, columnDefinition = "TEXT")
    private String conceptExplanation;

    @Column(name = "steps_json", nullable = false, columnDefinition = "TEXT")
    private String stepsJson;

    @Column(name = "examples_json", nullable = false, columnDefinition = "TEXT")
    private String examplesJson;

    @Column(name = "mermaid_syntax", columnDefinition = "TEXT")
    private String mermaidSyntax;

    @Column(name = "resources_json", nullable = false, columnDefinition = "TEXT")
    private String resourcesJson;

    @Column(name = "personal_notes", columnDefinition = "TEXT")
    private String personalNotes;

    @Column(name = "ai_source", nullable = false, length = 32)
    private String aiSource = "GEMINI";

    @Column(nullable = false)
    private boolean completed = false;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected TopicLesson() {}

    public TopicLesson(
            UUID topicId,
            UUID userId,
            UUID subjectId,
            String conceptExplanation,
            String stepsJson,
            String examplesJson,
            String mermaidSyntax,
            String resourcesJson,
            String aiSource
    ) {
        this.id = UUID.randomUUID();
        this.topicId = topicId;
        this.userId = userId;
        this.subjectId = subjectId;
        this.conceptExplanation = conceptExplanation;
        this.stepsJson = stepsJson;
        this.examplesJson = examplesJson;
        this.mermaidSyntax = mermaidSyntax;
        this.resourcesJson = resourcesJson;
        this.aiSource = aiSource;
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getTopicId() { return topicId; }
    public UUID getUserId() { return userId; }
    public UUID getSubjectId() { return subjectId; }
    public String getConceptExplanation() { return conceptExplanation; }
    public void setConceptExplanation(String conceptExplanation) { this.conceptExplanation = conceptExplanation; this.updatedAt = Instant.now(); }
    public String getStepsJson() { return stepsJson; }
    public void setStepsJson(String stepsJson) { this.stepsJson = stepsJson; this.updatedAt = Instant.now(); }
    public String getExamplesJson() { return examplesJson; }
    public void setExamplesJson(String examplesJson) { this.examplesJson = examplesJson; this.updatedAt = Instant.now(); }
    public String getMermaidSyntax() { return mermaidSyntax; }
    public void setMermaidSyntax(String mermaidSyntax) { this.mermaidSyntax = mermaidSyntax; this.updatedAt = Instant.now(); }
    public String getResourcesJson() { return resourcesJson; }
    public void setResourcesJson(String resourcesJson) { this.resourcesJson = resourcesJson; this.updatedAt = Instant.now(); }
    public String getPersonalNotes() { return personalNotes; }
    public void setPersonalNotes(String personalNotes) { this.personalNotes = personalNotes; this.updatedAt = Instant.now(); }
    public String getAiSource() { return aiSource; }
    public void setAiSource(String aiSource) { this.aiSource = aiSource; }
    public boolean isCompleted() { return completed; }
    public void setCompleted(boolean completed) {
        this.completed = completed;
        this.completedAt = completed ? Instant.now() : null;
        this.updatedAt = Instant.now();
    }
    public Instant getCompletedAt() { return completedAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
