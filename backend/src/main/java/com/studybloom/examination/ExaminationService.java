package com.studybloom.examination;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.studybloom.ai.DescriptiveEvaluatorAi;
import com.studybloom.ai.PyqAnalyzerAi;
import com.studybloom.common.AuditService;
import com.studybloom.common.OwnershipGuard;
import com.studybloom.common.StudyBloomException;
import com.studybloom.curriculum.Subject;
import com.studybloom.curriculum.SubjectRepository;
import com.studybloom.curriculum.Topic;
import com.studybloom.curriculum.TopicRepository;
import com.studybloom.documents.DocumentChunk;
import com.studybloom.documents.DocumentChunkRepository;
import com.studybloom.documents.DocumentPage;
import com.studybloom.documents.DocumentPageRepository;
import com.studybloom.documents.UploadedDocument;
import com.studybloom.documents.UploadedDocumentRepository;
import com.studybloom.gamification.GamificationService;
import com.studybloom.identity.TokenHashUtil;
import com.studybloom.mastery.MasteryService;
import com.studybloom.mastery.TopicMastery;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ExaminationService {

    public record PyqAnalyzeRequest(UUID subjectId, UUID documentId, Integer examYear, String title) {}

    public record UpdatePyqQuestionRequest(
            String questionNumber,
            String sectionLabel,
            String questionText,
            UUID topicId,
            Integer marks,
            Boolean approved
    ) {}

    public record TopicFrequencyDto(
            UUID topicId,
            String topicTitle,
            long questionCount,
            int totalMarks,
            List<String> sourceDocuments
    ) {}

    public record PyqQuestionDto(
            UUID id,
            UUID topicId,
            String topicTitle,
            String questionNumber,
            String sectionLabel,
            String questionText,
            int pageNumber,
            int marks,
            int difficulty,
            String confidence,
            boolean approved,
            boolean repeatedAcrossPapers,
            String sourcePaperTitle
    ) {}

    public record PyqTrendsResponse(
            UUID subjectId,
            String disclaimer,
            int totalPapers,
            int totalQuestions,
            List<TopicFrequencyDto> topicFrequencies,
            List<PyqQuestionDto> questions
    ) {}

    public record EvaluateAnswerRequest(
            UUID subjectId,
            UUID topicId,
            String questionText,
            String studentAnswer,
            String rubricText
    ) {}

    public record EvaluateAnswerResponse(
            UUID evaluationId,
            int scoreOutOf10,
            List<String> pointsCovered,
            List<String> missingPoints,
            List<String> incorrectConcepts,
            String suggestedImprovement,
            String modelAnswer,
            String aiSource,
            double updatedMasteryScore,
            String statusBand,
            Instant createdAt
    ) {}

    private final PyqPaperRepository paperRepository;
    private final PyqQuestionRepository pyqQuestionRepository;
    private final AnswerEvaluationRepository evaluationRepository;
    private final SubjectRepository subjectRepository;
    private final TopicRepository topicRepository;
    private final UploadedDocumentRepository documentRepository;
    private final DocumentPageRepository pageRepository;
    private final DocumentChunkRepository chunkRepository;
    private final PyqAnalyzerAi pyqAnalyzerAi;
    private final DescriptiveEvaluatorAi descriptiveEvaluatorAi;
    private final MasteryService masteryService;
    private final GamificationService gamificationService;
    private final OwnershipGuard ownershipGuard;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public ExaminationService(
            PyqPaperRepository paperRepository,
            PyqQuestionRepository pyqQuestionRepository,
            AnswerEvaluationRepository evaluationRepository,
            SubjectRepository subjectRepository,
            TopicRepository topicRepository,
            UploadedDocumentRepository documentRepository,
            DocumentPageRepository pageRepository,
            DocumentChunkRepository chunkRepository,
            PyqAnalyzerAi pyqAnalyzerAi,
            DescriptiveEvaluatorAi descriptiveEvaluatorAi,
            MasteryService masteryService,
            GamificationService gamificationService,
            OwnershipGuard ownershipGuard,
            AuditService auditService,
            ObjectMapper objectMapper
    ) {
        this.paperRepository = paperRepository;
        this.pyqQuestionRepository = pyqQuestionRepository;
        this.evaluationRepository = evaluationRepository;
        this.subjectRepository = subjectRepository;
        this.topicRepository = topicRepository;
        this.documentRepository = documentRepository;
        this.pageRepository = pageRepository;
        this.chunkRepository = chunkRepository;
        this.pyqAnalyzerAi = pyqAnalyzerAi;
        this.descriptiveEvaluatorAi = descriptiveEvaluatorAi;
        this.masteryService = masteryService;
        this.gamificationService = gamificationService;
        this.ownershipGuard = ownershipGuard;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public PyqTrendsResponse analyzePyqDocument(UUID userId, PyqAnalyzeRequest req) {
        Subject subject = requireOwnedSubject(userId, req.subjectId());
        UploadedDocument doc = documentRepository.findById(req.documentId())
                .orElseThrow(() -> StudyBloomException.notFound("Uploaded document not found."));
        ownershipGuard.verifyOwner(doc.getUserId(), userId, "document");
        if (!doc.getSubjectId().equals(subject.getId())) {
            throw StudyBloomException.badRequest("DOCUMENT_SUBJECT_MISMATCH",
                    "Document belongs to a different subject.");
        }

        List<DocumentPage> pages = pageRepository.findByDocumentIdOrderByPageNumberAsc(doc.getId());
        List<Topic> topics = topicRepository.findBySubjectIdOrderByOrderIndexAsc(subject.getId());
        List<String> topicTitles = topics.stream().map(Topic::getTitle).toList();
        Map<String, Topic> topicByNorm = topics.stream()
                .collect(Collectors.toMap(t -> normalize(t.getTitle()), Function.identity(), (a, b) -> a));

        PyqAnalyzerAi.PyqAnalysisResult result = pyqAnalyzerAi.extractAndClassify(
                userId, doc.getFilename(), pages, topicTitles
        );

        String paperTitle = (req.title() != null && !req.title().isBlank()) ? req.title().trim() : doc.getFilename();
        PyqPaper paper = paperRepository.save(new PyqPaper(
                userId, subject.getId(), doc.getId(), req.examYear(), paperTitle, result.aiSource()
        ));

        for (PyqAnalyzerAi.ExtractedPyq q : result.questions()) {
            Topic matched = topicByNorm.get(normalize(q.matchedTopicTitle()));
            if (matched == null && !topics.isEmpty() && !q.matchedTopicTitle().isBlank()) {
                matched = topics.stream()
                        .filter(t -> normalize(t.getTitle()).contains(normalize(q.matchedTopicTitle()))
                                || normalize(q.matchedTopicTitle()).contains(normalize(t.getTitle())))
                        .findFirst()
                        .orElse(null);
            }
            String confidence = matched == null ? "LOW" : q.confidence();
            boolean autoApproved = "GEMINI".equals(result.aiSource()) && !"LOW".equals(confidence);
            String hash = TokenHashUtil.sha256(normalize(q.questionText())).substring(0, 24);
            pyqQuestionRepository.save(new PyqQuestion(
                    paper.getId(),
                    userId,
                    subject.getId(),
                    matched != null ? matched.getId() : null,
                    q.questionNumber(),
                    q.sectionLabel(),
                    q.questionText(),
                    q.pageNumber(),
                    q.marks(),
                    q.difficulty(),
                    confidence,
                    autoApproved,
                    hash
            ));
        }

        auditService.record(userId, "PYQ_ANALYZE", "SUCCESS", "Analyzed PYQ paper " + paper.getId());
        return getTrends(userId, subject.getId());
    }

    @Transactional
    public PyqQuestionDto updateQuestion(UUID userId, UUID questionId, UpdatePyqQuestionRequest req) {
        PyqQuestion q = pyqQuestionRepository.findById(questionId)
                .orElseThrow(() -> StudyBloomException.notFound("PYQ question not found."));
        ownershipGuard.verifyOwner(q.getUserId(), userId, "PYQ question");

        if (req.questionText() != null && !req.questionText().isBlank()) {
            q.setQuestionText(req.questionText().trim());
            q.setQuestionHash(TokenHashUtil.sha256(normalize(req.questionText())).substring(0, 24));
        }
        if (req.questionNumber() != null) {
            q.setQuestionNumber(req.questionNumber().trim());
        }
        if (req.sectionLabel() != null) {
            q.setSectionLabel(req.sectionLabel().trim());
        }
        if (req.marks() != null && req.marks() >= 1 && req.marks() <= 100) {
            q.setMarks(req.marks());
        }
        if (req.topicId() != null) {
            Topic t = topicRepository.findById(req.topicId())
                    .orElseThrow(() -> StudyBloomException.notFound("Topic not found."));
            ownershipGuard.verifyOwner(t.getUserId(), userId, "topic");
            q.setTopicId(t.getId());
            q.setConfidence("HIGH");
        }
        if (req.approved() != null) {
            q.setApproved(req.approved());
            if (Boolean.TRUE.equals(req.approved()) && q.getTopicId() != null) {
                q.setConfidence("HIGH");
            }
        }
        pyqQuestionRepository.save(q);
        return toQuestionDto(q, Map.of(), Map.of(), 1L);
    }

    @Transactional
    public void deleteQuestion(UUID userId, UUID questionId) {
        PyqQuestion q = pyqQuestionRepository.findById(questionId)
                .orElseThrow(() -> StudyBloomException.notFound("PYQ question not found."));
        ownershipGuard.verifyOwner(q.getUserId(), userId, "PYQ question");
        pyqQuestionRepository.delete(q);
    }

    @Transactional(readOnly = true)
    public PyqTrendsResponse getTrends(UUID userId, UUID subjectId) {
        requireOwnedSubject(userId, subjectId);
        List<PyqPaper> papers = paperRepository.findByUserIdAndSubjectIdOrderByCreatedAtDesc(userId, subjectId);
        List<PyqQuestion> questions = pyqQuestionRepository.findByUserIdAndSubjectIdOrderByCreatedAtDesc(userId, subjectId);
        Map<UUID, PyqPaper> paperById = papers.stream().collect(Collectors.toMap(PyqPaper::getId, Function.identity()));
        Map<UUID, Topic> topicById = topicRepository.findBySubjectIdOrderByOrderIndexAsc(subjectId).stream()
                .collect(Collectors.toMap(Topic::getId, Function.identity()));

        Map<String, Long> hashCounts = questions.stream()
                .collect(Collectors.groupingBy(PyqQuestion::getQuestionHash, Collectors.counting()));

        Map<UUID, List<PyqQuestion>> byTopic = new LinkedHashMap<>();
        for (PyqQuestion q : questions) {
            if (q.getTopicId() != null) {
                byTopic.computeIfAbsent(q.getTopicId(), k -> new ArrayList<>()).add(q);
            }
        }

        List<TopicFrequencyDto> freqs = byTopic.entrySet().stream()
                .map(e -> {
                    Topic t = topicById.get(e.getKey());
                    String title = t != null ? t.getTitle() : "Mapped Topic";
                    int marks = e.getValue().stream().mapToInt(PyqQuestion::getMarks).sum();
                    List<String> sources = e.getValue().stream()
                            .map(q -> {
                                PyqPaper p = paperById.get(q.getPyqPaperId());
                                return p != null ? p.getTitle() : "Uploaded Paper";
                            })
                            .distinct()
                            .toList();
                    return new TopicFrequencyDto(e.getKey(), title, e.getValue().size(), marks, sources);
                })
                .sorted(Comparator.comparingLong(TopicFrequencyDto::questionCount).reversed())
                .toList();

        List<PyqQuestionDto> qDtos = questions.stream()
                .map(q -> toQuestionDto(q, topicById, paperById, hashCounts.getOrDefault(q.getQuestionHash(), 0L)))
                .toList();

        return new PyqTrendsResponse(
                subjectId,
                "Historical frequency reflects your uploaded past papers only and never guarantees future exam questions.",
                papers.size(),
                questions.size(),
                freqs,
                qDtos
        );
    }

    @Transactional(readOnly = true)
    public List<PyqQuestionDto> getQuestionsForTopic(UUID userId, UUID topicId) {
        Topic topic = topicRepository.findById(topicId)
                .orElseThrow(() -> StudyBloomException.notFound("Topic not found."));
        ownershipGuard.verifyOwner(topic.getUserId(), userId, "topic");
        return pyqQuestionRepository.findByUserIdAndTopicIdOrderByCreatedAtDesc(userId, topicId).stream()
                .map(q -> new PyqQuestionDto(
                        q.getId(), topic.getId(), topic.getTitle(),
                        q.getQuestionNumber(), q.getSectionLabel(),
                        q.getQuestionText(), q.getPageNumber(), q.getMarks(),
                        q.getDifficulty(), q.getConfidence(), q.isApproved(), false, "Past Paper"
                ))
                .toList();
    }

    @Transactional
    public EvaluateAnswerResponse evaluateDescriptiveAnswer(UUID userId, EvaluateAnswerRequest req) {
        Subject subject = requireOwnedSubject(userId, req.subjectId());
        Topic topic = null;
        if (req.topicId() != null) {
            topic = topicRepository.findById(req.topicId())
                    .orElseThrow(() -> StudyBloomException.notFound("Topic not found."));
            ownershipGuard.verifyOwner(topic.getUserId(), userId, "topic");
        }

        StringBuilder refContext = new StringBuilder();
        List<DocumentChunk> chunks = chunkRepository.findByUserIdAndSubjectId(userId, subject.getId());
        for (int i = 0; i < Math.min(3, chunks.size()); i++) {
            DocumentChunk c = chunks.get(i);
            refContext.append("[").append(c.getFilename()).append(", p.").append(c.getPageNumber()).append("] ")
                    .append(c.getChunkText()).append("\n");
        }

        DescriptiveEvaluatorAi.EvaluationFeedback eval = descriptiveEvaluatorAi.evaluate(
                userId,
                subject.getName() + (topic != null ? " — " + topic.getTitle() : ""),
                req.questionText(),
                req.studentAnswer(),
                req.rubricText(),
                refContext.toString()
        );

        String feedbackJson = writeJson(eval);
        AnswerEvaluation saved = evaluationRepository.save(new AnswerEvaluation(
                userId, subject.getId(), topic != null ? topic.getId() : null,
                req.questionText().trim(), req.studentAnswer().trim(), req.rubricText(),
                eval.scoreOutOf10(), feedbackJson, eval.aiSource()
        ));

        double updatedMastery = 0.0;
        String band = "RED";
        if (topic != null) {
            TopicMastery tm = masteryService.recordDescriptiveEvaluation(userId, topic, eval.scoreOutOf10());
            updatedMastery = tm.getMasteryScore();
            band = tm.getStatusBand();
        }
        gamificationService.recordStudyActivity(userId, 15);
        gamificationService.awardBadgeIfMissing(userId, "EXAMINER_EVALUATED");

        return new EvaluateAnswerResponse(
                saved.getId(),
                eval.scoreOutOf10(),
                eval.pointsCovered(),
                eval.missingPoints(),
                eval.incorrectConcepts(),
                eval.suggestedImprovement(),
                eval.modelAnswer(),
                eval.aiSource(),
                updatedMastery,
                band,
                saved.getCreatedAt()
        );
    }

    @Transactional(readOnly = true)
    public List<EvaluateAnswerResponse> evaluationHistory(UUID userId) {
        return evaluationRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .limit(20)
                .map(ev -> {
                    DescriptiveEvaluatorAi.EvaluationFeedback parsed = readEvaluation(ev.getFeedbackJson(), ev.getScoreOutOf10(), ev.getAiSource());
                    return new EvaluateAnswerResponse(
                            ev.getId(), ev.getScoreOutOf10(), parsed.pointsCovered(), parsed.missingPoints(),
                            parsed.incorrectConcepts(), parsed.suggestedImprovement(), parsed.modelAnswer(),
                            ev.getAiSource(), 0.0, "RED", ev.getCreatedAt()
                    );
                })
                .toList();
    }

    private PyqQuestionDto toQuestionDto(
            PyqQuestion q,
            Map<UUID, Topic> topicById,
            Map<UUID, PyqPaper> paperById,
            long hashCount
    ) {
        Topic t = q.getTopicId() != null
                ? topicById.getOrDefault(q.getTopicId(), topicRepository.findById(q.getTopicId()).orElse(null))
                : null;
        PyqPaper p = paperById.get(q.getPyqPaperId());
        return new PyqQuestionDto(
                q.getId(),
                q.getTopicId(),
                t != null ? t.getTitle() : "Unmapped — Needs Review",
                q.getQuestionNumber(),
                q.getSectionLabel(),
                q.getQuestionText(),
                q.getPageNumber(),
                q.getMarks(),
                q.getDifficulty(),
                q.getConfidence(),
                q.isApproved(),
                hashCount > 1,
                p != null ? p.getTitle() : "Past Paper"
        );
    }

    private Subject requireOwnedSubject(UUID userId, UUID subjectId) {
        Subject s = subjectRepository.findById(subjectId)
                .orElseThrow(() -> StudyBloomException.notFound("Subject not found."));
        ownershipGuard.verifyOwner(s.getUserId(), userId, "subject");
        return s;
    }

    private String normalize(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    private String writeJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            return "{}";
        }
    }

    private DescriptiveEvaluatorAi.EvaluationFeedback readEvaluation(String json, int score, String source) {
        try {
            return objectMapper.readValue(json, DescriptiveEvaluatorAi.EvaluationFeedback.class);
        } catch (Exception ex) {
            return new DescriptiveEvaluatorAi.EvaluationFeedback(score, List.of(), List.of(), List.of(), "", "", source);
        }
    }
}
