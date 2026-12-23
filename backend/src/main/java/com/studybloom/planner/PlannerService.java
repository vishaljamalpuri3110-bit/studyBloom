package com.studybloom.planner;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.studybloom.ai.ContentGeneratorAi;
import com.studybloom.common.OwnershipGuard;
import com.studybloom.common.StudyBloomException;
import com.studybloom.curriculum.Subject;
import com.studybloom.curriculum.SubjectRepository;
import com.studybloom.curriculum.Topic;
import com.studybloom.curriculum.TopicRepository;
import com.studybloom.examination.AnswerEvaluation;
import com.studybloom.examination.AnswerEvaluationRepository;
import com.studybloom.examination.PyqQuestion;
import com.studybloom.examination.PyqQuestionRepository;
import com.studybloom.gamification.GamificationService;
import com.studybloom.learning.TopicLesson;
import com.studybloom.learning.TopicLessonRepository;
import com.studybloom.mastery.TopicMastery;
import com.studybloom.mastery.TopicMasteryRepository;
import com.studybloom.student.StudentProfile;
import com.studybloom.student.StudentProfileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PlannerService {

    public record PlanItemDto(
            UUID id,
            UUID topicId,
            String topicTitle,
            String subjectName,
            LocalDate scheduledDate,
            double priorityScore,
            int plannedMinutes,
            boolean completed,
            double currentMastery
    ) {}

    public record StudyPlanResponse(
            UUID planId,
            UUID subjectId,
            String subjectName,
            LocalDate examDate,
            long daysRemaining,
            boolean warRoomActive,
            int dailyBudgetMinutes,
            int totalPlannedMinutes,
            int overloadedDaysCount,
            String scheduleWarning,
            List<PlanItemDto> items
    ) {}

    public record WarRoomTopicDto(
            UUID topicId,
            String title,
            double masteryScore,
            int mistakeCount,
            int attemptsCount,
            long historicalPyqHits,
            int estimatedMinutes,
            double priorityScore
    ) {}

    public record WarRoomDefinitionDto(
            UUID topicId,
            String topicTitle,
            String summary
    ) {}

    public record WarRoomResponse(
            UUID subjectId,
            String subjectName,
            LocalDate examDate,
            long hoursRemainingEstimate,
            boolean examWithin24Hours,
            String disclaimer,
            int totalTopicsCount,
            int masteredTopicsCount,
            int completedPlanItems,
            int totalPlanItems,
            List<String> missingDataReasons,
            List<WarRoomTopicDto> redZoneTopics,
            List<WarRoomTopicDto> highFrequencyPyqTopics,
            List<String> recentMistakes,
            List<WarRoomDefinitionDto> keyDefinitions,
            String quickMermaidSyntax,
            String revisionSheetMarkdown
    ) {}

    private final StudyPlanRepository planRepository;
    private final StudyPlanItemRepository itemRepository;
    private final StudySessionRepository sessionRepository;
    private final SubjectRepository subjectRepository;
    private final TopicRepository topicRepository;
    private final TopicLessonRepository lessonRepository;
    private final TopicMasteryRepository masteryRepository;
    private final PyqQuestionRepository pyqQuestionRepository;
    private final AnswerEvaluationRepository evaluationRepository;
    private final StudentProfileRepository profileRepository;
    private final ContentGeneratorAi contentGeneratorAi;
    private final GamificationService gamificationService;
    private final OwnershipGuard ownershipGuard;
    private final ObjectMapper objectMapper;

    public PlannerService(
            StudyPlanRepository planRepository,
            StudyPlanItemRepository itemRepository,
            StudySessionRepository sessionRepository,
            SubjectRepository subjectRepository,
            TopicRepository topicRepository,
            TopicLessonRepository lessonRepository,
            TopicMasteryRepository masteryRepository,
            PyqQuestionRepository pyqQuestionRepository,
            AnswerEvaluationRepository evaluationRepository,
            StudentProfileRepository profileRepository,
            ContentGeneratorAi contentGeneratorAi,
            GamificationService gamificationService,
            OwnershipGuard ownershipGuard,
            ObjectMapper objectMapper
    ) {
        this.planRepository = planRepository;
        this.itemRepository = itemRepository;
        this.sessionRepository = sessionRepository;
        this.subjectRepository = subjectRepository;
        this.topicRepository = topicRepository;
        this.lessonRepository = lessonRepository;
        this.masteryRepository = masteryRepository;
        this.pyqQuestionRepository = pyqQuestionRepository;
        this.evaluationRepository = evaluationRepository;
        this.profileRepository = profileRepository;
        this.contentGeneratorAi = contentGeneratorAi;
        this.gamificationService = gamificationService;
        this.ownershipGuard = ownershipGuard;
        this.objectMapper = objectMapper;
    }

    /**
     * Deterministic study-plan priority formula:
     * priority = weakness(0..100) * 0.55 + pyqFrequency * 10.0 + timeFactor * 0.2 + difficultyBoost
     */
    public static double computePriorityScore(double masteryScore, long pyqCount, int estimatedMinutes) {
        return computePriorityScore(masteryScore, pyqCount, estimatedMinutes, 1);
    }

    public static double computePriorityScore(double masteryScore, long pyqCount, int estimatedMinutes, int difficultyLevel) {
        double weakness = Math.max(0.0, 100.0 - masteryScore);
        double pyqWeight = Math.min(40.0, pyqCount * 10.0);
        double timeWeight = Math.min(20.0, estimatedMinutes / 5.0);
        double diffWeight = Math.max(0, Math.min(3, difficultyLevel) - 1) * 4.0;
        return Math.round((weakness * 0.55 + pyqWeight + timeWeight + diffWeight) * 10.0) / 10.0;
    }

    @Transactional
    public StudyPlanResponse generatePlan(UUID userId, UUID subjectId, LocalDate overrideExamDate) {
        return generatePlan(userId, subjectId, overrideExamDate, null);
    }

    @Transactional
    public StudyPlanResponse generatePlan(UUID userId, UUID subjectId, LocalDate overrideExamDate, Integer overrideDailyMinutes) {
        Subject subject = requireOwnedSubject(userId, subjectId);
        LocalDate examDate = overrideExamDate != null ? overrideExamDate : subject.getTargetExamDate();
        if (overrideExamDate != null) {
            subject.setTargetExamDate(overrideExamDate);
            subjectRepository.save(subject);
        }

        if (overrideDailyMinutes != null && overrideDailyMinutes >= 15 && overrideDailyMinutes <= 600) {
            profileRepository.findById(userId).ifPresent(profile -> {
                profile.setDailyStudyMinutes(overrideDailyMinutes);
                profileRepository.save(profile);
            });
        }

        List<Topic> topics = topicRepository.findBySubjectIdOrderByOrderIndexAsc(subjectId);
        if (topics.isEmpty()) {
            throw StudyBloomException.badRequest("NO_TOPICS", "Approve your syllabus topics before generating a study plan.");
        }

        Map<UUID, TopicMastery> masteryByTopic = masteryRepository.findByUserIdAndSubjectId(userId, subjectId).stream()
                .collect(Collectors.toMap(TopicMastery::getTopicId, Function.identity()));
        Map<UUID, Long> pyqCounts = pyqQuestionRepository.findByUserIdAndSubjectIdOrderByCreatedAtDesc(userId, subjectId).stream()
                .filter(q -> q.getTopicId() != null)
                .collect(Collectors.groupingBy(PyqQuestion::getTopicId, Collectors.counting()));

        int dailyBudget = profileRepository.findById(userId)
                .map(StudentProfile::getDailyStudyMinutes)
                .orElse(90);

        LocalDate today = LocalDate.now();
        long daysUntil = examDate != null ? Math.max(1, ChronoUnit.DAYS.between(today, examDate)) : 7;

        record RankedTopic(Topic topic, double priority, double mastery) {}
        List<RankedTopic> ranked = topics.stream()
                .map(t -> {
                    TopicMastery tm = masteryByTopic.get(t.getId());
                    double m = tm != null ? tm.getMasteryScore() : 0.0;
                    int mistakes = tm != null ? tm.getMistakeCount() : 0;
                    long pyq = pyqCounts.getOrDefault(t.getId(), 0L);
                    double basePriority = computePriorityScore(m, pyq, t.getEstimatedMinutes(), t.getDifficultyLevel());
                    double mistakeBoost = Math.min(16.0, mistakes * 3.0);
                    return new RankedTopic(t, Math.round((basePriority + mistakeBoost) * 10.0) / 10.0, m);
                })
                .sorted(Comparator.comparingDouble(RankedTopic::priority).reversed())
                .toList();

        StudyPlan plan = planRepository.save(new StudyPlan(userId, subjectId, subject.getName() + " Plan", examDate));

        int effectiveDailyBudget = Math.max(30, dailyBudget);
        int dayOffset = 0;
        int usedMinutesToday = 0;
        for (RankedTopic rt : ranked) {
            int mins = Math.max(15, rt.topic().getEstimatedMinutes());
            if (usedMinutesToday > 0 && usedMinutesToday + mins > effectiveDailyBudget && dayOffset + 1 < daysUntil) {
                dayOffset++;
                usedMinutesToday = 0;
            }
            itemRepository.save(new StudyPlanItem(
                    plan.getId(),
                    userId,
                    subjectId,
                    rt.topic().getId(),
                    today.plusDays(dayOffset),
                    rt.priority(),
                    mins
            ));
            usedMinutesToday += mins;
        }

        return getPlanForSubject(userId, subjectId);
    }

    @Transactional(readOnly = true)
    public StudyPlanResponse getPlanForSubject(UUID userId, UUID subjectId) {
        Subject subject = requireOwnedSubject(userId, subjectId);
        List<StudyPlan> plans = planRepository.findByUserIdAndSubjectIdOrderByCreatedAtDesc(userId, subjectId);
        LocalDate today = LocalDate.now();
        LocalDate examDate = subject.getTargetExamDate();
        long daysRemaining = examDate != null ? ChronoUnit.DAYS.between(today, examDate) : -1;
        boolean warRoom = examDate != null && daysRemaining >= 0 && daysRemaining <= 1;
        int dailyBudget = Math.max(30, profileRepository.findById(userId)
                .map(StudentProfile::getDailyStudyMinutes)
                .orElse(90));

        if (plans.isEmpty()) {
            return new StudyPlanResponse(
                    null, subject.getId(), subject.getName(), examDate, daysRemaining, warRoom,
                    dailyBudget, 0, 0,
                    examDate != null && daysRemaining < 0 ? "Target exam date is in the past. Update it to generate a realistic schedule." : null,
                    List.of()
            );
        }

        StudyPlan latest = plans.get(0);
        Map<UUID, Topic> topicById = topicRepository.findBySubjectIdOrderByOrderIndexAsc(subjectId).stream()
                .collect(Collectors.toMap(Topic::getId, Function.identity()));
        Map<UUID, TopicMastery> masteryByTopic = masteryRepository.findByUserIdAndSubjectId(userId, subjectId).stream()
                .collect(Collectors.toMap(TopicMastery::getTopicId, Function.identity()));

        List<PlanItemDto> items = itemRepository.findByPlanIdOrderByScheduledDateAscPriorityScoreDesc(latest.getId()).stream()
                .map(it -> {
                    Topic t = topicById.get(it.getTopicId());
                    double m = masteryByTopic.containsKey(it.getTopicId()) ? masteryByTopic.get(it.getTopicId()).getMasteryScore() : 0.0;
                    return new PlanItemDto(
                            it.getId(),
                            it.getTopicId(),
                            t != null ? t.getTitle() : "Topic",
                            subject.getName(),
                            it.getScheduledDate(),
                            it.getPriorityScore(),
                            it.getPlannedMinutes(),
                            it.isCompleted(),
                            m
                    );
                })
                .toList();

        int totalPlanned = items.stream().mapToInt(PlanItemDto::plannedMinutes).sum();
        Map<LocalDate, Integer> minutesByDay = items.stream()
                .filter(it -> !it.completed())
                .collect(Collectors.groupingBy(PlanItemDto::scheduledDate, Collectors.summingInt(PlanItemDto::plannedMinutes)));
        int overloadedDays = (int) minutesByDay.values().stream().filter(m -> m > dailyBudget).count();
        String warning = null;
        if (examDate != null && daysRemaining < 0) {
            warning = "Your target exam date is in the past. Update the date to reschedule accurately.";
        } else if (overloadedDays > 0) {
            warning = overloadedDays + " day(s) exceed your " + dailyBudget
                    + " min daily study target because of the remaining workload before your exam. Focus on the highest-priority topics first or raise your daily target in Profile.";
        }

        return new StudyPlanResponse(
                latest.getId(), subject.getId(), subject.getName(), examDate, daysRemaining, warRoom,
                dailyBudget, totalPlanned, overloadedDays, warning, items
        );
    }

    @Transactional
    public PlanItemDto toggleItemCompletion(UUID userId, UUID itemId, boolean completed) {
        StudyPlanItem item = itemRepository.findById(itemId)
                .orElseThrow(() -> StudyBloomException.notFound("Study plan item not found."));
        ownershipGuard.verifyOwner(item.getUserId(), userId, "study plan item");

        item.setCompleted(completed);
        itemRepository.save(item);
        if (completed) {
            Topic topic = topicRepository.findById(item.getTopicId()).orElse(null);
            sessionRepository.save(new StudySession(
                    userId, item.getSubjectId(), item.getTopicId(), item.getPlannedMinutes(),
                    "PLANNER_TASK", "Completed planned session: " + (topic != null ? topic.getTitle() : "Topic")
            ));
            gamificationService.recordStudyActivity(userId, 10);
        }

        Subject subject = subjectRepository.findById(item.getSubjectId()).orElseThrow();
        Topic topic = topicRepository.findById(item.getTopicId()).orElse(null);
        double m = masteryRepository.findByUserIdAndTopicId(userId, item.getTopicId())
                .map(TopicMastery::getMasteryScore).orElse(0.0);

        return new PlanItemDto(
                item.getId(), item.getTopicId(), topic != null ? topic.getTitle() : "Topic",
                subject.getName(), item.getScheduledDate(), item.getPriorityScore(),
                item.getPlannedMinutes(), item.isCompleted(), m
        );
    }

    @Transactional
    public int rescheduleMissedToToday(UUID userId) {
        LocalDate today = LocalDate.now();
        List<StudyPlanItem> missed = itemRepository.findByUserIdAndCompletedFalseAndScheduledDateBefore(userId, today);
        for (StudyPlanItem item : missed) {
            item.setScheduledDate(today);
        }
        itemRepository.saveAll(missed);
        return missed.size();
    }

    @Transactional
    public StudySession logSession(UUID userId, UUID subjectId, UUID topicId, int durationMinutes, String label) {
        Subject subject = requireOwnedSubject(userId, subjectId);
        if (topicId != null) {
            Topic t = topicRepository.findById(topicId)
                    .orElseThrow(() -> StudyBloomException.notFound("Topic not found."));
            ownershipGuard.verifyOwner(t.getUserId(), userId, "topic");
        }
        StudySession session = sessionRepository.save(new StudySession(
                userId, subject.getId(), topicId, durationMinutes, "STUDY_TIMER", label
        ));
        gamificationService.recordStudyActivity(userId, Math.max(5, durationMinutes / 5));
        return session;
    }

    @Transactional(readOnly = true)
    public List<StudySession> listSessions(UUID userId) {
        return sessionRepository.findByUserIdOrderByStartedAtDesc(userId).stream().limit(20).toList();
    }

    @Transactional(readOnly = true)
    public WarRoomResponse getWarRoom(UUID userId, UUID subjectId) {
        Subject subject = requireOwnedSubject(userId, subjectId);
        LocalDate today = LocalDate.now();
        LocalDate examDate = subject.getTargetExamDate();
        long days = examDate != null ? ChronoUnit.DAYS.between(today, examDate) : -1;
        boolean within24h = examDate != null && days >= 0 && days <= 1;
        long hoursRemaining = examDate != null && days >= 0 ? Math.max(0, days * 24) : 0;

        List<Topic> topics = topicRepository.findBySubjectIdOrderByOrderIndexAsc(subjectId);
        Map<UUID, TopicMastery> masteryByTopic = masteryRepository.findByUserIdAndSubjectId(userId, subjectId).stream()
                .collect(Collectors.toMap(TopicMastery::getTopicId, Function.identity()));
        Map<UUID, Long> pyqCounts = pyqQuestionRepository.findByUserIdAndSubjectIdOrderByCreatedAtDesc(userId, subjectId).stream()
                .filter(q -> q.getTopicId() != null)
                .collect(Collectors.groupingBy(PyqQuestion::getTopicId, Collectors.counting()));
        Map<UUID, TopicLesson> lessonByTopic = lessonRepository.findByUserIdAndSubjectId(userId, subjectId).stream()
                .collect(Collectors.toMap(TopicLesson::getTopicId, Function.identity(), (a, b) -> a));

        List<String> missingDataReasons = new ArrayList<>();
        if (examDate == null) {
            missingDataReasons.add("No target exam date set — add an exam date in Study Planner or Subject settings.");
        }
        if (topics.isEmpty()) {
            missingDataReasons.add("No approved syllabus topics yet — upload and approve a syllabus under Syllabus & PDFs or Study Planner.");
        }
        if (pyqCounts.isEmpty()) {
            missingDataReasons.add("No previous-year papers analyzed for this subject — upload a past paper in PYQ Analyzer.");
        }
        if (masteryByTopic.values().stream().allMatch(tm -> tm.getAttemptsCount() == 0)) {
            missingDataReasons.add("No quiz or examiner attempts recorded yet — take topic drills to measure real mastery.");
        }

        List<WarRoomTopicDto> all = new ArrayList<>();
        int masteredCount = 0;
        for (Topic t : topics) {
            TopicMastery tm = masteryByTopic.get(t.getId());
            double m = tm != null ? tm.getMasteryScore() : 0.0;
            if (m >= 80.0) masteredCount++;
            int mistakes = tm != null ? tm.getMistakeCount() : 0;
            int attempts = tm != null ? tm.getAttemptsCount() : 0;
            long pyq = pyqCounts.getOrDefault(t.getId(), 0L);
            all.add(new WarRoomTopicDto(
                    t.getId(), t.getTitle(), m, mistakes, attempts, pyq, t.getEstimatedMinutes(),
                    computePriorityScore(m, pyq, t.getEstimatedMinutes()) + mistakes * 4.0
            ));
        }

        List<WarRoomTopicDto> redZone = all.stream()
                .filter(w -> w.masteryScore() < 60.0)
                .sorted(Comparator.comparingDouble(WarRoomTopicDto::priorityScore).reversed())
                .limit(6)
                .toList();

        List<WarRoomTopicDto> topPyq = all.stream()
                .filter(w -> w.historicalPyqHits() > 0)
                .sorted(Comparator.comparingLong(WarRoomTopicDto::historicalPyqHits).reversed())
                .limit(6)
                .toList();

        // Real mistake insights from TopicMastery + AnswerEvaluation
        List<String> recentMistakes = new ArrayList<>();
        all.stream()
                .filter(w -> w.mistakeCount() > 0)
                .sorted(Comparator.comparingInt(WarRoomTopicDto::mistakeCount).reversed())
                .limit(4)
                .forEach(w -> recentMistakes.add(w.title() + ": " + w.mistakeCount() + " recorded mistake(s), mastery " + Math.round(w.masteryScore()) + "%"));

        List<AnswerEvaluation> evals = evaluationRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .filter(e -> subjectId.equals(e.getSubjectId()) && e.getScoreOutOf10() < 8)
                .limit(4)
                .toList();
        for (AnswerEvaluation ev : evals) {
            try {
                var node = objectMapper.readTree(ev.getFeedbackJson());
                if (node.path("missingPoints").isArray() && !node.path("missingPoints").isEmpty()) {
                    recentMistakes.add("Examiner feedback (" + ev.getScoreOutOf10() + "/10): Missing " + node.path("missingPoints").get(0).asText());
                }
            } catch (Exception ignored) {
                // ignore malformed json
            }
        }

        // Gather real concept explanations from saved lessons or topic objectives
        List<String> weakTopicDetails = redZone.stream()
                .map(w -> w.title() + " (mastery " + Math.round(w.masteryScore()) + "%, " + w.estimatedMinutes() + " min)")
                .toList();
        List<String> pyqThemes = topPyq.stream()
                .map(p -> p.title() + " (" + p.historicalPyqHits() + " question appearances)")
                .toList();
        List<String> lessonSnippets = new ArrayList<>();
        List<WarRoomDefinitionDto> keyDefinitions = new ArrayList<>();
        String quickMermaid = null;
        for (WarRoomTopicDto wt : (redZone.isEmpty() ? all.stream().limit(5).toList() : redZone)) {
            TopicLesson tl = lessonByTopic.get(wt.topicId());
            if (tl != null && !"UNCONFIGURED".equals(tl.getAiSource()) && !"FALLBACK".equals(tl.getAiSource())) {
                String excerpt = tl.getConceptExplanation();
                if (excerpt.length() > 260) excerpt = excerpt.substring(0, 260) + "...";
                lessonSnippets.add("**" + wt.title() + "**: " + excerpt);
                keyDefinitions.add(new WarRoomDefinitionDto(wt.topicId(), wt.title(), excerpt));
                if (quickMermaid == null && tl.getMermaidSyntax() != null && !tl.getMermaidSyntax().isBlank()) {
                    quickMermaid = tl.getMermaidSyntax();
                }
            } else {
                topics.stream()
                        .filter(t -> t.getId().equals(wt.topicId()))
                        .findFirst()
                        .ifPresent(t -> {
                            String obj = t.getLearningObjectives() != null && !t.getLearningObjectives().isBlank()
                                    ? t.getLearningObjectives().replace("\n", "; ")
                                    : t.getDescription();
                            if (obj != null && !obj.isBlank()) {
                                lessonSnippets.add("**" + t.getTitle() + "**: " + obj);
                                keyDefinitions.add(new WarRoomDefinitionDto(t.getId(), t.getTitle(), obj));
                            }
                        });
            }
        }

        int completedPlanItems = 0;
        int totalPlanItems = 0;
        List<StudyPlan> plans = planRepository.findByUserIdAndSubjectIdOrderByCreatedAtDesc(userId, subjectId);
        if (!plans.isEmpty()) {
            List<StudyPlanItem> planItems = itemRepository.findByPlanIdOrderByScheduledDateAscPriorityScoreDesc(plans.get(0).getId());
            totalPlanItems = planItems.size();
            completedPlanItems = (int) planItems.stream().filter(StudyPlanItem::isCompleted).count();
        }

        String sheet = contentGeneratorAi.generateRevisionSheet(
                userId,
                subject.getName(),
                weakTopicDetails,
                pyqThemes,
                lessonSnippets,
                recentMistakes
        );

        return new WarRoomResponse(
                subject.getId(),
                subject.getName(),
                examDate,
                hoursRemaining,
                within24h,
                "Historical frequency and priority rankings guide rapid revision and do not guarantee exam questions.",
                topics.size(),
                masteredCount,
                completedPlanItems,
                totalPlanItems,
                missingDataReasons,
                redZone,
                topPyq,
                recentMistakes,
                keyDefinitions,
                quickMermaid,
                sheet
        );
    }

    private Subject requireOwnedSubject(UUID userId, UUID subjectId) {
        Subject s = subjectRepository.findById(subjectId)
                .orElseThrow(() -> StudyBloomException.notFound("Subject not found."));
        ownershipGuard.verifyOwner(s.getUserId(), userId, "subject");
        return s;
    }
}
