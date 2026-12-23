package com.studybloom.examination;

import com.studybloom.ai.PyqAnalyzerAi;
import com.studybloom.identity.CurrentStudentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class ExaminationController {

    public record PyqAnalyzePayload(
            @NotNull UUID subjectId,
            @NotNull UUID documentId,
            Integer examYear,
            @Size(max = 200) String title
    ) {}

    public record UpdatePyqQuestionPayload(
            @Size(max = 32) String questionNumber,
            @Size(max = 120) String sectionLabel,
            @Size(max = 4000) String questionText,
            UUID topicId,
            Integer marks,
            Boolean approved
    ) {}

    public record BulkApprovePayload(List<UUID> questionIds) {}
    public record SplitQuestionPayload(@NotBlank @Size(max = 4000) String firstText, @NotBlank @Size(max = 4000) String secondText) {}
    public record MergeQuestionsPayload(@NotNull UUID primaryId, @NotNull UUID secondaryId) {}

    public record EvaluatePayload(
            @NotNull UUID subjectId,
            UUID topicId,
            @NotBlank @Size(max = 4000) String questionText,
            @NotBlank @Size(max = 12000) String studentAnswer,
            @Size(max = 4000) String rubricText,
            Integer maxMarks
    ) {}

    private final ExaminationService examinationService;
    private final CurrentStudentService currentStudentService;

    public ExaminationController(
            ExaminationService examinationService,
            CurrentStudentService currentStudentService
    ) {
        this.examinationService = examinationService;
        this.currentStudentService = currentStudentService;
    }

    @PostMapping("/api/pyq/analyze")
    public ExaminationService.PyqTrendsResponse analyze(@Valid @RequestBody PyqAnalyzePayload req) {
        return examinationService.analyzePyqDocument(
                currentStudentService.requireUserId(),
                new ExaminationService.PyqAnalyzeRequest(req.subjectId(), req.documentId(), req.examYear(), req.title())
        );
    }

    @PutMapping("/api/pyq/questions/{questionId}")
    public ExaminationService.PyqQuestionDto updateQuestion(
            @PathVariable UUID questionId,
            @Valid @RequestBody UpdatePyqQuestionPayload req
    ) {
        return examinationService.updateQuestion(
                currentStudentService.requireUserId(),
                questionId,
                new ExaminationService.UpdatePyqQuestionRequest(
                        req.questionNumber(), req.sectionLabel(), req.questionText(),
                        req.topicId(), req.marks(), req.approved()
                )
        );
    }

    @PostMapping("/api/pyq/questions/{questionId}/approve")
    public ExaminationService.PyqQuestionDto approveQuestion(@PathVariable UUID questionId) {
        return examinationService.updateQuestion(
                currentStudentService.requireUserId(),
                questionId,
                new ExaminationService.UpdatePyqQuestionRequest(null, null, null, null, null, true)
        );
    }

    @PostMapping("/api/pyq/subjects/{subjectId}/approve-bulk")
    public java.util.Map<String, Integer> bulkApprove(
            @PathVariable UUID subjectId,
            @RequestBody BulkApprovePayload req
    ) {
        int count = examinationService.bulkApproveQuestions(currentStudentService.requireUserId(), subjectId, req.questionIds());
        return java.util.Map.of("approvedCount", count);
    }

    @PostMapping("/api/pyq/subjects/{subjectId}/deduplicate")
    public java.util.Map<String, Integer> deduplicate(@PathVariable UUID subjectId) {
        int removed = examinationService.deduplicateSubjectQuestions(currentStudentService.requireUserId(), subjectId);
        return java.util.Map.of("removedCount", removed);
    }

    @PostMapping("/api/pyq/questions/{questionId}/split")
    public List<ExaminationService.PyqQuestionDto> split(
            @PathVariable UUID questionId,
            @Valid @RequestBody SplitQuestionPayload req
    ) {
        return examinationService.splitQuestion(currentStudentService.requireUserId(), questionId, req.firstText(), req.secondText());
    }

    @PostMapping("/api/pyq/questions/merge")
    public ExaminationService.PyqQuestionDto merge(@Valid @RequestBody MergeQuestionsPayload req) {
        return examinationService.mergeQuestions(currentStudentService.requireUserId(), req.primaryId(), req.secondaryId());
    }

    @DeleteMapping("/api/pyq/questions/{questionId}")
    public void deleteQuestion(@PathVariable UUID questionId) {
        examinationService.deleteQuestion(currentStudentService.requireUserId(), questionId);
    }

    @GetMapping("/api/pyq/subjects/{subjectId}/trends")
    public ExaminationService.PyqTrendsResponse trends(@PathVariable UUID subjectId) {
        return examinationService.getTrends(currentStudentService.requireUserId(), subjectId);
    }

    @PostMapping("/api/pyq/subjects/{subjectId}/practice")
    public List<PyqAnalyzerAi.PracticeQuestion> generatePractice(
            @PathVariable UUID subjectId,
            @RequestBody ExaminationService.PracticeGenRequest req
    ) {
        return examinationService.generatePractice(currentStudentService.requireUserId(), subjectId, req);
    }

    @GetMapping("/api/pyq/topics/{topicId}/questions")
    public List<ExaminationService.PyqQuestionDto> topicQuestions(@PathVariable UUID topicId) {
        return examinationService.getQuestionsForTopic(currentStudentService.requireUserId(), topicId);
    }

    @PostMapping("/api/examiner/evaluate")
    public ExaminationService.EvaluateAnswerResponse evaluate(@Valid @RequestBody EvaluatePayload req) {
        return examinationService.evaluateDescriptiveAnswer(
                currentStudentService.requireUserId(),
                new ExaminationService.EvaluateAnswerRequest(
                        req.subjectId(), req.topicId(), req.questionText(), req.studentAnswer(), req.rubricText(), req.maxMarks()
                )
        );
    }

    @GetMapping("/api/examiner/history")
    public List<ExaminationService.EvaluateAnswerResponse> history() {
        return examinationService.evaluationHistory(currentStudentService.requireUserId());
    }
}
