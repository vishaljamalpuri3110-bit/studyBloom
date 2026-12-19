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
        topicRepository.deleteBySubjectId(subjectId);
        unitRepository.deleteBySubjectId(subjectId);

        Map<String, Topic> topicByNormalizedTitle = new LinkedHashMap<>();
        List<PendingPrereq> pendingPrereqs = new ArrayList<>();
        int topicOrder = 0;

        for (int uIdx = 0; uIdx < units.size(); uIdx++) {
            CurriculumDtos.EditableUnitDraft unitDraft = units.get(uIdx);
            Unit savedUnit = unitRepository.save(new Unit(
                    subjectId,
                    unitDraft.title().trim(),
                    unitDraft.description() != null ? unitDraft.description().trim() : "",
                    uIdx
            ));

            for (CurriculumDtos.EditableTopicDraft tDraft : unitDraft.topics()) {
                String objectives = tDraft.learningObjectives() == null
                        ? ""
                        : String.join("\n", tDraft.learningObjectives());
                double weight = Math.max(0.5, tDraft.estimatedMinutes() / 30.0);
                Topic savedTopic = topicRepository.save(new Topic(
                        savedUnit.getId(),
                        subjectId,
                        userId,
                        tDraft.title().trim(),
                        tDraft.moduleName() != null ? tDraft.moduleName().trim() : savedUnit.getTitle(),
                        tDraft.description() != null ? tDraft.description().trim() : "",
                        objectives,
                        tDraft.estimatedMinutes(),
                        weight,
                        tDraft.difficultyLevel(),
                        topicOrder++
                ));

                topicByNormalizedTitle.putIfAbsent(normalizeTitle(savedTopic.getTitle()), savedTopic);
                if (tDraft.prerequisiteTitles() != null) {
                    for (String prereqTitle : tDraft.prerequisiteTitles()) {
                        if (prereqTitle != null && !prereqTitle.isBlank()) {
                            pendingPrereqs.add(new PendingPrereq(savedTopic, normalizeTitle(prereqTitle)));
                        }
                    }
                }
            }
        }

        // Persist only earlier-defined / acyclic prerequisite relationships
        for (PendingPrereq link : pendingPrereqs) {
            Topic prereq = topicByNormalizedTitle.get(link.prereqKey());
            if (prereq != null
                    && !prereq.getId().equals(link.topic().getId())
                    && prereq.getOrderIndex() < link.topic().getOrderIndex()) {
                prerequisiteRepository.save(new TopicPrerequisite(link.topic().getId(), prereq.getId()));
            }
        }

        syllabus.setStatus("APPROVED");
        syllabusRepository.save(syllabus);
        gamificationService.awardBadgeIfMissing(userId, "SYLLABUS_ARCHITECT");
        auditService.record(userId, "SYLLABUS_APPROVE", "SUCCESS", "Approved syllabus " + syllabusId);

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
