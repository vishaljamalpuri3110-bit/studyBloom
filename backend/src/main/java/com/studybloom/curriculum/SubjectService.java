package com.studybloom.curriculum;

import com.studybloom.common.AuditService;
import com.studybloom.common.OwnershipGuard;
import com.studybloom.common.StudyBloomException;
import com.studybloom.gamification.GamificationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class SubjectService {

    private final SubjectRepository subjectRepository;
    private final UnitRepository unitRepository;
    private final TopicRepository topicRepository;
    private final TopicPrerequisiteRepository prerequisiteRepository;
    private final OwnershipGuard ownershipGuard;
    private final AuditService auditService;
    private final GamificationService gamificationService;

    public SubjectService(
            SubjectRepository subjectRepository,
            UnitRepository unitRepository,
            TopicRepository topicRepository,
            TopicPrerequisiteRepository prerequisiteRepository,
            OwnershipGuard ownershipGuard,
            AuditService auditService,
            GamificationService gamificationService
    ) {
        this.subjectRepository = subjectRepository;
        this.unitRepository = unitRepository;
        this.topicRepository = topicRepository;
        this.prerequisiteRepository = prerequisiteRepository;
        this.ownershipGuard = ownershipGuard;
        this.auditService = auditService;
        this.gamificationService = gamificationService;
    }

    @Transactional
    public CurriculumDtos.SubjectSummaryResponse create(UUID userId, CurriculumDtos.CreateSubjectRequest req) {
        Subject subject = subjectRepository.save(new Subject(
                userId,
                req.name(),
                req.code(),
                req.colorToken(),
                req.targetExamDate()
        ));
        gamificationService.awardBadgeIfMissing(userId, "FIRST_SUBJECT");
        auditService.record(userId, "SUBJECT_CREATE", "SUCCESS", "Created subject " + subject.getId());
        return toSummary(subject);
    }

    @Transactional(readOnly = true)
    public List<CurriculumDtos.SubjectSummaryResponse> list(UUID userId) {
        return subjectRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toSummary)
                .toList();
    }

    @Transactional(readOnly = true)
    public CurriculumDtos.SubjectDetailResponse getDetail(UUID userId, UUID subjectId) {
        Subject subject = requireOwnedSubject(userId, subjectId);
        List<Unit> units = unitRepository.findBySubjectIdOrderByOrderIndexAsc(subjectId);
        List<Topic> topics = topicRepository.findBySubjectIdOrderByOrderIndexAsc(subjectId);

        List<UUID> topicIds = topics.stream().map(Topic::getId).toList();
        Map<UUID, List<UUID>> prereqMap = new LinkedHashMap<>();
        if (!topicIds.isEmpty()) {
            for (TopicPrerequisite tp : prerequisiteRepository.findByTopicIdIn(topicIds)) {
                prereqMap.computeIfAbsent(tp.getTopicId(), k -> new ArrayList<>())
                        .add(tp.getPrerequisiteTopicId());
            }
        }

        Map<UUID, List<CurriculumDtos.TopicResponse>> byUnit = new LinkedHashMap<>();
        for (Topic t : topics) {
            byUnit.computeIfAbsent(t.getUnitId(), k -> new ArrayList<>())
                    .add(new CurriculumDtos.TopicResponse(
                            t.getId(),
                            t.getUnitId(),
                            t.getTitle(),
                            t.getModuleName(),
                            t.getDescription(),
                            t.getLearningObjectives(),
                            t.getEstimatedMinutes(),
                            t.getCurriculumWeight(),
                            t.getDifficultyLevel(),
                            prereqMap.getOrDefault(t.getId(), List.of())
                    ));
        }

        List<CurriculumDtos.UnitWithTopicsResponse> unitDtos = units.stream()
                .map(u -> new CurriculumDtos.UnitWithTopicsResponse(
                        u.getId(),
                        u.getTitle(),
                        u.getDescription(),
                        u.getOrderIndex(),
                        byUnit.getOrDefault(u.getId(), List.of())
                ))
                .toList();

        return new CurriculumDtos.SubjectDetailResponse(
                subject.getId(),
                subject.getName(),
                subject.getCode(),
                subject.getColorToken(),
                subject.getTargetExamDate(),
                unitDtos
        );
    }

    @Transactional
    public CurriculumDtos.SubjectSummaryResponse update(
            UUID userId,
            UUID subjectId,
            CurriculumDtos.UpdateSubjectRequest req
    ) {
        Subject subject = requireOwnedSubject(userId, subjectId);
        subject.setName(req.name());
        subject.setCode(req.code());
        if (req.colorToken() != null && !req.colorToken().isBlank()) {
            subject.setColorToken(req.colorToken());
        }
        subject.setTargetExamDate(req.targetExamDate());
        subjectRepository.save(subject);
        return toSummary(subject);
    }

    @Transactional
    public void delete(UUID userId, UUID subjectId) {
        Subject subject = requireOwnedSubject(userId, subjectId);
        subjectRepository.delete(subject);
        auditService.record(userId, "SUBJECT_DELETE", "SUCCESS", "Deleted subject " + subjectId);
    }

    public Subject requireOwnedSubject(UUID userId, UUID subjectId) {
        Subject subject = subjectRepository.findById(subjectId)
                .orElseThrow(() -> StudyBloomException.notFound("Subject not found."));
        ownershipGuard.verifyOwner(subject.getUserId(), userId, "subject");
        return subject;
    }

    private CurriculumDtos.SubjectSummaryResponse toSummary(Subject s) {
        long unitCount = unitRepository.findBySubjectIdOrderByOrderIndexAsc(s.getId()).size();
        long topicCount = topicRepository.countBySubjectId(s.getId());
        return new CurriculumDtos.SubjectSummaryResponse(
                s.getId(),
                s.getName(),
                s.getCode(),
                s.getColorToken(),
                s.getTargetExamDate(),
                unitCount,
                topicCount,
                s.getCreatedAt()
        );
    }
}
