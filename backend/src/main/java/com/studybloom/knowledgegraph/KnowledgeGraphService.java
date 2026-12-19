package com.studybloom.knowledgegraph;

import com.studybloom.common.OwnershipGuard;
import com.studybloom.common.StudyBloomException;
import com.studybloom.curriculum.Subject;
import com.studybloom.curriculum.SubjectRepository;
import com.studybloom.curriculum.Topic;
import com.studybloom.curriculum.TopicPrerequisite;
import com.studybloom.curriculum.TopicPrerequisiteRepository;
import com.studybloom.curriculum.TopicRepository;
import com.studybloom.mastery.MasteryService;
import com.studybloom.mastery.TopicMastery;
import com.studybloom.mastery.TopicMasteryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class KnowledgeGraphService {

    public record GraphNodeDto(
            UUID topicId,
            String title,
            String unitName,
            String description,
            int estimatedMinutes,
            double masteryScore,
            String statusBand,
            boolean locked,
            String lockReason,
            List<UUID> prerequisiteTopicIds,
            List<String> prerequisiteTitles
    ) {}

    public record GraphEdgeDto(UUID fromTopicId, UUID toTopicId) {}

    public record KnowledgeGraphDto(
            UUID subjectId,
            String subjectName,
            List<GraphNodeDto> nodes,
            List<GraphEdgeDto> edges,
            List<GraphNodeDto> recommendedNext
    ) {}

    private final SubjectRepository subjectRepository;
    private final TopicRepository topicRepository;
    private final TopicPrerequisiteRepository prerequisiteRepository;
    private final TopicMasteryRepository masteryRepository;
    private final OwnershipGuard ownershipGuard;

    public KnowledgeGraphService(
            SubjectRepository subjectRepository,
            TopicRepository topicRepository,
            TopicPrerequisiteRepository prerequisiteRepository,
            TopicMasteryRepository masteryRepository,
            OwnershipGuard ownershipGuard
    ) {
        this.subjectRepository = subjectRepository;
        this.topicRepository = topicRepository;
        this.prerequisiteRepository = prerequisiteRepository;
        this.masteryRepository = masteryRepository;
        this.ownershipGuard = ownershipGuard;
    }

    @Transactional(readOnly = true)
    public KnowledgeGraphDto buildGraph(UUID userId, UUID subjectId) {
        Subject subject = subjectRepository.findById(subjectId)
                .orElseThrow(() -> StudyBloomException.notFound("Subject not found."));
        ownershipGuard.verifyOwner(subject.getUserId(), userId, "subject");

        List<Topic> topics = topicRepository.findBySubjectIdOrderByOrderIndexAsc(subjectId);
        Map<UUID, Topic> topicById = topics.stream().collect(Collectors.toMap(Topic::getId, Function.identity()));
        Map<UUID, TopicMastery> masteryByTopic = masteryRepository.findByUserIdAndSubjectId(userId, subjectId).stream()
                .collect(Collectors.toMap(TopicMastery::getTopicId, Function.identity()));

        List<UUID> topicIds = topics.stream().map(Topic::getId).toList();
        Map<UUID, List<UUID>> prereqsByTopic = new LinkedHashMap<>();
        List<GraphEdgeDto> edges = new ArrayList<>();

        if (!topicIds.isEmpty()) {
            for (TopicPrerequisite link : prerequisiteRepository.findByTopicIdIn(topicIds)) {
                prereqsByTopic.computeIfAbsent(link.getTopicId(), k -> new ArrayList<>())
                        .add(link.getPrerequisiteTopicId());
                edges.add(new GraphEdgeDto(link.getPrerequisiteTopicId(), link.getTopicId()));
            }
        }

        List<GraphNodeDto> nodes = new ArrayList<>(topics.size());
        for (Topic t : topics) {
            TopicMastery tm = masteryByTopic.get(t.getId());
            double score = tm != null ? tm.getMasteryScore() : 0.0;
            String band = MasteryService.bandFor(score);

            List<UUID> prereqIds = prereqsByTopic.getOrDefault(t.getId(), List.of());
            List<String> prereqTitles = new ArrayList<>();
            List<String> blockingTitles = new ArrayList<>();

            for (UUID pid : prereqIds) {
                Topic pt = topicById.get(pid);
                if (pt == null) continue;
                prereqTitles.add(pt.getTitle());
                TopicMastery pm = masteryByTopic.get(pid);
                double pScore = pm != null ? pm.getMasteryScore() : 0.0;
                if (pScore < 60.0) {
                    blockingTitles.add(pt.getTitle() + " (" + Math.round(pScore) + "%)");
                }
            }

            boolean locked = !blockingTitles.isEmpty();
            String lockReason = locked
                    ? "Reach at least 60% mastery in prerequisite(s): " + String.join(", ", blockingTitles)
                    : null;

            nodes.add(new GraphNodeDto(
                    t.getId(),
                    t.getTitle(),
                    t.getModuleName() != null ? t.getModuleName() : "Unit",
                    t.getDescription() != null ? t.getDescription() : "",
                    t.getEstimatedMinutes(),
                    score,
                    band,
                    locked,
                    lockReason,
                    prereqIds,
                    prereqTitles
            ));
        }

        List<GraphNodeDto> recommended = nodes.stream()
                .filter(n -> !n.locked() && n.masteryScore() < 80.0)
                .sorted((a, b) -> Double.compare(a.masteryScore(), b.masteryScore()))
                .limit(3)
                .toList();

        return new KnowledgeGraphDto(subject.getId(), subject.getName(), nodes, edges, recommended);
    }
}
