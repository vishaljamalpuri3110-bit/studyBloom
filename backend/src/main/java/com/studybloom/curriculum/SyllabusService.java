package com.studybloom.curriculum;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studybloom.ai.SyllabusDecomposerAi;
import com.studybloom.common.AuditService;
import com.studybloom.common.OwnershipGuard;
import com.studybloom.common.StudyBloomException;
import com.studybloom.documents.DocumentPage;
import com.studybloom.documents.DocumentPageRepository;
import com.studybloom.documents.UploadedDocument;
import com.studybloom.documents.UploadedDocumentRepository;
import com.studybloom.gamification.GamificationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class SyllabusService {

    private final SyllabusRepository syllabusRepository;
    private final SubjectService subjectService;
    private final UploadedDocumentRepository documentRepository;
    private final DocumentPageRepository pageRepository;
    private final UnitRepository unitRepository;
    private final TopicRepository topicRepository;
    private final TopicPrerequisiteRepository prerequisiteRepository;
    private final SyllabusDecomposerAi decomposerAi;
    private final ObjectMapper objectMapper;
    private final OwnershipGuard ownershipGuard;
    private final AuditService auditService;
    private final GamificationService gamificationService;

    public SyllabusService(
            SyllabusRepository syllabusRepository,
            SubjectService subjectService,
            UploadedDocumentRepository documentRepository,
            DocumentPageRepository pageRepository,
            UnitRepository unitRepository,
            TopicRepository topicRepository,
            TopicPrerequisiteRepository prerequisiteRepository,
            SyllabusDecomposerAi decomposerAi,
            ObjectMapper objectMapper,
            OwnershipGuard ownershipGuard,
            AuditService auditService,
            GamificationService gamificationService
    ) {
        this.syllabusRepository = syllabusRepository;
        this.subjectService = subjectService;
        this.documentRepository = documentRepository;
        this.pageRepository = pageRepository;
        this.unitRepository = unitRepository;
        this.topicRepository = topicRepository;
        this.prerequisiteRepository = prerequisiteRepository;
        this.decomposerAi = decomposerAi;
        this.objectMapper = objectMapper;
        this.ownershipGuard = ownershipGuard;
        this.auditService = auditService;
        this.gamificationService = gamificationService;
    }

    @Transactional
    public CurriculumDtos.SyllabusResponse decomposeFromDocument(
            UUID userId,
            CurriculumDtos.DecomposeSyllabusRequest req
    ) {
        Subject subject = subjectService.requireOwnedSubject(userId, req.subjectId());
        UploadedDocument doc = documentRepository.findById(req.documentId())
                .orElseThrow(() -> StudyBloomException.notFound("Uploaded document not found."));
        ownershipGuard.verifyOwner(doc.getUserId(), userId, "document");
        if (!doc.getSubjectId().equals(subject.getId())) {
            throw StudyBloomException.badRequest("DOCUMENT_SUBJECT_MISMATCH",
                    "Document belongs to a different subject.");
        }

        List<String> pageTexts = pageRepository.findByDocumentIdOrderByPageNumberAsc(doc.getId()).stream()
                .map(DocumentPage::getExtractedText)
                .toList();

        SyllabusDecomposerAi.SyllabusDraft draft = decomposerAi.decompose(
                userId, subject.getName(), doc.getFilename(), pageTexts
        );

        List<CurriculumDtos.EditableUnitDraft> editableUnits = draft.units().stream()
                .map(u -> new CurriculumDtos.EditableUnitDraft(
                        u.title(),
                        u.description(),
                        u.topics().stream()
                                .map(t -> new CurriculumDtos.EditableTopicDraft(
                                        t.title(),
                                        t.moduleName(),
                                        t.description(),
                                        t.learningObjectives(),
                                        t.prerequisiteTitles(),
                                        t.estimatedMinutes(),
                                        t.difficultyLevel()
                                ))
                                .toList()
                ))
                .toList();

        Syllabus saved = syllabusRepository.save(new Syllabus(
                subject.getId(),
                userId,
                doc.getId(),
                draft.aiSource(),
                writeJson(editableUnits)
        ));

        auditService.record(userId, "SYLLABUS_DECOMPOSE", "SUCCESS",
                "Generated syllabus draft " + saved.getId() + " via " + draft.aiSource());
        return toResponse(saved, editableUnits);
    }

    @Transactional(readOnly = true)
    public CurriculumDtos.SyllabusResponse getSyllabus(UUID userId, UUID syllabusId) {
        Syllabus syllabus = requireOwnedSyllabus(userId, syllabusId);
        return toResponse(syllabus, readUnitsJson(syllabus.getRawStructureJson()));
    }

    @Transactional(readOnly = true)
    public List<CurriculumDtos.SyllabusResponse> listForSubject(UUID userId, UUID subjectId) {
        subjectService.requireOwnedSubject(userId, subjectId);
        return syllabusRepository.findBySubjectIdOrderByCreatedAtDesc(subjectId).stream()
                .map(s -> toResponse(s, readUnitsJson(s.getRawStructureJson())))
                .toList();
    }

    @Transactional
    public CurriculumDtos.SyllabusResponse updateDraft(
            UUID userId,
            UUID syllabusId,
            CurriculumDtos.UpdateSyllabusDraftRequest req
    ) {
        Syllabus syllabus = requireOwnedSyllabus(userId, syllabusId);
        syllabus.setRawStructureJson(writeJson(req.units()));
        syllabus.setStatus("DRAFT");
        syllabusRepository.save(syllabus);
        return toResponse(syllabus, req.units());
    }

    @Transactional
    public CurriculumDtos.SubjectDetailResponse approve(UUID userId, UUID syllabusId) {
        Syllabus syllabus = requireOwnedSyllabus(userId, syllabusId);
        List<CurriculumDtos.EditableUnitDraft> units = readUnitsJson(syllabus.getRawStructureJson());
        if (units.isEmpty()) {
            throw StudyBloomException.badRequest("EMPTY_SYLLABUS", "Add at least one unit and topic before approving.");
        }

        UUID subjectId = syllabus.getSubjectId();

        // Reconcile units and topics in place so re-approving an edited syllabus
        // preserves existing topic IDs, lessons, mastery history, flashcards, PYQ links, and plans.
        List<Unit> existingUnits = unitRepository.findBySubjectIdOrderByOrderIndexAsc(subjectId);
        Map<String, Unit> existingUnitsByKey = new LinkedHashMap<>();
        for (Unit u : existingUnits) {
            existingUnitsByKey.putIfAbsent(normalizeTitle(u.getTitle()), u);
        }
        List<Topic> existingTopics = topicRepository.findBySubjectIdOrderByOrderIndexAsc(subjectId);
        Map<String, Topic> existingTopicsByKey = new LinkedHashMap<>();
        for (Topic t : existingTopics) {
            existingTopicsByKey.putIfAbsent(normalizeTitle(t.getTitle()), t);
        }

        List<UUID> existingTopicIds = existingTopics.stream().map(Topic::getId).toList();
        if (!existingTopicIds.isEmpty()) {
            prerequisiteRepository.deleteByTopicIdIn(existingTopicIds);
        }

        Map<UUID, Unit> keptUnits = new LinkedHashMap<>();
        Map<UUID, Topic> keptTopics = new LinkedHashMap<>();
        Map<String, Topic> topicByNormalizedTitle = new LinkedHashMap<>();
        List<PendingPrereq> pendingPrereqs = new ArrayList<>();
        int topicOrder = 0;

        for (int uIdx = 0; uIdx < units.size(); uIdx++) {
            CurriculumDtos.EditableUnitDraft unitDraft = units.get(uIdx);
            String uTitle = unitDraft.title().trim();
            String uDesc = unitDraft.description() != null ? unitDraft.description().trim() : "";
            String uKey = normalizeTitle(uTitle);

            Unit unit = existingUnitsByKey.get(uKey);
            if (unit != null && !keptUnits.containsKey(unit.getId())) {
                unit.setTitle(uTitle);
                unit.setDescription(uDesc);
                unit.setOrderIndex(uIdx);
                unit = unitRepository.save(unit);
            } else {
                unit = unitRepository.save(new Unit(subjectId, uTitle, uDesc, uIdx));
            }
            keptUnits.put(unit.getId(), unit);

            for (CurriculumDtos.EditableTopicDraft tDraft : unitDraft.topics()) {
                String tTitle = tDraft.title().trim();
                String tModule = tDraft.moduleName() != null && !tDraft.moduleName().isBlank()
                        ? tDraft.moduleName().trim() : unit.getTitle();
                String tDesc = tDraft.description() != null ? tDraft.description().trim() : "";
                String objectives = tDraft.learningObjectives() == null
                        ? ""
                        : String.join("\n", tDraft.learningObjectives());
                int mins = Math.max(15, Math.min(240, tDraft.estimatedMinutes() <= 0 ? 35 : tDraft.estimatedMinutes()));
                int diff = Math.max(1, Math.min(3, tDraft.difficultyLevel() <= 0 ? 1 : tDraft.difficultyLevel()));
                double weight = Math.max(0.5, mins / 30.0);
                String tKey = normalizeTitle(tTitle);

                Topic savedTopic = existingTopicsByKey.get(tKey);
                if (savedTopic != null && !keptTopics.containsKey(savedTopic.getId())) {
                    savedTopic.setUnitId(unit.getId());
                    savedTopic.setTitle(tTitle);
                    savedTopic.setModuleName(tModule);
                    savedTopic.setDescription(tDesc);
                    savedTopic.setLearningObjectives(objectives);
                    savedTopic.setEstimatedMinutes(mins);
                    savedTopic.setCurriculumWeight(weight);
                    savedTopic.setDifficultyLevel(diff);
                    savedTopic.setOrderIndex(topicOrder++);
                    savedTopic = topicRepository.save(savedTopic);
                } else {
                    savedTopic = topicRepository.save(new Topic(
                            unit.getId(),
                            subjectId,
                            userId,
                            tTitle,
                            tModule,
                            tDesc,
                            objectives,
                            mins,
                            weight,
                            diff,
                            topicOrder++
                    ));
                }
                keptTopics.put(savedTopic.getId(), savedTopic);

                topicByNormalizedTitle.putIfAbsent(tKey, savedTopic);
                if (tDraft.prerequisiteTitles() != null) {
                    for (String prereqTitle : tDraft.prerequisiteTitles()) {
                        if (prereqTitle != null && !prereqTitle.isBlank()) {
                            pendingPrereqs.add(new PendingPrereq(savedTopic, normalizeTitle(prereqTitle)));
                        }
                    }
                }
            }
        }

        // Remove only topics/units that are no longer part of the approved syllabus
        for (Topic oldTopic : existingTopics) {
            if (!keptTopics.containsKey(oldTopic.getId())) {
                topicRepository.delete(oldTopic);
            }
        }
        for (Unit oldUnit : existingUnits) {
            if (!keptUnits.containsKey(oldUnit.getId())) {
                unitRepository.delete(oldUnit);
            }
        }

        // Persist only earlier-defined / acyclic prerequisite relationships
        java.util.Set<String> addedEdges = new java.util.HashSet<>();
        for (PendingPrereq link : pendingPrereqs) {
            Topic prereq = topicByNormalizedTitle.get(link.prereqKey());
            if (prereq != null
                    && !prereq.getId().equals(link.topic().getId())
                    && prereq.getOrderIndex() < link.topic().getOrderIndex()
                    && addedEdges.add(link.topic().getId() + ":" + prereq.getId())) {
                prerequisiteRepository.save(new TopicPrerequisite(link.topic().getId(), prereq.getId()));
            }
        }

        syllabus.setStatus("APPROVED");
        syllabusRepository.save(syllabus);
        gamificationService.awardBadgeIfMissing(userId, "SYLLABUS_ARCHITECT");
        auditService.record(userId, "SYLLABUS_APPROVE", "SUCCESS",
                "Approved syllabus " + syllabusId + " (" + keptUnits.size() + " units, " + keptTopics.size() + " topics)");

        return subjectService.getDetail(userId, subjectId);
    }

    private record PendingPrereq(Topic topic, String prereqKey) {}

    private Syllabus requireOwnedSyllabus(UUID userId, UUID syllabusId) {
        Syllabus s = syllabusRepository.findById(syllabusId)
                .orElseThrow(() -> StudyBloomException.notFound("Syllabus draft not found."));
        ownershipGuard.verifyOwner(s.getUserId(), userId, "syllabus");
        return s;
    }

    private String normalizeTitle(String title) {
        return title.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    private String writeJson(List<CurriculumDtos.EditableUnitDraft> units) {
        try {
            return objectMapper.writeValueAsString(units);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize syllabus structure", ex);
        }
    }

    private List<CurriculumDtos.EditableUnitDraft> readUnitsJson(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }

    private CurriculumDtos.SyllabusResponse toResponse(Syllabus s, List<CurriculumDtos.EditableUnitDraft> units) {
        return new CurriculumDtos.SyllabusResponse(
                s.getId(),
                s.getSubjectId(),
                s.getDocumentId(),
                s.getStatus(),
                s.getAiSource(),
                units,
                s.getUpdatedAt()
        );
    }
}
