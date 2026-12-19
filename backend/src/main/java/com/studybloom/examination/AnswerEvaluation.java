package com.studybloom.examination;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "answer_evaluations")
public class AnswerEvaluation {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "subject_id", nullable = false)
    private UUID subjectId;

    @Column(name = "topic_id")
    private UUID topicId;

    @Column(name = "question_text", nullable = false, columnDefinition = "TEXT")
    private String questionText;

    @Column(name = "student_answer", nullable = false, columnDefinition = "TEXT")
    private String studentAnswer;

    @Column(name = "rubric_text", columnDefinition = "TEXT")
    private String rubricText;

    @Column(name = "score_out_of_10", nullable = false)
    private int scoreOutOf10;

    @Column(name = "feedback_json", nullable = false, columnDefinition = "TEXT")
    private String feedbackJson;

    @Column(name = "ai_source", nullable = false, length = 32)
    private String aiSource;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AnswerEvaluation() {}

    public AnswerEvaluation(
            UUID userId,
            UUID subjectId,
            UUID topicId,
            String questionText,
            String studentAnswer,
            String rubricText,
            int scoreOutOf10,
            String feedbackJson,
            String aiSource
    ) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.subjectId = subjectId;
        this.topicId = topicId;
        this.questionText = questionText;
        this.studentAnswer = studentAnswer;
        this.rubricText = rubricText;
        this.scoreOutOf10 = scoreOutOf10;
        this.feedbackJson = feedbackJson;
        this.aiSource = aiSource;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public UUID getSubjectId() { return subjectId; }
    public UUID getTopicId() { return topicId; }
    public String getQuestionText() { return questionText; }
    public String getStudentAnswer() { return studentAnswer; }
    public String getRubricText() { return rubricText; }
    public int getScoreOutOf10() { return scoreOutOf10; }
    public String getFeedbackJson() { return feedbackJson; }
    public String getAiSource() { return aiSource; }
    public Instant getCreatedAt() { return createdAt; }
}
