package com.studybloom.learning;

import com.studybloom.identity.AuthDtos;
import com.studybloom.identity.CurrentStudentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class LearningAndFlashcardController {

    public record UpdateNotesRequest(@Size(max = 20000) String personalNotes) {}

    public record CreateFlashcardRequest(
            @NotNull UUID subjectId,
            UUID topicId,
            @NotBlank @Size(max = 2000) String frontText,
            @NotBlank @Size(max = 4000) String backText,
            Integer difficulty
    ) {
        public CreateFlashcardRequest(UUID subjectId, UUID topicId, String frontText, String backText) {
            this(subjectId, topicId, frontText, backText, 2);
        }
    }

    public record ReviewFlashcardRequest(@NotBlank String rating) {}

    private final LearningService learningService;
    private final CurrentStudentService currentStudentService;

    public LearningAndFlashcardController(
            LearningService learningService,
            CurrentStudentService currentStudentService
    ) {
        this.learningService = learningService;
        this.currentStudentService = currentStudentService;
    }

    @GetMapping("/api/learning/topics/{topicId}")
    public LearningService.LessonResponseDto getLesson(@PathVariable UUID topicId) {
        return learningService.getOrGenerateLesson(currentStudentService.requireUserId(), topicId, false);
    }

    @PostMapping("/api/learning/topics/{topicId}/generate")
    public LearningService.LessonResponseDto regenerateLesson(@PathVariable UUID topicId) {
        return learningService.getOrGenerateLesson(currentStudentService.requireUserId(), topicId, true);
    }

    @PostMapping("/api/learning/subjects/{subjectId}/generate-materials")
    public LearningService.BatchGenerationResult generateSubjectMaterials(@PathVariable UUID subjectId) {
        return learningService.generateMaterialsForSubject(currentStudentService.requireUserId(), subjectId);
    }

    @PutMapping("/api/learning/topics/{topicId}/notes")
    public LearningService.LessonResponseDto updateNotes(
            @PathVariable UUID topicId,
            @Valid @RequestBody UpdateNotesRequest req
    ) {
        return learningService.updateNotes(currentStudentService.requireUserId(), topicId, req.personalNotes());
    }

    @PostMapping("/api/learning/topics/{topicId}/complete")
    public LearningService.LessonResponseDto completeLesson(@PathVariable UUID topicId) {
        return learningService.markCompleted(currentStudentService.requireUserId(), topicId);
    }

    @GetMapping("/api/flashcards")
    public List<LearningService.FlashcardDto> listFlashcards(
            @RequestParam(required = false) UUID subjectId,
            @RequestParam(required = false) UUID topicId
    ) {
        return learningService.listFlashcards(currentStudentService.requireUserId(), subjectId, topicId);
    }

    @GetMapping("/api/flashcards/status")
    public LearningService.FlashcardStatusDto flashcardStatus(@RequestParam UUID subjectId) {
        return learningService.getSubjectFlashcardStatus(currentStudentService.requireUserId(), subjectId);
    }

    @GetMapping("/api/flashcards/due")
    public List<LearningService.FlashcardDto> dueFlashcards(@RequestParam(required = false) UUID subjectId) {
        return learningService.listDueFlashcards(currentStudentService.requireUserId(), subjectId);
    }

    @PostMapping("/api/flashcards")
    @ResponseStatus(HttpStatus.CREATED)
    public LearningService.FlashcardDto createFlashcard(@Valid @RequestBody CreateFlashcardRequest req) {
        return learningService.createFlashcard(
                currentStudentService.requireUserId(),
                req.subjectId(),
                req.topicId(),
                req.frontText(),
                req.backText(),
                "MANUAL",
                null,
                req.difficulty() != null ? req.difficulty() : 2
        );
    }

    @PostMapping("/api/flashcards/generate/{topicId}")
    @ResponseStatus(HttpStatus.CREATED)
    public List<LearningService.FlashcardDto> generateForTopic(@PathVariable UUID topicId) {
        return learningService.generateFlashcardsForTopic(currentStudentService.requireUserId(), topicId);
    }

    @PostMapping("/api/flashcards/generate/{topicId}/meta")
    @ResponseStatus(HttpStatus.CREATED)
    public LearningService.FlashcardGenerationResponse generateForTopicWithMeta(@PathVariable UUID topicId) {
        return learningService.generateFlashcardsForTopicWithMeta(currentStudentService.requireUserId(), topicId);
    }

    @PostMapping("/api/flashcards/generate-subject/{subjectId}")
    @ResponseStatus(HttpStatus.CREATED)
    public List<LearningService.FlashcardDto> generateForSubject(@PathVariable UUID subjectId) {
        return learningService.generateFlashcardsForSubject(currentStudentService.requireUserId(), subjectId);
    }

    @PostMapping("/api/flashcards/generate-subject/{subjectId}/batch")
    @ResponseStatus(HttpStatus.CREATED)
    public LearningService.FlashcardGenerationResponse generateForSubjectBatch(@PathVariable UUID subjectId) {
        return learningService.generateFlashcardsForSubjectBatch(currentStudentService.requireUserId(), subjectId);
    }

    @PostMapping("/api/flashcards/{flashcardId}/review")
    public LearningService.FlashcardDto review(
            @PathVariable UUID flashcardId,
            @Valid @RequestBody ReviewFlashcardRequest req
    ) {
        return learningService.reviewFlashcard(currentStudentService.requireUserId(), flashcardId, req.rating());
    }

    public record UpdateFlashcardRequest(
            @NotBlank @Size(max = 2000) String frontText,
            @NotBlank @Size(max = 4000) String backText,
            Integer difficulty
    ) {}

    @PutMapping("/api/flashcards/{flashcardId}")
    public LearningService.FlashcardDto updateFlashcard(
            @PathVariable UUID flashcardId,
            @Valid @RequestBody UpdateFlashcardRequest req
    ) {
        return learningService.updateFlashcard(
                currentStudentService.requireUserId(), flashcardId, req.frontText(), req.backText(), req.difficulty()
        );
    }

    @DeleteMapping("/api/flashcards/{flashcardId}")
    public AuthDtos.MessageResponse deleteFlashcard(@PathVariable UUID flashcardId) {
        learningService.deleteFlashcard(currentStudentService.requireUserId(), flashcardId);
        return new AuthDtos.MessageResponse("Flashcard deleted.");
    }
}
