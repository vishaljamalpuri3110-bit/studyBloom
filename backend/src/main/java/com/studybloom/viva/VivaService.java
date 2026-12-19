package com.studybloom.viva;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studybloom.ai.VivaAi;
import com.studybloom.common.OwnershipGuard;
import com.studybloom.common.StudyBloomException;
import com.studybloom.curriculum.Topic;
import com.studybloom.curriculum.TopicRepository;
import com.studybloom.gamification.GamificationService;
import com.studybloom.mastery.MasteryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class VivaService {

    public record VivaTurn(
            int round,
            String question,
            String studentAnswer,
            Integer scoreOutOf10,
            String feedback
    ) {}

    public record VivaSessionDto(
            UUID id,
            UUID topicId,
            String topicTitle,
            String status,
            int currentRound,
            int maxRounds,
            double averageScore,
            List<VivaTurn> turns,
            Instant createdAt
    ) {}

    private final VivaSessionRepository vivaRepository;
    private final TopicRepository topicRepository;
    private final VivaAi vivaAi;
    private final MasteryService masteryService;
    private final GamificationService gamificationService;
    private final OwnershipGuard ownershipGuard;
    private final ObjectMapper objectMapper;

    public VivaService(
            VivaSessionRepository vivaRepository,
            TopicRepository topicRepository,
            VivaAi vivaAi,
            MasteryService masteryService,
            GamificationService gamificationService,
            OwnershipGuard ownershipGuard,
            ObjectMapper objectMapper
    ) {
        this.vivaRepository = vivaRepository;
        this.topicRepository = topicRepository;
        this.vivaAi = vivaAi;
        this.masteryService = masteryService;
        this.gamificationService = gamificationService;
        this.ownershipGuard = ownershipGuard;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public VivaSessionDto startSession(UUID userId, UUID topicId, int maxRounds) {
        Topic topic = topicRepository.findById(topicId)
                .orElseThrow(() -> StudyBloomException.notFound("Topic not found."));
        ownershipGuard.verifyOwner(topic.getUserId(), userId, "topic");

        int rounds = Math.max(2, Math.min(5, maxRounds <= 0 ? 3 : maxRounds));
        String opening = vivaAi.openingQuestion(userId, topic.getTitle(), topic.getLearningObjectives());
        List<VivaTurn> turns = List.of(new VivaTurn(1, opening, null, null, null));

        VivaSession saved = vivaRepository.save(new VivaSession(
                userId, topic.getSubjectId(), topic.getId(), rounds, writeTurns(turns)
        ));
        return toDto(saved, topic.getTitle(), turns);
    }

    @Transactional
    public VivaSessionDto submitResponse(UUID userId, UUID sessionId, String studentResponse) {
        VivaSession session = vivaRepository.findById(sessionId)
                .orElseThrow(() -> StudyBloomException.notFound("Viva session not found."));
        ownershipGuard.verifyOwner(session.getUserId(), userId, "viva session");
        if (!"ACTIVE".equals(session.getStatus())) {
            throw StudyBloomException.badRequest("VIVA_COMPLETED", "This viva session is already completed.");
        }

        Topic topic = topicRepository.findById(session.getTopicId())
                .orElseThrow(() -> StudyBloomException.notFound("Topic not found."));

        List<VivaTurn> turns = new ArrayList<>(readTurns(session.getTranscriptJson()));
        VivaTurn activeTurn = turns.get(turns.size() - 1);

        VivaAi.VivaTurnFeedback fb = vivaAi.evaluateAndFollowUp(
                userId,
                topic.getTitle(),
                activeTurn.round(),
                session.getMaxRounds(),
                activeTurn.question(),
                studentResponse.trim()
        );

        turns.set(turns.size() - 1, new VivaTurn(
                activeTurn.round(),
                activeTurn.question(),
                studentResponse.trim(),
                fb.scoreOutOf10(),
                fb.feedback()
        ));

        double avg = turns.stream()
                .filter(t -> t.scoreOutOf10() != null)
                .mapToInt(VivaTurn::scoreOutOf10)
                .average()
                .orElse(0.0);
        session.setAverageScore(Math.round(avg * 10.0) / 10.0);

        if (activeTurn.round() >= session.getMaxRounds()) {
            session.setStatus("COMPLETED");
            session.setCompletedAt(Instant.now());
            masteryService.recordDescriptiveEvaluation(userId, topic, (int) Math.round(avg));
            gamificationService.recordStudyActivity(userId, 20);
        } else {
            int nextRound = activeTurn.round() + 1;
            session.setCurrentRound(nextRound);
            turns.add(new VivaTurn(nextRound, fb.nextQuestion(), null, null, null));
        }

        session.setTranscriptJson(writeTurns(turns));
        vivaRepository.save(session);
        return toDto(session, topic.getTitle(), turns);
    }

    @Transactional(readOnly = true)
    public List<VivaSessionDto> history(UUID userId) {
        return vivaRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .limit(15)
                .map(s -> {
                    String topicTitle = topicRepository.findById(s.getTopicId())
                            .map(Topic::getTitle).orElse("Topic");
                    return toDto(s, topicTitle, readTurns(s.getTranscriptJson()));
                })
                .toList();
    }

    private VivaSessionDto toDto(VivaSession s, String topicTitle, List<VivaTurn> turns) {
        return new VivaSessionDto(
                s.getId(), s.getTopicId(), topicTitle, s.getStatus(),
                s.getCurrentRound(), s.getMaxRounds(), s.getAverageScore(), turns, s.getCreatedAt()
        );
    }

    private String writeTurns(List<VivaTurn> turns) {
        try {
            return objectMapper.writeValueAsString(turns);
        } catch (Exception ex) {
            return "[]";
        }
    }

    private List<VivaTurn> readTurns(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }
}
