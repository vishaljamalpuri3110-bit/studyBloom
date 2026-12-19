package com.studybloom.examination;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "pyq_questions")
public class PyqQuestion {

    @Id
    private UUID id;

    @Column(name = "pyq_paper_id", nullable = false)
    private UUID pyqPaperId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "subject_id", nullable = false)
    private UUID subjectId;

    @Column(name = "topic_id")
    private UUID topicId;

    @Column(name = "question_number", length = 32)
    private String questionNumber;

    @Column(name = "section_label", length = 120)
    private String sectionLabel;

    @Column(name = "question_text", nullable = false, columnDefinition = "TEXT")
    private String questionText;

    @Column(name = "page_number", nullable = false)
    private int pageNumber = 1;

    @Column(nullable = false)
    private int marks = 5;

    @Column(nullable = false)
    private int difficulty = 2;

    @Column(nullable = false, length = 16)
    private String confidence = "MEDIUM";

    @Column(nullable = false)
    private boolean approved = false;

    @Column(name = "question_hash", nullable = false, length = 64)
    private String questionHash;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected PyqQuestion() {}

    public PyqQuestion(
            UUID pyqPaperId,
            UUID userId,
            UUID subjectId,
            UUID topicId,
            String questionNumber,
            String sectionLabel,
            String questionText,
            int pageNumber,
            int marks,
            int difficulty,
            String confidence,
            boolean approved,
            String questionHash
    ) {
        this.id = UUID.randomUUID();
        this.pyqPaperId = pyqPaperId;
        this.userId = userId;
        this.subjectId = subjectId;
        this.topicId = topicId;
        this.questionNumber = questionNumber;
        this.sectionLabel = sectionLabel;
        this.questionText = questionText;
        this.pageNumber = pageNumber;
        this.marks = marks;
        this.difficulty = difficulty;
        this.confidence = confidence != null ? confidence : "MEDIUM";
        this.approved = approved;
        this.questionHash = questionHash;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getPyqPaperId() { return pyqPaperId; }
    public UUID getUserId() { return userId; }
    public UUID getSubjectId() { return subjectId; }
    public UUID getTopicId() { return topicId; }
    public void setTopicId(UUID topicId) { this.topicId = topicId; }
    public String getQuestionNumber() { return questionNumber; }
    public void setQuestionNumber(String questionNumber) { this.questionNumber = questionNumber; }
    public String getSectionLabel() { return sectionLabel; }
    public void setSectionLabel(String sectionLabel) { this.sectionLabel = sectionLabel; }
    public String getQuestionText() { return questionText; }
    public void setQuestionText(String questionText) { this.questionText = questionText; }
    public int getPageNumber() { return pageNumber; }
    public int getMarks() { return marks; }
    public void setMarks(int marks) { this.marks = marks; }
    public int getDifficulty() { return difficulty; }
    public String getConfidence() { return confidence; }
    public void setConfidence(String confidence) { this.confidence = confidence; }
    public boolean isApproved() { return approved; }
    public void setApproved(boolean approved) { this.approved = approved; }
    public String getQuestionHash() { return questionHash; }
    public void setQuestionHash(String questionHash) { this.questionHash = questionHash; }
}
