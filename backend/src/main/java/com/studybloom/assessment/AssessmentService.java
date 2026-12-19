package com.studybloom.assessment;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studybloom.ai.ContentGeneratorAi;
import com.studybloom.common.OwnershipGuard;
import com.studybloom.common.StudyBloomException;
import com.studybloom.curriculum.Subject;
import com.studybloom.curriculum.SubjectRepository;
import com.studybloom.curriculum.Topic;
import com.studybloom.curriculum.TopicPrerequisite;
import com.studybloom.curriculum.TopicPrerequisiteRepository;
import com.studybloom.curriculum.TopicRepository;
import com.studybloom.documents.DocumentChunk;
import com.studybloom.documents.DocumentChunkRepository;
import com.studybloom.gamification.GamificationService;
import com.studybloom.mastery.MasteryService;
import com.studybloom.mastery.TopicMastery;
import com.studybloom.mastery.TopicMasteryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class AssessmentService {

    public record QuestionPublicDto(
            UUID id,
            UUID topicId,
            String type,
            int difficulty,
            String prompt,
            List<String> options
    ) {}

    public record QuizStartResponse(
            UUID attemptId,
            UUID subjectId,
            UUID topicId,
            String mode,
            int currentDifficulty,
            List<QuestionPublicDto> questions
    ) {}

    public record AnswerSubmission(UUID questionId, String selectedOption) {}

    public record QuestionOutcomeDto(
            UUID questionId,
            String prompt,
            String selectedOption,
            String correctAnswer,
            boolean correct,
            String explanation
    ) {}

    public record QuizSubmitResponse(
            UUID attemptId,
            int score,
            int total,
            int nextDifficulty,
            boolean recommendPrerequisiteReview,
            List<String> weakPrerequisiteTitles,
            double updatedMasteryScore,
            String statusBand,
            int visibilityWarnings,
            List<QuestionOutcomeDto> outcomes
    ) {}

    private final QuestionRepository questionRepository;
    private final QuizAttemptRepository attemptRepository;
    private final TopicRepository topicRepository;
    private final SubjectRepository subjectRepository;
    private final TopicPrerequisiteRepository prerequisiteRepository;
    private final TopicMasteryRepository masteryRepository;
    private final DocumentChunkRepository chunkRepository;
    private final ContentGeneratorAi contentGeneratorAi;
    private final AdaptiveDifficultyEngine adaptiveEngine;
    private final MasteryService masteryService;
    private final GamificationService gamificationService;
    private final OwnershipGuard ownershipGuard;
    private final ObjectMapper objectMapper;

    public AssessmentService(
            QuestionRepository questionRepository,
            QuizAttemptRepository attemptRepository,
            TopicRepository topicRepository,
            SubjectRepository subjectRepository,
            TopicPrerequisiteRepository prerequisiteRepository,
            TopicMasteryRepository masteryRepository,
            DocumentChunkRepository chunkRepository,
            ContentGeneratorAi contentGeneratorAi,
            AdaptiveDifficultyEngine adaptiveEngine,
            MasteryService masteryService,
            GamificationService gamificationService,
            OwnershipGuard ownershipGuard,
            ObjectMapper objectMapper
    ) {
        this.questionRepository = questionRepository;
        this.attemptRepository = attemptRepository;
        this.topicRepository = topicRepository;
        this.subjectRepository = subjectRepository;
        this.prerequisiteRepository = prerequisiteRepository;
        this.masteryRepository = masteryRepository;
        this.chunkRepository = chunkRepository;
        this.contentGeneratorAi = contentGeneratorAi;
        this.adaptiveEngine = adaptiveEngine;
        this.masteryService = masteryService;
        this.gamificationService = gamificationService;
        this.ownershipGuard = ownershipGuard;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public QuizStartResponse startTopicPractice(UUID userId, UUID topicId, int requestedDifficulty) {
        Topic topic = topicRepository.findById(topicId)
                .orElseThrow(() -> StudyBloomException.notFound("Topic not found."));
        ownershipGuard.verifyOwner(topic.getUserId(), userId, "topic");

        int difficulty = Math.max(1, Math.min(3, requestedDifficulty > 0 ? requestedDifficulty : topic.getDifficultyLevel()));
        List<Question> pool = ensureQuestionsForTopic(userId, topic, difficulty, 4);

        QuizAttempt attempt = attemptRepository.save(new QuizAttempt(
                userId, topic.getSubjectId(), topic.getId(), "ADAPTIVE_PRACTICE", pool.size(), difficulty
        ));
        return new QuizStartResponse(
                attempt.getId(), topic.getSubjectId(), topic.getId(), attempt.getMode(), difficulty,
                pool.stream().map(this::toPublic).toList()
        );
    }

    @Transactional
    public QuizStartResponse startExamSimulation(UUID userId, UUID subjectId) {
        Subject subject = subjectRepository.findById(subjectId)
                .orElseThrow(() -> StudyBloomException.notFound("Subject not found."));
        ownershipGuard.verifyOwner(subject.getUserId(), userId, "subject");

        List<Topic> topics = topicRepository.findBySubjectIdOrderByOrderIndexAsc(subjectId);
        if (topics.isEmpty()) {
            throw StudyBloomException.badRequest("NO_TOPICS", "Approve your syllabus topics before starting an exam simulation.");
        }

        List<Question> examPool = new ArrayList<>();
        for (Topic t : topics.stream().limit(5).toList()) {
            examPool.addAll(ensureQuestionsForTopic(userId, t, t.getDifficultyLevel(), 2));
        }

        QuizAttempt attempt = attemptRepository.save(new QuizAttempt(
                userId, subjectId, null, "EXAM_SIMULATION", examPool.size(), 2
        ));
        return new QuizStartResponse(
                attempt.getId(), subjectId, null, attempt.getMode(), 2,
                examPool.stream().map(this::toPublic).toList()
        );
    }

    @Transactional
    public void autosaveProgress(UUID userId, UUID attemptId, List<AnswerSubmission> answers, int visibilityWarnings) {
        QuizAttempt attempt = requireOwnedAttempt(userId, attemptId);
        if (!"IN_PROGRESS".equals(attempt.getStatus())) return;
        attempt.setVisibilityWarnings(Math.max(attempt.getVisibilityWarnings(), Math.max(0, visibilityWarnings)));
        attempt.setAnswersJson(writeJson(answers != null ? answers : List.of()));
        attemptRepository.save(attempt);
    }

    @Transactional
    public QuizSubmitResponse submitAttempt(UUID userId, UUID attemptId, List<AnswerSubmission> answers, int visibilityWarnings) {
        QuizAttempt attempt = requireOwnedAttempt(userId, attemptId);
        if (answers == null || answers.isEmpty()) {
            throw StudyBloomException.badRequest("EMPTY_SUBMISSION", "Submit at least one answer.");
        }

        attempt.setVisibilityWarnings(Math.max(attempt.getVisibilityWarnings(), Math.max(0, visibilityWarnings)));
        attempt.setAnswersJson(writeJson(answers));

        List<UUID> qIds = answers.stream().map(AnswerSubmission::questionId).toList();
        Map<UUID, Question> qById = new LinkedHashMap<>();
        for (Question q : questionRepository.findAllById(qIds)) {
            if (q.getUserId().equals(userId)) {
                qById.put(q.getId(), q);
            }
        }

        int correctCount = 0;
        boolean checkPrereqs = false;
        List<QuestionOutcomeDto> outcomes = new ArrayList<>();
        Map<UUID, int[]> topicCounts = new LinkedHashMap<>();

        for (AnswerSubmission sub : answers) {
            Question q = qById.get(sub.questionId());
            if (q == null) continue;
            boolean isCorrect = q.getCorrectAnswer().trim().equalsIgnoreCase(
                    sub.selectedOption() != null ? sub.selectedOption().trim() : ""
            );
            if (isCorrect) correctCount++;

            AdaptiveDifficultyEngine.TransitionResult tr = adaptiveEngine.recordAnswer(attempt, isCorrect);
            if (tr.checkPrerequisites()) checkPrereqs = true;
            if (attempt.getConsecutiveCorrect() >= 3) {
                gamificationService.awardBadgeIfMissing(userId, "QUIZ_STREAK");
            }

            int[] counts = topicCounts.computeIfAbsent(q.getTopicId(), k -> new int[2]);
            if (isCorrect) counts[0]++;
            counts[1]++;

            outcomes.add(new QuestionOutcomeDto(
                    q.getId(), q.getPrompt(), sub.selectedOption(), q.getCorrectAnswer(), isCorrect, q.getExplanation()
            ));
        }

        attempt.setScore(correctCount);
        attempt.setTotal(outcomes.size());
        attempt.setStatus("COMPLETED");
        attempt.setCompletedAt(Instant.now());
        attemptRepository.save(attempt);

        double lastMastery = 0.0;
        String lastBand = "RED";
        for (Map.Entry<UUID, int[]> entry : topicCounts.entrySet()) {
            Topic topic = topicRepository.findById(entry.getKey()).orElse(null);
            if (topic != null) {
                TopicMastery tm = masteryService.recordQuizOutcome(userId, topic, entry.getValue()[0], entry.getValue()[1]);
                lastMastery = tm.getMasteryScore();
                lastBand = tm.getStatusBand();
            }
        }

        List<String> weakPrereqs = new ArrayList<>();
        if (checkPrereqs && attempt.getTopicId() != null) {
            for (TopicPrerequisite tp : prerequisiteRepository.findByTopicId(attempt.getTopicId())) {
                TopicMastery pm = masteryRepository.findByUserIdAndTopicId(userId, tp.getPrerequisiteTopicId()).orElse(null);
                double pScore = pm != null ? pm.getMasteryScore() : 0.0;
                if (pScore < 60.0) {
                    topicRepository.findById(tp.getPrerequisiteTopicId())
                            .ifPresent(pt -> weakPrereqs.add(pt.getTitle()));
                }
            }
        }

        gamificationService.recordStudyActivity(userId, 10 + correctCount * 5);

        return new QuizSubmitResponse(
                attempt.getId(),
                correctCount,
                outcomes.size(),
                attempt.getCurrentDifficulty(),
                checkPrereqs || !weakPrereqs.isEmpty(),
                weakPrereqs,
                lastMastery,
                lastBand,
                attempt.getVisibilityWarnings(),
                outcomes
        );
    }

    @Transactional(readOnly = true)
    public List<QuizAttempt> history(UUID userId) {
        return attemptRepository.findByUserIdOrderByStartedAtDesc(userId);
    }

    @Transactional(readOnly = true)
    public List<QuestionPublicDto> listQuestionsForTopic(UUID userId, UUID topicId) {
        Topic topic = topicRepository.findById(topicId)
                .orElseThrow(() -> StudyBloomException.notFound("Topic not found."));
        ownershipGuard.verifyOwner(topic.getUserId(), userId, "topic");
        return questionRepository.findByUserIdAndTopicIdOrderByCreatedAtAsc(userId, topicId).stream()
                .map(this::toPublic)
                .toList();
    }

    private List<Question> ensureQuestionsForTopic(UUID userId, Topic topic, int difficulty, int needed) {
        List<Question> existing = questionRepository.findByUserIdAndTopicIdAndDifficulty(userId, topic.getId(), difficulty);
        if (existing.size() >= needed) {
            return existing.subList(0, needed);
        }

        String context = chunkRepository.findByUserIdAndSubjectId(userId, topic.getSubjectId()).stream()
                .limit(2)
                .map(DocumentChunk::getChunkText)
                .reduce("", (a, b) -> a + "\n" + b);

        List<ContentGeneratorAi.GeneratedQuestion> generated = contentGeneratorAi.generateQuestions(
                userId, topic.getTitle(), difficulty, context
        );
        List<Question> saved = new ArrayList<>(existing);
        for (ContentGeneratorAi.GeneratedQuestion gq : generated) {
            saved.add(questionRepository.save(new Question(
                    userId, topic.getSubjectId(), topic.getId(),
                    gq.type(), gq.difficulty(), gq.prompt(),
                    writeJson(gq.options()), gq.correctAnswer(), gq.explanation(), "AI"
            )));
            if (saved.size() >= needed) break;
        }
        return saved;
    }

    private QuizAttempt requireOwnedAttempt(UUID userId, UUID attemptId) {
        QuizAttempt attempt = attemptRepository.findById(attemptId)
                .orElseThrow(() -> StudyBloomException.notFound("Quiz attempt not found."));
        ownershipGuard.verifyOwner(attempt.getUserId(), userId, "quiz attempt");
        return attempt;
    }

    private QuestionPublicDto toPublic(Question q) {
        return new QuestionPublicDto(q.getId(), q.getTopicId(), q.getType(), q.getDifficulty(), q.getPrompt(), readOptions(q.getOptionsJson()));
    }

    private String writeJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            return "[]";
        }
    }

    private List<String> readOptions(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }
}
