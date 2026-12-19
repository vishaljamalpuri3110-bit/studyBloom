package com.studybloom.documents;

import com.studybloom.ai.ContentGeneratorAi;
import com.studybloom.common.OwnershipGuard;
import com.studybloom.common.StudyBloomException;
import com.studybloom.curriculum.Subject;
import com.studybloom.curriculum.SubjectRepository;
import com.studybloom.curriculum.Topic;
import com.studybloom.curriculum.TopicRepository;
import com.studybloom.gamification.GamificationService;
import com.studybloom.identity.CurrentStudentService;
import com.studybloom.learning.LearningService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/notes")
public class NotesController {

    public record YoutubeNotesRequest(
            @NotNull UUID subjectId,
            UUID topicId,
            @NotBlank @Size(max = 500) String videoUrl,
            @Size(max = 12000) String fallbackTranscriptText
    ) {}

    public record NoteCreationResponse(
            StudyNote note,
            int flashcardsCreated
    ) {}

    private final StudyNoteRepository noteRepository;
    private final SubjectRepository subjectRepository;
    private final TopicRepository topicRepository;
    private final OcrClientService ocrClientService;
    private final YoutubeTranscriptService youtubeService;
    private final ContentGeneratorAi contentGeneratorAi;
    private final LearningService learningService;
    private final GamificationService gamificationService;
    private final OwnershipGuard ownershipGuard;
    private final CurrentStudentService currentStudentService;

    public NotesController(
            StudyNoteRepository noteRepository,
            SubjectRepository subjectRepository,
            TopicRepository topicRepository,
            OcrClientService ocrClientService,
            YoutubeTranscriptService youtubeService,
            ContentGeneratorAi contentGeneratorAi,
            LearningService learningService,
            GamificationService gamificationService,
            OwnershipGuard ownershipGuard,
            CurrentStudentService currentStudentService
    ) {
        this.noteRepository = noteRepository;
        this.subjectRepository = subjectRepository;
        this.topicRepository = topicRepository;
        this.ocrClientService = ocrClientService;
        this.youtubeService = youtubeService;
        this.contentGeneratorAi = contentGeneratorAi;
        this.learningService = learningService;
        this.gamificationService = gamificationService;
        this.ownershipGuard = ownershipGuard;
        this.currentStudentService = currentStudentService;
    }

    @GetMapping
    public List<StudyNote> list(@RequestParam(required = false) UUID subjectId) {
        UUID userId = currentStudentService.requireUserId();
        return subjectId != null
                ? noteRepository.findByUserIdAndSubjectIdOrderByCreatedAtDesc(userId, subjectId)
                : noteRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    @PostMapping("/handwritten-ocr")
    public NoteCreationResponse fromHandwrittenImage(
            @RequestParam UUID subjectId,
            @RequestParam(required = false) UUID topicId,
            @RequestParam("file") MultipartFile file
    ) {
        UUID userId = currentStudentService.requireUserId();
        verifyOwnedSubjectAndTopic(userId, subjectId, topicId);

        String extracted = ocrClientService.extractTextFromHandwrittenImage(file);
        String sourceLabel = file.getOriginalFilename() != null ? file.getOriginalFilename() : "Handwritten Note";
        return persistStructuredNote(userId, subjectId, topicId, "HANDWRITTEN_OCR", sourceLabel, extracted);
    }

    @PostMapping("/youtube")
    public NoteCreationResponse fromYoutube(@Valid @RequestBody YoutubeNotesRequest req) {
        UUID userId = currentStudentService.requireUserId();
        verifyOwnedSubjectAndTopic(userId, req.subjectId(), req.topicId());

        String canonicalUrl;
        String transcript;
        if (req.fallbackTranscriptText() != null && !req.fallbackTranscriptText().isBlank()) {
            String videoId = youtubeService.extractVideoId(req.videoUrl());
            canonicalUrl = "https://www.youtube.com/watch?v=" + videoId;
            transcript = req.fallbackTranscriptText().trim();
        } else {
            YoutubeTranscriptService.TranscriptResult res = youtubeService.fetchTranscript(req.videoUrl());
            canonicalUrl = res.canonicalUrl();
            transcript = res.transcriptText();
        }

        return persistStructuredNote(userId, req.subjectId(), req.topicId(), "YOUTUBE_TRANSCRIPT", canonicalUrl, transcript);
    }

    private NoteCreationResponse persistStructuredNote(
            UUID userId, UUID subjectId, UUID topicId, String sourceType, String sourceRef, String rawText
    ) {
        ContentGeneratorAi.StructuredNotesDraft draft = contentGeneratorAi.structureTranscriptOrOcr(
                userId, sourceType, sourceRef, rawText
        );

        StudyNote note = noteRepository.save(new StudyNote(
                userId, subjectId, topicId, sourceType, sourceRef,
                draft.title(), draft.summary(), draft.structuredMarkdown(), draft.aiSource()
        ));

        int createdCards = 0;
        for (ContentGeneratorAi.GeneratedFlashcard fc : draft.flashcards()) {
            learningService.createFlashcard(userId, subjectId, topicId, fc.frontText(), fc.backText(), sourceType, sourceRef);
            createdCards++;
        }

        gamificationService.recordStudyActivity(userId, 15);
        return new NoteCreationResponse(note, createdCards);
    }

    private void verifyOwnedSubjectAndTopic(UUID userId, UUID subjectId, UUID topicId) {
        Subject s = subjectRepository.findById(subjectId)
                .orElseThrow(() -> StudyBloomException.notFound("Subject not found."));
        ownershipGuard.verifyOwner(s.getUserId(), userId, "subject");
        if (topicId != null) {
            Topic t = topicRepository.findById(topicId)
                    .orElseThrow(() -> StudyBloomException.notFound("Topic not found."));
            ownershipGuard.verifyOwner(t.getUserId(), userId, "topic");
        }
    }
}
