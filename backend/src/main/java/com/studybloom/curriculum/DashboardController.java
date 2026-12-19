package com.studybloom.curriculum;

import com.studybloom.identity.CurrentStudentService;
import com.studybloom.learning.FlashcardReviewRepository;
import com.studybloom.learning.TopicLesson;
import com.studybloom.learning.TopicLessonRepository;
import com.studybloom.mastery.MasteryService;
import com.studybloom.mastery.TopicMastery;
import com.studybloom.mastery.TopicMasteryRepository;
import com.studybloom.planner.StudyPlanItem;
import com.studybloom.planner.StudyPlanItemRepository;
import com.studybloom.planner.StudySession;
import com.studybloom.planner.StudySessionRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    public record DashboardExamSummary(
            UUID subjectId,
            String subjectName,
            LocalDate examDate,
            long daysRemaining,
            boolean isWarRoomActive
    ) {}

    public record DashboardStudyTask(
            UUID id,
            UUID topicId,
            String topicTitle,
            String subjectName,
            int plannedMinutes,
            boolean completed
    ) {}

    public record DashboardSubjectProgress(
            UUID subjectId,
            String name,
            double readinessScore,
            int topicsCompleted,
            int totalTopics
    ) {}

    public record DashboardTopicMastery(
            UUID topicId,
            String title,
            String unitLabel,
            int estimatedMinutes,
            double masteryScore,
            boolean locked,
            String lockReason,
            boolean completed
    ) {}

    public record DashboardActivityItem(
            UUID id,
            String label,
            String subjectName,
            String occurredAt
    ) {}

    public record DashboardSummaryResponse(
            List<DashboardExamSummary> upcomingExams,
            List<DashboardStudyTask> todaysPlan,
            List<DashboardSubjectProgress> subjects,
            List<DashboardTopicMastery> topics,
            DashboardTopicMastery continueLearning,
            int dueFlashcardsCount,
            List<DashboardActivityItem> recentActivity
    ) {}

    private static final DateTimeFormatter ACTIVITY_FMT =
            DateTimeFormatter.ofPattern("MMM d, HH:mm").withZone(ZoneId.systemDefault());

    private final SubjectRepository subjectRepository;
    private final TopicRepository topicRepository;
    private final TopicMasteryRepository masteryRepository;
    private final TopicPrerequisiteRepository prerequisiteRepository;
    private final TopicLessonRepository lessonRepository;
    private final StudyPlanItemRepository planItemRepository;
    private final FlashcardReviewRepository reviewRepository;
    private final StudySessionRepository sessionRepository;
    private final MasteryService masteryService;
    private final CurrentStudentService currentStudentService;

    public DashboardController(
            SubjectRepository subjectRepository,
            TopicRepository topicRepository,
            TopicMasteryRepository masteryRepository,
            TopicPrerequisiteRepository prerequisiteRepository,
            TopicLessonRepository lessonRepository,
            StudyPlanItemRepository planItemRepository,
            FlashcardReviewRepository reviewRepository,
            StudySessionRepository sessionRepository,
            MasteryService masteryService,
            CurrentStudentService currentStudentService
    ) {
        this.subjectRepository = subjectRepository;
        this.topicRepository = topicRepository;
        this.masteryRepository = masteryRepository;
        this.prerequisiteRepository = prerequisiteRepository;
        this.lessonRepository = lessonRepository;
        this.planItemRepository = planItemRepository;
        this.reviewRepository = reviewRepository;
        this.sessionRepository = sessionRepository;
        this.masteryService = masteryService;
        this.currentStudentService = currentStudentService;
    }

    @GetMapping
    public DashboardSummaryResponse getSummary() {
        UUID userId = currentStudentService.requireUserId();
        List<Subject> subjects = subjectRepository.findByUserIdOrderByCreatedAtDesc(userId);
        List<Topic> allTopics = topicRepository.findByUserIdOrderByCreatedAtDesc(userId);
        Map<UUID, Subject> subjectById = subjects.stream()
                .collect(Collectors.toMap(Subject::getId, Function.identity()));
        Map<UUID, Topic> topicById = allTopics.stream()
                .collect(Collectors.toMap(Topic::getId, Function.identity()));
        Map<UUID, TopicMastery> masteryByTopic = masteryRepository.findByUserId(userId).stream()
                .collect(Collectors.toMap(TopicMastery::getTopicId, Function.identity()));

        LocalDate today = LocalDate.now();

        List<DashboardExamSummary> upcomingExams = subjects.stream()
                .filter(s -> s.getTargetExamDate() != null && !s.getTargetExamDate().isBefore(today))
                .sorted(Comparator.comparing(Subject::getTargetExamDate))
                .map(s -> {
                    long days = ChronoUnit.DAYS.between(today, s.getTargetExamDate());
                    return new DashboardExamSummary(s.getId(), s.getName(), s.getTargetExamDate(), days, days <= 1);
                })
                .toList();

        List<DashboardSubjectProgress> subjectProgress = subjects.stream()
                .map(s -> {
                    MasteryService.SubjectReadinessDto readiness = masteryService.getSubjectReadiness(userId, s.getId());
                    int completedCount = (int) lessonRepository.findByUserIdAndSubjectId(userId, s.getId()).stream()
                            .filter(TopicLesson::isCompleted).count();
                    return new DashboardSubjectProgress(
                            s.getId(),
                            s.getName(),
                            readiness.readinessScore(),
                            completedCount,
                            readiness.topics().size()
                    );
                })
                .toList();

        List<UUID> topTopicIds = allTopics.stream().limit(6).map(Topic::getId).toList();
        Map<UUID, List<UUID>> prereqs = new java.util.HashMap<>();
        if (!topTopicIds.isEmpty()) {
            for (TopicPrerequisite tp : prerequisiteRepository.findByTopicIdIn(topTopicIds)) {
                prereqs.computeIfAbsent(tp.getTopicId(), k -> new java.util.ArrayList<>())
                        .add(tp.getPrerequisiteTopicId());
            }
        }

        List<DashboardTopicMastery> topicDtos = allTopics.stream()
                .limit(6)
                .map(t -> {
                    TopicMastery tm = masteryByTopic.get(t.getId());
                    double score = tm != null ? tm.getMasteryScore() : 0.0;
                    boolean completed = tm != null && tm.isLessonCompleted();
                    List<UUID> pIds = prereqs.getOrDefault(t.getId(), List.of());
                    boolean locked = pIds.stream().anyMatch(pid -> {
                        TopicMastery pm = masteryByTopic.get(pid);
                        return pm == null || pm.getMasteryScore() < 60.0;
                    });
                    String lockReason = locked ? "Complete prerequisite topics (60%+ mastery) to unlock." : null;
                    return new DashboardTopicMastery(
                            t.getId(),
                            t.getTitle(),
                            t.getModuleName() != null ? t.getModuleName() : "Unit",
                            t.getEstimatedMinutes(),
                            score,
                            locked,
                            lockReason,
                            completed
                    );
                })
                .toList();

        List<StudyPlanItem> todayItems = planItemRepository.findByUserIdAndScheduledDateOrderByPriorityScoreDesc(userId, today);
        List<DashboardStudyTask> todaysPlan = todayItems.stream()
                .map(it -> {
                    Topic t = topicById.get(it.getTopicId());
                    Subject s = subjectById.get(it.getSubjectId());
                    return new DashboardStudyTask(
                            it.getId(),
                            it.getTopicId(),
                            t != null ? t.getTitle() : "Topic",
                            s != null ? s.getName() : "Subject",
                            it.getPlannedMinutes(),
                            it.isCompleted()
                    );
                })
                .toList();

        DashboardTopicMastery continueLearning = topicDtos.stream()
                .filter(t -> !t.locked() && !t.completed())
                .findFirst()
                .orElse(topicDtos.isEmpty() ? null : topicDtos.get(0));

        int dueFlashcards = (int) reviewRepository.countByUserIdAndNextReviewAtLessThanEqual(userId, Instant.now());

        List<DashboardActivityItem> recentActivity = sessionRepository.findByUserIdOrderByStartedAtDesc(userId).stream()
                .limit(6)
                .map(sess -> {
                    Subject s = subjectById.get(sess.getSubjectId());
                    return new DashboardActivityItem(
                            sess.getId(),
                            sess.getLabel(),
                            s != null ? s.getName() : "Study",
                            ACTIVITY_FMT.format(sess.getStartedAt())
                    );
                })
                .toList();

        return new DashboardSummaryResponse(
                upcomingExams,
                todaysPlan,
                subjectProgress,
                topicDtos,
                continueLearning,
                dueFlashcards,
                recentActivity
        );
    }
}
