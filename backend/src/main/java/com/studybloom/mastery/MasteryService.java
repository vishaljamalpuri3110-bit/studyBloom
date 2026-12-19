package com.studybloom.mastery;

import com.studybloom.common.OwnershipGuard;
import com.studybloom.common.StudyBloomException;
import com.studybloom.curriculum.Subject;
import com.studybloom.curriculum.SubjectRepository;
import com.studybloom.curriculum.Topic;
import com.studybloom.curriculum.TopicRepository;
import com.studybloom.gamification.GamificationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class MasteryService {

    public record TopicMasteryDto(
            UUID topicId,
            String topicTitle,
            double masteryScore,
            String statusBand,
            int attemptsCount,
            int mistakeCount,
            boolean lessonCompleted,
            Instant lastPracticedAt
    ) {}

    public record SubjectReadinessDto(
            UUID subjectId,
            String subjectName,
            double readinessScore,
            String statusBand,
            int greenTopics,
            int amberTopics,
            int redTopics,
            List<TopicMasteryDto> topics
    ) {}

    private final TopicMasteryRepository masteryRepository;
    private final MasteryHistoryRepository historyRepository;
    private final SubjectRepository subjectRepository;
    private final TopicRepository topicRepository;
    private final OwnershipGuard ownershipGuard;
    private final GamificationService gamificationService;

    public MasteryService(
            TopicMasteryRepository masteryRepository,
            MasteryHistoryRepository historyRepository,
            SubjectRepository subjectRepository,
            TopicRepository topicRepository,
            OwnershipGuard ownershipGuard,
            GamificationService gamificationService
    ) {
        this.masteryRepository = masteryRepository;
        this.historyRepository = historyRepository;
        this.subjectRepository = subjectRepository;
        this.topicRepository = topicRepository;
        this.ownershipGuard = ownershipGuard;
        this.gamificationService = gamificationService;
    }

    /**
     * Marks a lesson as read. Merely opening/completing reading contributes a capped 15%
     * foundation—never 100% mastery without active practice or assessment.
     */
    @Transactional
    public TopicMastery recordLessonCompletion(UUID userId, Topic topic) {
        TopicMastery tm = getOrCreate(userId, topic);
        tm.setLessonCompleted(true);
        double score = Math.max(tm.getMasteryScore(), 15.0);
        applyAndSave(tm, score, "LESSON_COMPLETED");
        return tm;
    }

    @Transactional
    public TopicMastery recordQuizOutcome(UUID userId, Topic topic, int correct, int total) {
        if (total <= 0) return getOrCreate(userId, topic);
        TopicMastery tm = getOrCreate(userId, topic);
        int mistakes = Math.max(0, total - correct);
        tm.setAttemptsCount(tm.getAttemptsCount() + 1);
        tm.setMistakeCount(tm.getMistakeCount() + mistakes);
        tm.setLastPracticedAt(Instant.now());

        double quizPct = (correct * 100.0) / total;
        double base = tm.getAttemptsCount() == 1 && tm.getMasteryScore() <= 15.0
                ? quizPct * 0.85 + (tm.isLessonCompleted() ? 10.0 : 0.0)
                : (tm.getMasteryScore() * 0.45) + (quizPct * 0.55);

        double deterministic = computeDeterministicScore(base, tm.isLessonCompleted(), tm.getMistakeCount(), tm.getLastPracticedAt());
        applyAndSave(tm, deterministic, "QUIZ_ASSESSMENT");
        return tm;
    }

    @Transactional
    public TopicMastery recordDescriptiveEvaluation(UUID userId, Topic topic, int scoreOutOf10) {
        TopicMastery tm = getOrCreate(userId, topic);
        tm.setAttemptsCount(tm.getAttemptsCount() + 1);
        if (scoreOutOf10 < 6) {
            tm.setMistakeCount(tm.getMistakeCount() + 1);
        }
        tm.setLastPracticedAt(Instant.now());

        double evalPct = Math.max(0, Math.min(10, scoreOutOf10)) * 10.0;
        double base = tm.getAttemptsCount() == 1 && tm.getMasteryScore() <= 15.0
                ? evalPct * 0.90
                : (tm.getMasteryScore() * 0.55) + (evalPct * 0.45);

        double deterministic = computeDeterministicScore(base, tm.isLessonCompleted(), tm.getMistakeCount(), tm.getLastPracticedAt());
        applyAndSave(tm, deterministic, "AI_EXAMINER");
        return tm;
    }

    @Transactional
    public TopicMastery recordFlashcardReview(UUID userId, Topic topic, String rating) {
        TopicMastery tm = getOrCreate(userId, topic);
        tm.setLastPracticedAt(Instant.now());
        double delta = switch (rating.toUpperCase()) {
            case "EASY" -> 6.0;
            case "GOOD" -> 4.0;
            case "HARD" -> 1.5;
            default -> {
                tm.setMistakeCount(tm.getMistakeCount() + 1);
                yield -5.0;
            }
        };
        double updated = Math.max(0.0, Math.min(100.0, tm.getMasteryScore() + delta));
        applyAndSave(tm, updated, "FLASHCARD_SM2");
        return tm;
    }

    @Transactional(readOnly = true)
    public SubjectReadinessDto getSubjectReadiness(UUID userId, UUID subjectId) {
        Subject subject = subjectRepository.findById(subjectId)
                .orElseThrow(() -> StudyBloomException.notFound("Subject not found."));
        ownershipGuard.verifyOwner(subject.getUserId(), userId, "subject");

        List<Topic> topics = topicRepository.findBySubjectIdOrderByOrderIndexAsc(subjectId);
        Map<UUID, TopicMastery> byTopic = masteryRepository.findByUserIdAndSubjectId(userId, subjectId).stream()
                .collect(Collectors.toMap(TopicMastery::getTopicId, Function.identity()));

        double weightedSum = 0.0;
        double totalWeight = 0.0;
        int green = 0, amber = 0, red = 0;

        List<TopicMasteryDto> topicDtos = new java.util.ArrayList<>(topics.size());
        for (Topic t : topics) {
            TopicMastery tm = byTopic.get(t.getId());
            double raw = tm != null ? tm.getMasteryScore() : 0.0;
            double score = applyRecencyDecay(raw, tm != null ? tm.getLastPracticedAt() : null);
            String band = bandFor(score);
            switch (band) {
                case "GREEN" -> green++;
                case "AMBER" -> amber++;
                default -> red++;
            }
            double w = Math.max(0.5, t.getCurriculumWeight());
            weightedSum += score * w;
            totalWeight += w;

            topicDtos.add(new TopicMasteryDto(
                    t.getId(),
                    t.getTitle(),
                    roundOne(score),
                    band,
                    tm != null ? tm.getAttemptsCount() : 0,
                    tm != null ? tm.getMistakeCount() : 0,
                    tm != null && tm.isLessonCompleted(),
                    tm != null ? tm.getLastPracticedAt() : null
            ));
        }

        double readiness = totalWeight > 0 ? roundOne(weightedSum / totalWeight) : 0.0;
        return new SubjectReadinessDto(
                subject.getId(),
                subject.getName(),
                readiness,
                bandFor(readiness),
                green,
                amber,
                red,
                topicDtos
        );
    }

    @Transactional(readOnly = true)
    public List<MasteryHistory> getTopicHistory(UUID userId, UUID topicId) {
        Topic topic = topicRepository.findById(topicId)
                .orElseThrow(() -> StudyBloomException.notFound("Topic not found."));
        ownershipGuard.verifyOwner(topic.getUserId(), userId, "topic");
        return historyRepository.findByUserIdAndTopicIdOrderByRecordedAtAsc(userId, topicId);
    }

    public static String bandFor(double score) {
        if (score >= 80.0) return "GREEN";
        if (score >= 60.0) return "AMBER";
        return "RED";
    }

    public static double computeDeterministicScore(
            double baseScore,
            boolean lessonCompleted,
            int repeatedMistakes,
            Instant lastPracticedAt
    ) {
        double lessonBoost = lessonCompleted ? 5.0 : 0.0;
        double mistakePenalty = Math.min(18.0, Math.max(0, repeatedMistakes - 1) * 2.0);
        double decayed = applyRecencyDecay(baseScore + lessonBoost - mistakePenalty, lastPracticedAt);
        return roundOne(Math.max(0.0, Math.min(100.0, decayed)));
    }

    private static double applyRecencyDecay(double score, Instant lastPracticedAt) {
        if (lastPracticedAt == null) return score;
        long days = Math.max(0, Duration.between(lastPracticedAt, Instant.now()).toDays());
        if (days <= 7) return score;
        double decay = Math.min(15.0, (days - 7) * 0.75);
        return Math.max(0.0, score - decay);
    }

    private TopicMastery getOrCreate(UUID userId, Topic topic) {
        return masteryRepository.findByUserIdAndTopicId(userId, topic.getId())
                .orElseGet(() -> new TopicMastery(userId, topic.getSubjectId(), topic.getId()));
    }

    private void applyAndSave(TopicMastery tm, double newScore, String source) {
        double clamped = roundOne(Math.max(0.0, Math.min(100.0, newScore)));
        tm.setMasteryScore(clamped);
        tm.setStatusBand(bandFor(clamped));
        masteryRepository.save(tm);
        historyRepository.save(new MasteryHistory(
                tm.getUserId(), tm.getSubjectId(), tm.getTopicId(), clamped, source
        ));
        if (clamped >= 80.0) {
            gamificationService.awardBadgeIfMissing(tm.getUserId(), "EXAM_READY_TOPIC");
        }
    }

    private static double roundOne(double v) {
        return Math.round(v * 10.0) / 10.0;
    }
}
