package com.studybloom.learning;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studybloom.ai.ContentGeneratorAi;
import com.studybloom.ai.TutorAi;
import com.studybloom.common.OwnershipGuard;
import com.studybloom.common.StudyBloomException;
import com.studybloom.curriculum.Subject;
import com.studybloom.curriculum.SubjectRepository;
import com.studybloom.curriculum.Syllabus;
import com.studybloom.curriculum.SyllabusRepository;
import com.studybloom.curriculum.Topic;
import com.studybloom.curriculum.TopicPrerequisite;
import com.studybloom.curriculum.TopicPrerequisiteRepository;
import com.studybloom.curriculum.TopicRepository;
import com.studybloom.documents.DocumentChunk;
import com.studybloom.documents.DocumentChunkRepository;
import com.studybloom.documents.UploadedDocument;
import com.studybloom.documents.UploadedDocumentRepository;
import com.studybloom.gamification.GamificationService;
import com.studybloom.mastery.MasteryService;
import com.studybloom.mastery.TopicMastery;
import com.studybloom.mastery.TopicMasteryRepository;
import com.studybloom.tutor.RagRetrievalService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class LearningService {

    public record TopicRefDto(UUID id, String title) {}

    public record LessonResponseDto(
            UUID topicId,
            UUID subjectId,
            String subjectName,
            String topicTitle,
            String unitName,
            int estimatedMinutes,
            String learningObjectives,
            String conceptExplanation,
            List<String> steps,
            List<String> examples,
            String mermaidSyntax,
            List<String> resources,
            String personalNotes,
            String aiSource,
            boolean completed,
            double masteryScore,
            String statusBand,
            List<TopicRefDto> prerequisites,
            List<TopicRefDto> relatedTopics
    ) {}

    public record FlashcardDto(
            UUID id,
            UUID subjectId,
            UUID topicId,
            String topicTitle,
            String frontText,
            String backText,
            String sourceType,
            String sourceLabel,
            int difficulty,
            int repetition,
            int intervalDays,
            double easeFactor,
            Instant nextReviewAt,
            String lastRating,
            Instant reviewedAt
    ) {
        public FlashcardDto(
                UUID id,
                UUID subjectId,
                UUID topicId,
                String topicTitle,
                String frontText,
                String backText,
                String sourceType,
                String sourceLabel,
                int difficulty,
                int repetition,
                int intervalDays,
                double easeFactor,
                Instant nextReviewAt,
                String lastRating
        ) {
            this(id, subjectId, topicId, topicTitle, frontText, backText, sourceType, sourceLabel,
                    difficulty, repetition, intervalDays, easeFactor, nextReviewAt, lastRating, null);
        }
    }

    public record FlashcardStatusDto(
            UUID subjectId,
            String subjectName,
            String state,
            UUID draftSyllabusId,
            String draftAiSource,
            int approvedTopicCount,
            int uncoveredTopicCount,
            int totalCardCount,
            int dueCardCount,
            int reviewedCardCount,
            int uploadedDocumentCount,
            int notesDocumentCount,
            boolean aiConfigured,
            Instant nextUpcomingReviewAt
    ) {}

    public record FlashcardGenerationResponse(
            List<FlashcardDto> created,
            int topicsProcessed,
            int uncoveredTopicsRemaining,
            int skippedExistingTopics,
            String aiSource,
            String warningMessage
    ) {}

    public record BatchGenerationResult(int topicsProcessed, int lessonsGenerated, int flashcardsCreated) {}

    private final TopicRepository topicRepository;
    private final SubjectRepository subjectRepository;
    private final SyllabusRepository syllabusRepository;
    private final UploadedDocumentRepository documentRepository;
    private final TopicPrerequisiteRepository prerequisiteRepository;
    private final TopicLessonRepository lessonRepository;
    private final DocumentChunkRepository chunkRepository;
    private final RagRetrievalService retrievalService;
    private final FlashcardRepository flashcardRepository;
    private final FlashcardReviewRepository reviewRepository;
    private final TopicMasteryRepository masteryRepository;
    private final ContentGeneratorAi contentGeneratorAi;
    private final MasteryService masteryService;
    private final GamificationService gamificationService;
    private final Sm2Scheduler sm2Scheduler;
    private final OwnershipGuard ownershipGuard;
    private final ObjectMapper objectMapper;

    public LearningService(
            TopicRepository topicRepository,
            SubjectRepository subjectRepository,
            SyllabusRepository syllabusRepository,
            UploadedDocumentRepository documentRepository,
            TopicPrerequisiteRepository prerequisiteRepository,
            TopicLessonRepository lessonRepository,
            DocumentChunkRepository chunkRepository,
            RagRetrievalService retrievalService,
            FlashcardRepository flashcardRepository,
            FlashcardReviewRepository reviewRepository,
            TopicMasteryRepository masteryRepository,
            ContentGeneratorAi contentGeneratorAi,
            MasteryService masteryService,
            GamificationService gamificationService,
            Sm2Scheduler sm2Scheduler,
            OwnershipGuard ownershipGuard,
            ObjectMapper objectMapper
    ) {
        this.topicRepository = topicRepository;
        this.subjectRepository = subjectRepository;
        this.syllabusRepository = syllabusRepository;
        this.documentRepository = documentRepository;
        this.prerequisiteRepository = prerequisiteRepository;
        this.lessonRepository = lessonRepository;
        this.chunkRepository = chunkRepository;
        this.retrievalService = retrievalService;
        this.flashcardRepository = flashcardRepository;
        this.reviewRepository = reviewRepository;
        this.masteryRepository = masteryRepository;
        this.contentGeneratorAi = contentGeneratorAi;
        this.masteryService = masteryService;
        this.gamificationService = gamificationService;
        this.sm2Scheduler = sm2Scheduler;
        this.ownershipGuard = ownershipGuard;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public LessonResponseDto getOrGenerateLesson(UUID userId, UUID topicId, boolean forceRegenerate) {
        Topic topic = requireOwnedTopic(userId, topicId);
        Subject subject = subjectRepository.findById(topic.getSubjectId())
                .orElseThrow(() -> StudyBloomException.notFound("Subject not found."));

        TopicLesson lesson = lessonRepository.findByTopicId(topicId).orElse(null);
        if (lesson == null || forceRegenerate) {
            String context = collectTopicContext(userId, topic);
            ContentGeneratorAi.LessonDraft draft = contentGeneratorAi.generateLesson(
                    userId, subject.getName(), topic.getTitle(), topic.getLearningObjectives(), context
            );
            if (lesson == null) {
                lesson = new TopicLesson(
                        topic.getId(),
                        userId,
                        topic.getSubjectId(),
                        draft.conceptExplanation(),
                        writeJson(draft.steps()),
                        writeJson(draft.examples()),
                        draft.mermaidSyntax(),
                        writeJson(draft.resources()),
                        draft.aiSource()
                );
            } else {
                lesson.setConceptExplanation(draft.conceptExplanation());
                lesson.setStepsJson(writeJson(draft.steps()));
                lesson.setExamplesJson(writeJson(draft.examples()));
                lesson.setMermaidSyntax(draft.mermaidSyntax());
                lesson.setResourcesJson(writeJson(draft.resources()));
                lesson.setAiSource(draft.aiSource());
            }
            lesson = lessonRepository.save(lesson);
        }

        return buildLessonResponse(userId, subject, topic, lesson);
    }

    @Transactional
    public BatchGenerationResult generateMaterialsForSubject(UUID userId, UUID subjectId) {
        Subject subject = subjectRepository.findById(subjectId)
                .orElseThrow(() -> StudyBloomException.notFound("Subject not found."));
        ownershipGuard.verifyOwner(subject.getUserId(), userId, "subject");

        List<Topic> topics = topicRepository.findBySubjectIdOrderByOrderIndexAsc(subjectId);
        if (topics.isEmpty()) {
            throw StudyBloomException.badRequest("NO_TOPICS", "Approve your syllabus topics first before generating study materials.");
        }

        int processed = 0;
        int lessonsCreated = 0;
        int cardsCreated = 0;
        // Generate up to 6 topics per batch request to respect latency & AI rate limits
        for (Topic topic : topics.stream().limit(6).toList()) {
            processed++;
            if (lessonRepository.findByTopicId(topic.getId()).isEmpty()) {
                getOrGenerateLesson(userId, topic.getId(), false);
                lessonsCreated++;
            }
            cardsCreated += generateFlashcardsForTopic(userId, topic.getId()).size();
        }
        return new BatchGenerationResult(processed, lessonsCreated, cardsCreated);
    }

    @Transactional
    public LessonResponseDto updateNotes(UUID userId, UUID topicId, String notes) {
        Topic topic = requireOwnedTopic(userId, topicId);
        Subject subject = subjectRepository.findById(topic.getSubjectId()).orElseThrow();
        TopicLesson lesson = lessonRepository.findByTopicId(topicId)
                .orElseGet(() -> lessonRepository.save(new TopicLesson(
                        topic.getId(), userId, topic.getSubjectId(),
                        topic.getDescription() != null ? topic.getDescription() : topic.getTitle(),
                        "[]", "[]", null, "[]", "MANUAL"
                )));
        lesson.setPersonalNotes(notes);
        lessonRepository.save(lesson);
        return buildLessonResponse(userId, subject, topic, lesson);
    }

    @Transactional
    public LessonResponseDto markCompleted(UUID userId, UUID topicId) {
        Topic topic = requireOwnedTopic(userId, topicId);
        Subject subject = subjectRepository.findById(topic.getSubjectId()).orElseThrow();
        TopicLesson lesson = lessonRepository.findByTopicId(topicId)
                .orElseGet(() -> lessonRepository.save(new TopicLesson(
                        topic.getId(), userId, topic.getSubjectId(),
                        topic.getDescription() != null ? topic.getDescription() : topic.getTitle(),
                        "[]", "[]", null, "[]", "MANUAL"
                )));
        if (!lesson.isCompleted()) {
            lesson.setCompleted(true);
            lessonRepository.save(lesson);
            masteryService.recordLessonCompletion(userId, topic);
            gamificationService.recordStudyActivity(userId, 15);
            gamificationService.awardBadgeIfMissing(userId, "FIRST_LESSON");
        }
        return buildLessonResponse(userId, subject, topic, lesson);
    }

    @Transactional
    public FlashcardDto createFlashcard(UUID userId, UUID subjectId, UUID topicId, String front, String back,
                                        String sourceType, String sourceLabel) {
        return createFlashcard(userId, subjectId, topicId, front, back, sourceType, sourceLabel, 2);
    }

    @Transactional
    public FlashcardDto createFlashcard(UUID userId, UUID subjectId, UUID topicId, String front, String back,
                                        String sourceType, String sourceLabel, int difficulty) {
        Subject subject = subjectRepository.findById(subjectId)
                .orElseThrow(() -> StudyBloomException.notFound("Subject not found."));
        ownershipGuard.verifyOwner(subject.getUserId(), userId, "subject");
        Topic topic = null;
        if (topicId != null) {
            topic = requireOwnedTopic(userId, topicId);
            if (!topic.getSubjectId().equals(subjectId)) {
                throw StudyBloomException.badRequest("TOPIC_SUBJECT_MISMATCH",
                        "Selected topic belongs to a different subject.");
            }
        }
        Flashcard card = flashcardRepository.save(
                new Flashcard(userId, subjectId, topicId, front, back, sourceType, sourceLabel, difficulty)
        );
        FlashcardReview review = reviewRepository.save(new FlashcardReview(card.getId(), userId));
        return toFlashcardDto(card, review, topic != null ? topic.getTitle() : null);
    }

    @Transactional
    public List<FlashcardDto> generateFlashcardsForTopic(UUID userId, UUID topicId) {
        return generateFlashcardsForTopicWithMeta(userId, topicId).created();
    }

    @Transactional
    public FlashcardGenerationResponse generateFlashcardsForTopicWithMeta(UUID userId, UUID topicId) {
        Topic topic = requireOwnedTopic(userId, topicId);
        Subject subject = subjectRepository.findById(topic.getSubjectId())
                .orElseThrow(() -> StudyBloomException.notFound("Subject not found."));

        StringBuilder richRef = new StringBuilder();
        if (topic.getLearningObjectives() != null && !topic.getLearningObjectives().isBlank()) {
            richRef.append("Learning objectives: ").append(topic.getLearningObjectives()).append("\n");
        }
        if (topic.getDescription() != null && !topic.getDescription().isBlank()) {
            richRef.append("Description: ").append(topic.getDescription()).append("\n");
        }
        lessonRepository.findByTopicId(topicId).ifPresent(lesson -> {
            if (!"UNCONFIGURED".equals(lesson.getAiSource()) && !"FALLBACK".equals(lesson.getAiSource())) {
                richRef.append("Lesson explanation: ").append(lesson.getConceptExplanation()).append("\n");
            }
            if (lesson.getPersonalNotes() != null && !lesson.getPersonalNotes().isBlank()) {
                richRef.append("Student personal notes: ").append(lesson.getPersonalNotes()).append("\n");
            }
        });
        TopicContext ctx = collectTopicContextWithSource(userId, topic);
        if (!ctx.text().isBlank()) {
            richRef.append("Uploaded study material:\n").append(ctx.text());
        }

        ContentGeneratorAi.FlashcardGenerationResult result = contentGeneratorAi.generateFlashcardsWithMeta(
                userId,
                subject.getName(),
                topic.getTitle(),
                richRef.length() > 0 ? richRef.toString() : topic.getTitle()
        );

        if (result.isHardFailure()) {
            throw StudyBloomException.badRequest(
                    result.errorCode() != null ? result.errorCode() : "FLASHCARD_AI_ERROR",
                    result.message() != null ? result.message() : "Failed to generate flashcards from AI model."
            );
        }

        String storedSourceType = result.isTemplateFallback() ? "TEMPLATE" : "AI";
        String storedSourceLabel;
        if (result.isTemplateFallback()) {
            storedSourceLabel = "Starter Template · " + topic.getTitle();
        } else if (!ctx.citationSummary().isBlank()) {
            storedSourceLabel = ctx.citationSummary().length() > 250
                    ? ctx.citationSummary().substring(0, 250)
                    : ctx.citationSummary();
        } else {
            storedSourceLabel = topic.getTitle();
        }

        // Deduplicate against existing cards for this user & subject
        Set<String> existingFronts = flashcardRepository.findByUserIdAndSubjectIdOrderByCreatedAtDesc(userId, topic.getSubjectId())
                .stream()
                .map(c -> normalizeCardKey(c.getFrontText()))
                .collect(Collectors.toCollection(HashSet::new));

        List<FlashcardDto> created = new ArrayList<>();
        for (ContentGeneratorAi.GeneratedFlashcard c : result.cards()) {
            String key = normalizeCardKey(c.frontText());
            if (existingFronts.contains(key)) {
                continue;
            }
            existingFronts.add(key);
            created.add(createFlashcard(
                    userId,
                    topic.getSubjectId(),
                    topic.getId(),
                    c.frontText(),
                    c.backText(),
                    storedSourceType,
                    storedSourceLabel,
                    c.difficulty()
            ));
        }
        return new FlashcardGenerationResponse(
                created,
                1,
                0,
                0,
                result.aiSource(),
                result.message()
        );
    }

    @Transactional
    public List<FlashcardDto> generateFlashcardsForSubject(UUID userId, UUID subjectId) {
        return generateFlashcardsForSubjectBatch(userId, subjectId).created();
    }

    @Transactional
    public FlashcardGenerationResponse generateFlashcardsForSubjectBatch(UUID userId, UUID subjectId) {
        Subject subject = subjectRepository.findById(subjectId)
                .orElseThrow(() -> StudyBloomException.notFound("Subject not found."));
        ownershipGuard.verifyOwner(subject.getUserId(), userId, "subject");

        List<Topic> topics = topicRepository.findBySubjectIdOrderByOrderIndexAsc(subjectId);
        if (topics.isEmpty()) {
            boolean hasDraft = syllabusRepository.findBySubjectIdOrderByCreatedAtDesc(subjectId).stream()
                    .anyMatch(s -> "DRAFT".equalsIgnoreCase(s.getStatus()));
            String msg = hasDraft
                    ? "Your syllabus draft is saved but not approved yet. Approve it to unlock flashcard generation for each topic."
                    : "Upload and approve a syllabus for " + subject.getName() + " first so flashcards can be generated for each topic.";
            throw StudyBloomException.badRequest("NO_TOPICS", msg);
        }

        Set<UUID> coveredTopicIds = flashcardRepository.findByUserIdAndSubjectIdOrderByCreatedAtDesc(userId, subjectId)
                .stream()
                .map(Flashcard::getTopicId)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet());

        List<Topic> uncovered = topics.stream()
                .filter(t -> !coveredTopicIds.contains(t.getId()))
                .toList();

        // Prioritize uncovered approved topics so repeated runs cleanly cover every topic in the subject
        List<Topic> targets = uncovered.isEmpty()
                ? topics.stream().limit(4).toList()
                : uncovered.stream().limit(6).toList();
        int skippedExisting = uncovered.isEmpty() ? 0 : coveredTopicIds.size();

        List<FlashcardDto> created = new ArrayList<>();
        String lastSource = "AI";
        String warning = null;
        for (Topic t : targets) {
            FlashcardGenerationResponse res = generateFlashcardsForTopicWithMeta(userId, t.getId());
            created.addAll(res.created());
            lastSource = res.aiSource();
            if (res.warningMessage() != null && warning == null) {
                warning = res.warningMessage();
            }
        }
        int remainingUncovered = Math.max(0, uncovered.size() - targets.size());
        return new FlashcardGenerationResponse(
                created,
                targets.size(),
                remainingUncovered,
                skippedExisting,
                lastSource,
                warning
        );
    }

    @Transactional(readOnly = true)
    public FlashcardStatusDto getSubjectFlashcardStatus(UUID userId, UUID subjectId) {
        Subject subject = subjectRepository.findById(subjectId)
                .orElseThrow(() -> StudyBloomException.notFound("Subject not found."));
        ownershipGuard.verifyOwner(subject.getUserId(), userId, "subject");

        List<Topic> topics = topicRepository.findBySubjectIdOrderByOrderIndexAsc(subjectId);
        List<Syllabus> syllabi = syllabusRepository.findBySubjectIdOrderByCreatedAtDesc(subjectId);
        Syllabus pendingDraft = syllabi.stream()
                .filter(s -> "DRAFT".equalsIgnoreCase(s.getStatus()))
                .findFirst()
                .orElse(null);

        List<UploadedDocument> docs = documentRepository.findByUserIdAndSubjectIdOrderByCreatedAtDesc(userId, subjectId);
        int notesCount = (int) docs.stream().filter(d -> "NOTES".equalsIgnoreCase(d.getDocType())).count();

        List<Flashcard> subjectCards = flashcardRepository.findByUserIdAndSubjectIdOrderByCreatedAtDesc(userId, subjectId);
        Set<UUID> cardIds = subjectCards.stream().map(Flashcard::getId).collect(Collectors.toSet());
        Instant now = Instant.now();

        List<FlashcardReview> subjectReviews = reviewRepository.findByUserId(userId).stream()
                .filter(r -> cardIds.contains(r.getFlashcardId()))
                .toList();
        int dueCount = (int) subjectReviews.stream()
                .filter(r -> r.getNextReviewAt() != null && !r.getNextReviewAt().isAfter(now))
                .count();
        int reviewedCount = (int) subjectReviews.stream()
                .filter(r -> r.getRepetition() > 0 || r.getReviewedAt() != null)
                .count();
        Instant nextUpcoming = subjectReviews.stream()
                .map(FlashcardReview::getNextReviewAt)
                .filter(t -> t != null && t.isAfter(now))
                .min(Instant::compareTo)
                .orElse(null);

        Set<UUID> coveredTopicIds = subjectCards.stream()
                .map(Flashcard::getTopicId)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet());
        int uncoveredTopics = (int) topics.stream().filter(t -> !coveredTopicIds.contains(t.getId())).count();

        String state;
        if (topics.isEmpty()) {
            state = pendingDraft != null ? "DRAFT_PENDING_APPROVAL" : "NO_SYLLABUS";
        } else if (subjectCards.isEmpty()) {
            state = "APPROVED_NO_CARDS";
        } else if (dueCount > 0) {
            state = "CARDS_DUE";
        } else {
            state = "CARDS_UP_TO_DATE";
        }

        return new FlashcardStatusDto(
                subject.getId(),
                subject.getName(),
                state,
                pendingDraft != null ? pendingDraft.getId() : null,
                pendingDraft != null ? pendingDraft.getAiSource() : null,
                topics.size(),
                uncoveredTopics,
                subjectCards.size(),
                dueCount,
                reviewedCount,
                docs.size(),
                notesCount,
                contentGeneratorAi.isAnyModelConfigured(),
                nextUpcoming
        );
    }

    @Transactional(readOnly = true)
    public List<FlashcardDto> listFlashcards(UUID userId, UUID subjectId, UUID topicId) {
        List<Flashcard> cards;
        if (topicId != null) {
            cards = flashcardRepository.findByUserIdAndTopicIdOrderByCreatedAtDesc(userId, topicId);
        } else if (subjectId != null) {
            cards = flashcardRepository.findByUserIdAndSubjectIdOrderByCreatedAtDesc(userId, subjectId);
        } else {
            cards = flashcardRepository.findByUserIdOrderByCreatedAtDesc(userId);
        }
        Map<UUID, FlashcardReview> reviewByCard = reviewRepository.findByUserId(userId).stream()
                .collect(Collectors.toMap(FlashcardReview::getFlashcardId, Function.identity(), (a, b) -> a));
        Map<UUID, String> topicTitles = topicRepository.findAllById(
                cards.stream().map(Flashcard::getTopicId).filter(java.util.Objects::nonNull).collect(Collectors.toSet())
        ).stream().collect(Collectors.toMap(Topic::getId, Topic::getTitle));

        return cards.stream()
                .map(c -> toFlashcardDto(c, reviewByCard.get(c.getId()),
                        c.getTopicId() != null ? topicTitles.getOrDefault(c.getTopicId(), c.getSourceLabel()) : c.getSourceLabel()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<FlashcardDto> listDueFlashcards(UUID userId) {
        return listDueFlashcards(userId, null);
    }

    @Transactional(readOnly = true)
    public List<FlashcardDto> listDueFlashcards(UUID userId, UUID subjectId) {
        Instant now = Instant.now();
        List<FlashcardReview> due = reviewRepository.findByUserIdAndNextReviewAtLessThanEqualOrderByNextReviewAtAsc(userId, now);
        List<Flashcard> scopedCards = subjectId != null
                ? flashcardRepository.findByUserIdAndSubjectIdOrderByCreatedAtDesc(userId, subjectId)
                : flashcardRepository.findByUserIdOrderByCreatedAtDesc(userId);
        Map<UUID, Flashcard> cardById = scopedCards.stream()
                .collect(Collectors.toMap(Flashcard::getId, Function.identity()));
        Map<UUID, String> topicTitles = topicRepository.findAllById(
                cardById.values().stream().map(Flashcard::getTopicId).filter(java.util.Objects::nonNull).collect(Collectors.toSet())
        ).stream().collect(Collectors.toMap(Topic::getId, Topic::getTitle));

        return due.stream()
                .map(r -> {
                    Flashcard c = cardById.get(r.getFlashcardId());
                    return c == null ? null : toFlashcardDto(c, r,
                            c.getTopicId() != null ? topicTitles.getOrDefault(c.getTopicId(), c.getSourceLabel()) : c.getSourceLabel());
                })
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    @Transactional
    public FlashcardDto reviewFlashcard(UUID userId, UUID flashcardId, String rating) {
        Flashcard card = flashcardRepository.findById(flashcardId)
                .orElseThrow(() -> StudyBloomException.notFound("Flashcard not found."));
        ownershipGuard.verifyOwner(card.getUserId(), userId, "flashcard");

        FlashcardReview review = reviewRepository.findByFlashcardId(flashcardId)
                .orElseGet(() -> new FlashcardReview(flashcardId, userId));
        sm2Scheduler.applyReview(review, rating, Instant.now());
        reviewRepository.save(review);

        String topicTitle = card.getSourceLabel();
        if (card.getTopicId() != null) {
            Topic t = topicRepository.findById(card.getTopicId()).orElse(null);
            if (t != null) {
                topicTitle = t.getTitle();
                masteryService.recordFlashcardReview(userId, t, rating);
            }
        }
        gamificationService.recordStudyActivity(userId, 5);
        return toFlashcardDto(card, review, topicTitle);
    }

    @Transactional
    public FlashcardDto updateFlashcard(UUID userId, UUID flashcardId, String frontText, String backText, Integer difficulty) {
        Flashcard card = flashcardRepository.findById(flashcardId)
                .orElseThrow(() -> StudyBloomException.notFound("Flashcard not found."));
        ownershipGuard.verifyOwner(card.getUserId(), userId, "flashcard");
        if (frontText != null && !frontText.isBlank()) {
            card.setFrontText(frontText);
        }
        if (backText != null && !backText.isBlank()) {
            card.setBackText(backText);
        }
        if (difficulty != null) {
            card.setDifficulty(difficulty);
        }
        flashcardRepository.save(card);
        FlashcardReview review = reviewRepository.findByFlashcardId(flashcardId).orElse(null);
        String topicTitle = card.getTopicId() != null
                ? topicRepository.findById(card.getTopicId()).map(Topic::getTitle).orElse(card.getSourceLabel())
                : card.getSourceLabel();
        return toFlashcardDto(card, review, topicTitle);
    }

    @Transactional
    public void deleteFlashcard(UUID userId, UUID flashcardId) {
        Flashcard card = flashcardRepository.findById(flashcardId)
                .orElseThrow(() -> StudyBloomException.notFound("Flashcard not found."));
        ownershipGuard.verifyOwner(card.getUserId(), userId, "flashcard");
        flashcardRepository.delete(card);
    }

    private LessonResponseDto buildLessonResponse(UUID userId, Subject subject, Topic topic, TopicLesson lesson) {
        List<Topic> subjectTopics = topicRepository.findBySubjectIdOrderByOrderIndexAsc(subject.getId());
        Map<UUID, Topic> byId = subjectTopics.stream().collect(Collectors.toMap(Topic::getId, Function.identity()));

        List<TopicRefDto> prereqs = prerequisiteRepository.findByTopicId(topic.getId()).stream()
                .map(TopicPrerequisite::getPrerequisiteTopicId)
                .map(byId::get)
                .filter(java.util.Objects::nonNull)
                .map(t -> new TopicRefDto(t.getId(), t.getTitle()))
                .toList();

        List<TopicRefDto> related = subjectTopics.stream()
                .filter(t -> !t.getId().equals(topic.getId()) && t.getUnitId().equals(topic.getUnitId()))
                .limit(4)
                .map(t -> new TopicRefDto(t.getId(), t.getTitle()))
                .toList();

        TopicMastery tm = masteryRepository.findByUserIdAndTopicId(userId, topic.getId()).orElse(null);
        double score = tm != null ? tm.getMasteryScore() : 0.0;

        return new LessonResponseDto(
                topic.getId(),
                subject.getId(),
                subject.getName(),
                topic.getTitle(),
                topic.getModuleName() != null ? topic.getModuleName() : "Unit",
                topic.getEstimatedMinutes(),
                topic.getLearningObjectives() != null ? topic.getLearningObjectives() : "",
                lesson.getConceptExplanation(),
                readStringList(lesson.getStepsJson()),
                readStringList(lesson.getExamplesJson()),
                lesson.getMermaidSyntax(),
                readStringList(lesson.getResourcesJson()),
                lesson.getPersonalNotes(),
                lesson.getAiSource(),
                lesson.isCompleted(),
                score,
                MasteryService.bandFor(score),
                prereqs,
                related
        );
    }

    private record TopicContext(String text, String citationSummary) {}

    private String collectTopicContext(UUID userId, Topic topic) {
        return collectTopicContextWithSource(userId, topic).text();
    }

    private TopicContext collectTopicContextWithSource(UUID userId, Topic topic) {
        List<TutorAi.Citation> retrieved = retrievalService.retrieveRichContext(userId, topic.getSubjectId(), topic.getTitle());
        if (!retrieved.isEmpty()) {
            String text = retrieved.stream()
                    .map(c -> "[" + c.filename() + ", p." + c.pageNumber() + "] " + c.excerpt())
                    .collect(Collectors.joining("\n\n"));
            Set<String> refs = new LinkedHashSet<>();
            for (TutorAi.Citation c : retrieved) {
                refs.add(c.filename() + " p." + c.pageNumber());
                if (refs.size() >= 3) break;
            }
            return new TopicContext(text, String.join(", ", refs));
        }
        List<DocumentChunk> chunks = chunkRepository.findByUserIdAndSubjectId(userId, topic.getSubjectId());
        if (chunks.isEmpty()) {
            return new TopicContext("", "");
        }
        List<DocumentChunk> top = chunks.stream().limit(3).toList();
        String text = top.stream()
                .map(c -> "[" + c.getFilename() + ", p." + c.getPageNumber() + "] " + c.getChunkText())
                .collect(Collectors.joining("\n\n"));
        Set<String> refs = new LinkedHashSet<>();
        for (DocumentChunk c : top) {
            refs.add(c.getFilename() + " p." + c.getPageNumber());
        }
        return new TopicContext(text, String.join(", ", refs));
    }

    private Topic requireOwnedTopic(UUID userId, UUID topicId) {
        Topic topic = topicRepository.findById(topicId)
                .orElseThrow(() -> StudyBloomException.notFound("Topic not found."));
        ownershipGuard.verifyOwner(topic.getUserId(), userId, "topic");
        return topic;
    }

    private FlashcardDto toFlashcardDto(Flashcard c, FlashcardReview r, String topicTitle) {
        return new FlashcardDto(
                c.getId(),
                c.getSubjectId(),
                c.getTopicId(),
                topicTitle,
                c.getFrontText(),
                c.getBackText(),
                c.getSourceType(),
                c.getSourceLabel(),
                c.getDifficulty(),
                r != null ? r.getRepetition() : 0,
                r != null ? r.getIntervalDays() : 0,
                r != null ? r.getEaseFactor() : 2.5,
                r != null ? r.getNextReviewAt() : c.getCreatedAt(),
                r != null ? r.getLastRating() : null,
                r != null ? r.getReviewedAt() : null
        );
    }

    private static String normalizeCardKey(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private String writeJson(List<String> values) {
        try {
            return objectMapper.writeValueAsString(values != null ? values : List.of());
        } catch (Exception ex) {
            return "[]";
        }
    }

    private List<String> readStringList(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }
}
