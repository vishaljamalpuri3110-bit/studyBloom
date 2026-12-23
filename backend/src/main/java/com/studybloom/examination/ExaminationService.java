package com.studybloom.examination;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.studybloom.ai.DescriptiveEvaluatorAi;
import com.studybloom.ai.PyqAnalyzerAi;
import com.studybloom.ai.TutorAi;
import com.studybloom.common.AuditService;
import com.studybloom.common.OwnershipGuard;
import com.studybloom.common.StudyBloomException;
import com.studybloom.curriculum.Subject;
import com.studybloom.curriculum.SubjectRepository;
import com.studybloom.curriculum.Topic;
import com.studybloom.curriculum.TopicRepository;
import com.studybloom.curriculum.Unit;
import com.studybloom.curriculum.UnitRepository;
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
import com.studybloom.tutor.RagRetrievalService;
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
            String questionType,
            int pageNumber,
            int marks,
            int difficulty,
            String confidence,
            boolean approved,
            boolean suspicious,
            boolean repeatedAcrossPapers,
            String sourcePaperTitle,
            UUID sourceDocumentId
    ) {}

    public record UnitDistributionDto(
            UUID unitId,
            String unitTitle,
            long questionCount,
            int totalMarks
    ) {}

    public record MarksBucketDto(
            String label,
            long questionCount
    ) {}

    public record PracticeGenRequest(
            UUID topicId,
            String format,
            int marks,
            int difficulty
    ) {}

    public record PyqTrendsResponse(
            UUID subjectId,
            String disclaimer,
            int totalPapers,
            int totalQuestions,
            List<TopicFrequencyDto> topicFrequencies,
            List<UnitDistributionDto> unitDistribution,
            List<MarksBucketDto> marksDistribution,
            List<PyqQuestionDto> questions
    ) {}

    public record EvaluateAnswerRequest(
            UUID subjectId,
            UUID topicId,
            String questionText,
            String studentAnswer,
            String rubricText,
            Integer maxMarks
    ) {
        public EvaluateAnswerRequest(
                UUID subjectId,
                UUID topicId,
                String questionText,
                String studentAnswer,
                String rubricText
        ) {
            this(subjectId, topicId, questionText, studentAnswer, rubricText, 10);
        }
    }

    public record EvaluateAnswerResponse(
            UUID evaluationId,
            int scoreOutOf10,
            int awardedMarks,
            int maxMarks,
            int percentage,
            List<DescriptiveEvaluatorAi.CriterionScore> criteriaBreakdown,
            List<String> pointsCovered,
            List<String> missingPoints,
            List<String> incorrectConcepts,
            String suggestedImprovement,
            String modelAnswer,
            boolean sourceSufficient,
            List<String> sourceReferences,
            String aiSource,
            double updatedMasteryScore,
            String statusBand,
            Instant createdAt
    ) {}

    private final PyqPaperRepository paperRepository;
    private final PyqQuestionRepository pyqQuestionRepository;
    private final AnswerEvaluationRepository evaluationRepository;
    private final SubjectRepository subjectRepository;
    private final UnitRepository unitRepository;
    private final TopicRepository topicRepository;
    private final UploadedDocumentRepository documentRepository;
    private final DocumentPageRepository pageRepository;
    private final RagRetrievalService retrievalService;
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
            UnitRepository unitRepository,
            TopicRepository topicRepository,
            UploadedDocumentRepository documentRepository,
            DocumentPageRepository pageRepository,
            RagRetrievalService retrievalService,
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
        this.unitRepository = unitRepository;
        this.topicRepository = topicRepository;
        this.documentRepository = documentRepository;
        this.pageRepository = pageRepository;
        this.retrievalService = retrievalService;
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

        Map<UUID, Unit> unitById = unitRepository.findBySubjectIdOrderByOrderIndexAsc(subjectId).stream()
                .collect(Collectors.toMap(Unit::getId, Function.identity()));

        Map<UUID, List<PyqQuestion>> byUnit = new LinkedHashMap<>();
        int shortBucket = 0, mediumBucket = 0, longBucket = 0;
        for (PyqQuestion q : questions) {
            if (q.getMarks() <= 3) shortBucket++;
            else if (q.getMarks() <= 7) mediumBucket++;
            else longBucket++;
            if (q.getTopicId() != null) {
                Topic t = topicById.get(q.getTopicId());
                if (t != null) {
                    byUnit.computeIfAbsent(t.getUnitId(), k -> new ArrayList<>()).add(q);
                }
            }
        }
        List<UnitDistributionDto> unitDist = byUnit.entrySet().stream()
                .map(e -> {
                    Unit u = unitById.get(e.getKey());
                    int marks = e.getValue().stream().mapToInt(PyqQuestion::getMarks).sum();
                    return new UnitDistributionDto(e.getKey(), u != null ? u.getTitle() : "Unit", e.getValue().size(), marks);
                })
                .sorted(Comparator.comparingLong(UnitDistributionDto::questionCount).reversed())
                .toList();
        List<MarksBucketDto> marksDist = List.of(
                new MarksBucketDto("1–3 marks (Short)", shortBucket),
                new MarksBucketDto("4–7 marks (Medium)", mediumBucket),
                new MarksBucketDto("8+ marks (Long)", longBucket)
        );

        List<PyqQuestionDto> qDtos = questions.stream()
                .map(q -> toQuestionDto(q, topicById, paperById, hashCounts.getOrDefault(q.getQuestionHash(), 0L)))
                .toList();

        return new PyqTrendsResponse(
                subjectId,
                "Historical frequency reflects your uploaded past papers only and never guarantees future exam questions.",
                papers.size(),
                questions.size(),
                freqs,
                unitDist,
                marksDist,
                qDtos
        );
    }

    @Transactional(readOnly = true)
    public List<PyqAnalyzerAi.PracticeQuestion> generatePractice(UUID userId, UUID subjectId, PracticeGenRequest req) {
        Subject subject = requireOwnedSubject(userId, subjectId);
        List<Topic> topics = topicRepository.findBySubjectIdOrderByOrderIndexAsc(subjectId);
        if (topics.isEmpty()) {
            throw StudyBloomException.badRequest("NO_TOPICS", "Approve your syllabus topics first before generating practice questions.");
        }
        Topic chosen = topics.get(0);
        if (req.topicId() != null) {
            chosen = topics.stream()
                    .filter(t -> t.getId().equals(req.topicId()))
                    .findFirst()
                    .orElseThrow(() -> StudyBloomException.notFound("Topic not found in this subject."));
        }
        return pyqAnalyzerAi.generatePracticeQuestions(
                userId, subject.getName(), chosen.getTitle(), req.format(), req.marks(), req.difficulty()
        );
    }

    @Transactional
    public int bulkApproveQuestions(UUID userId, UUID subjectId, List<UUID> questionIds) {
        requireOwnedSubject(userId, subjectId);
        if (questionIds == null || questionIds.isEmpty()) return 0;
        int count = 0;
        for (PyqQuestion q : pyqQuestionRepository.findAllById(questionIds)) {
            if (q.getUserId().equals(userId) && q.getSubjectId().equals(subjectId)) {
                q.setApproved(true);
                if (q.getTopicId() != null) {
                    q.setConfidence("HIGH");
                }
                pyqQuestionRepository.save(q);
                count++;
            }
        }
        return count;
    }

    @Transactional
    public int deduplicateSubjectQuestions(UUID userId, UUID subjectId) {
        requireOwnedSubject(userId, subjectId);
        List<PyqQuestion> questions = pyqQuestionRepository.findByUserIdAndSubjectIdOrderByCreatedAtDesc(userId, subjectId);
        Map<String, PyqQuestion> kept = new LinkedHashMap<>();
        List<PyqQuestion> toDelete = new ArrayList<>();
        for (PyqQuestion q : questions) {
            String key = q.getQuestionHash();
            PyqQuestion existing = kept.get(key);
            if (existing == null) {
                kept.put(key, q);
            } else if (!existing.isApproved() && q.isApproved()) {
                toDelete.add(existing);
                kept.put(key, q);
            } else {
                toDelete.add(q);
            }
        }
        if (!toDelete.isEmpty()) {
            pyqQuestionRepository.deleteAll(toDelete);
        }
        return toDelete.size();
    }

    @Transactional
    public List<PyqQuestionDto> splitQuestion(UUID userId, UUID questionId, String firstText, String secondText) {
        PyqQuestion original = pyqQuestionRepository.findById(questionId)
                .orElseThrow(() -> StudyBloomException.notFound("PYQ question not found."));
        ownershipGuard.verifyOwner(original.getUserId(), userId, "PYQ question");
        String a = firstText != null ? firstText.trim() : "";
        String b = secondText != null ? secondText.trim() : "";
        if (a.length() < 10 || b.length() < 10) {
            throw StudyBloomException.badRequest("INVALID_SPLIT", "Both split questions must be at least 10 characters long.");
        }
        int halfMarks = Math.max(1, original.getMarks() / 2);
        original.setQuestionText(a);
        original.setQuestionHash(TokenHashUtil.sha256(normalize(a)).substring(0, 24));
        original.setMarks(halfMarks);
        original.setConfidence("MEDIUM");
        original.setApproved(false);
        pyqQuestionRepository.save(original);

        PyqQuestion second = pyqQuestionRepository.save(new PyqQuestion(
                original.getPyqPaperId(),
                userId,
                original.getSubjectId(),
                original.getTopicId(),
                original.getQuestionNumber() != null && !original.getQuestionNumber().isBlank()
                        ? original.getQuestionNumber() + "b" : "",
                original.getSectionLabel(),
                b,
                original.getPageNumber(),
                Math.max(1, original.getMarks() > 1 ? original.getMarks() : halfMarks),
                original.getDifficulty(),
                "MEDIUM",
                false,
                TokenHashUtil.sha256(normalize(b)).substring(0, 24)
        ));
        return List.of(
                toQuestionDto(original, Map.of(), Map.of(), 1L),
                toQuestionDto(second, Map.of(), Map.of(), 1L)
        );
    }

    @Transactional
    public PyqQuestionDto mergeQuestions(UUID userId, UUID primaryId, UUID secondaryId) {
        if (primaryId.equals(secondaryId)) {
            throw StudyBloomException.badRequest("SAME_QUESTION", "Select two different questions to merge.");
        }
        PyqQuestion primary = pyqQuestionRepository.findById(primaryId)
                .orElseThrow(() -> StudyBloomException.notFound("Primary PYQ question not found."));
        PyqQuestion secondary = pyqQuestionRepository.findById(secondaryId)
                .orElseThrow(() -> StudyBloomException.notFound("Secondary PYQ question not found."));
        ownershipGuard.verifyOwner(primary.getUserId(), userId, "PYQ question");
        ownershipGuard.verifyOwner(secondary.getUserId(), userId, "PYQ question");
        if (!primary.getSubjectId().equals(secondary.getSubjectId())) {
            throw StudyBloomException.badRequest("SUBJECT_MISMATCH", "Questions must belong to the same subject.");
        }

        String mergedText = primary.getQuestionText().trim() + " " + secondary.getQuestionText().trim();
        primary.setQuestionText(mergedText);
        primary.setQuestionHash(TokenHashUtil.sha256(normalize(mergedText)).substring(0, 24));
        primary.setMarks(Math.min(25, Math.max(primary.getMarks(), secondary.getMarks())));
        primary.setConfidence("MEDIUM");
        primary.setApproved(false);
        pyqQuestionRepository.save(primary);
        pyqQuestionRepository.delete(secondary);
        return toQuestionDto(primary, Map.of(), Map.of(), 1L);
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
                        q.getQuestionText(), PyqAnalyzerAi.inferQuestionType(q.getQuestionText(), q.getMarks()),
                        q.getPageNumber(), q.getMarks(),
                        q.getDifficulty(), q.getConfidence(), q.isApproved(),
                        q.getMarks() > 25 || q.getQuestionText().length() > 450,
                        false, "Past Paper", null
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

        int maxMarks = req.maxMarks() != null && req.maxMarks() >= 1 && req.maxMarks() <= 100
                ? req.maxMarks() : 10;

        String retrievalQuery = req.questionText() + (topic != null ? " " + topic.getTitle() : "");
        List<TutorAi.Citation> citations = retrievalService.retrieveRichContext(userId, subject.getId(), retrievalQuery);
        StringBuilder refContext = new StringBuilder();
        List<String> sourceRefs = new ArrayList<>();
        for (TutorAi.Citation c : citations) {
            refContext.append("[").append(c.filename()).append(", p.").append(c.pageNumber()).append("] ")
                    .append(c.excerpt()).append("\n");
            sourceRefs.add(c.filename() + " · p. " + c.pageNumber());
        }

        DescriptiveEvaluatorAi.EvaluationFeedback eval = descriptiveEvaluatorAi.evaluate(
                userId,
                subject.getName() + (topic != null ? " — " + topic.getTitle() : ""),
                req.questionText(),
                req.studentAnswer(),
                req.rubricText(),
                refContext.toString(),
                maxMarks
        );

        String feedbackJson = writeJson(eval);
        AnswerEvaluation saved = evaluationRepository.save(new AnswerEvaluation(
                userId, subject.getId(), topic != null ? topic.getId() : null,
                req.questionText().trim(), req.studentAnswer().trim(), req.rubricText(),
                eval.scoreOutOf10(), feedbackJson, eval.aiSource()
        ));

        double updatedMastery = 0.0;
        String band = "RED";
        if (!"UNCONFIGURED".equals(eval.aiSource())) {
            if (topic != null) {
                TopicMastery tm = masteryService.recordDescriptiveEvaluation(userId, topic, eval.scoreOutOf10());
                updatedMastery = tm.getMasteryScore();
                band = tm.getStatusBand();
            }
            gamificationService.recordStudyActivity(userId, 15);
            gamificationService.awardBadgeIfMissing(userId, "EXAMINER_EVALUATED");
        }

        return new EvaluateAnswerResponse(
                saved.getId(),
                eval.scoreOutOf10(),
                eval.awardedMarks(),
                eval.maxMarks(),
                eval.percentage(),
                eval.criteriaBreakdown(),
                eval.pointsCovered(),
                eval.missingPoints(),
                eval.incorrectConcepts(),
                eval.suggestedImprovement(),
                eval.modelAnswer(),
                eval.sourceSufficient(),
                sourceRefs.stream().distinct().toList(),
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
                            ev.getId(),
                            ev.getScoreOutOf10(),
                            parsed.awardedMarks(),
                            parsed.maxMarks() > 0 ? parsed.maxMarks() : 10,
                            parsed.percentage(),
                            parsed.criteriaBreakdown() != null ? parsed.criteriaBreakdown() : List.of(),
                            parsed.pointsCovered(),
                            parsed.missingPoints(),
                            parsed.incorrectConcepts(),
                            parsed.suggestedImprovement(),
                            parsed.modelAnswer(),
                            parsed.sourceSufficient(),
                            List.of(),
                            ev.getAiSource(),
                            0.0,
                            "RED",
                            ev.getCreatedAt()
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
        boolean suspicious = q.getMarks() > 25 || (q.getQuestionText() != null && q.getQuestionText().length() > 450);
        return new PyqQuestionDto(
                q.getId(),
                q.getTopicId(),
                t != null ? t.getTitle() : "Unmapped — Needs Review",
                q.getQuestionNumber(),
                q.getSectionLabel(),
                q.getQuestionText(),
                PyqAnalyzerAi.inferQuestionType(q.getQuestionText(), q.getMarks()),
                q.getPageNumber(),
                q.getMarks(),
                q.getDifficulty(),
                suspicious ? "LOW" : q.getConfidence(),
                q.isApproved(),
                suspicious,
                hashCount > 1,
                p != null ? p.getTitle() : "Past Paper",
                p != null ? p.getDocumentId() : null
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
