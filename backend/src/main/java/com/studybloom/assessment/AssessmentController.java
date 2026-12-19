package com.studybloom.assessment;

import com.studybloom.identity.AuthDtos;
import com.studybloom.identity.CurrentStudentService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/practice")
public class AssessmentController {

    public record SubmitAttemptRequest(
            List<AssessmentService.AnswerSubmission> answers,
            int visibilityWarnings
    ) {}

    private final AssessmentService assessmentService;
    private final CurrentStudentService currentStudentService;

    public AssessmentController(AssessmentService assessmentService, CurrentStudentService currentStudentService) {
        this.assessmentService = assessmentService;
        this.currentStudentService = currentStudentService;
    }

    @PostMapping("/topics/{topicId}/start")
    public AssessmentService.QuizStartResponse startTopicPractice(
            @PathVariable UUID topicId,
            @RequestParam(defaultValue = "0") int difficulty
    ) {
        return assessmentService.startTopicPractice(currentStudentService.requireUserId(), topicId, difficulty);
    }

    @PostMapping("/exam-sim/{subjectId}/start")
    public AssessmentService.QuizStartResponse startExamSim(@PathVariable UUID subjectId) {
        return assessmentService.startExamSimulation(currentStudentService.requireUserId(), subjectId);
    }

    @PostMapping("/attempts/{attemptId}/autosave")
    public AuthDtos.MessageResponse autosave(
            @PathVariable UUID attemptId,
            @Valid @RequestBody SubmitAttemptRequest req
    ) {
        assessmentService.autosaveProgress(
                currentStudentService.requireUserId(), attemptId, req.answers(), req.visibilityWarnings()
        );
        return new AuthDtos.MessageResponse("Autosaved.");
    }

    @PostMapping("/attempts/{attemptId}/submit")
    public AssessmentService.QuizSubmitResponse submit(
            @PathVariable UUID attemptId,
            @Valid @RequestBody SubmitAttemptRequest req
    ) {
        return assessmentService.submitAttempt(
                currentStudentService.requireUserId(), attemptId, req.answers(), req.visibilityWarnings()
        );
    }

    @GetMapping("/topics/{topicId}/questions")
    public List<AssessmentService.QuestionPublicDto> questionBank(@PathVariable UUID topicId) {
        return assessmentService.listQuestionsForTopic(currentStudentService.requireUserId(), topicId);
    }

    @GetMapping("/history")
    public List<QuizAttempt> history() {
        return assessmentService.history(currentStudentService.requireUserId());
    }
}
