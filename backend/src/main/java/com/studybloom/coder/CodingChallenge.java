package com.studybloom.coder;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "coding_challenges")
public class CodingChallenge {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "subject_id", nullable = false)
    private UUID subjectId;

    @Column(name = "topic_id")
    private UUID topicId;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String prompt;

    @Column(name = "language_default", nullable = false, length = 32)
    private String languageDefault = "java";

    @Column(name = "starter_code_json", nullable = false, columnDefinition = "TEXT")
    private String starterCodeJson;

    @Column(name = "test_cases_json", nullable = false, columnDefinition = "TEXT")
    private String testCasesJson;

    @Column(nullable = false)
    private int difficulty = 1;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected CodingChallenge() {}

    public CodingChallenge(
            UUID userId,
            UUID subjectId,
            UUID topicId,
            String title,
            String prompt,
            String languageDefault,
            String starterCodeJson,
            String testCasesJson,
            int difficulty
    ) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.subjectId = subjectId;
        this.topicId = topicId;
        this.title = title;
        this.prompt = prompt;
        this.languageDefault = languageDefault;
        this.starterCodeJson = starterCodeJson;
        this.testCasesJson = testCasesJson;
        this.difficulty = difficulty;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public UUID getSubjectId() { return subjectId; }
    public UUID getTopicId() { return topicId; }
    public String getTitle() { return title; }
    public String getPrompt() { return prompt; }
    public String getLanguageDefault() { return languageDefault; }
    public String getStarterCodeJson() { return starterCodeJson; }
    public String getTestCasesJson() { return testCasesJson; }
    public int getDifficulty() { return difficulty; }
    public Instant getCreatedAt() { return createdAt; }
}
