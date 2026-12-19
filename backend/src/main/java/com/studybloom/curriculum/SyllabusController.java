package com.studybloom.curriculum;

import com.studybloom.identity.CurrentStudentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/syllabi")
public class SyllabusController {

    private final SyllabusService syllabusService;
    private final CurrentStudentService currentStudentService;

    public SyllabusController(SyllabusService syllabusService, CurrentStudentService currentStudentService) {
        this.syllabusService = syllabusService;
        this.currentStudentService = currentStudentService;
    }

    @PostMapping("/decompose")
    @ResponseStatus(HttpStatus.CREATED)
    public CurriculumDtos.SyllabusResponse decompose(@Valid @RequestBody CurriculumDtos.DecomposeSyllabusRequest req) {
        return syllabusService.decomposeFromDocument(currentStudentService.requireUserId(), req);
    }

    @GetMapping
    public List<CurriculumDtos.SyllabusResponse> listBySubject(@RequestParam("subjectId") UUID subjectId) {
        return syllabusService.listForSubject(currentStudentService.requireUserId(), subjectId);
    }

    @GetMapping("/{syllabusId}")
    public CurriculumDtos.SyllabusResponse getOne(@PathVariable UUID syllabusId) {
        return syllabusService.getSyllabus(currentStudentService.requireUserId(), syllabusId);
    }

    @PutMapping("/{syllabusId}")
    public CurriculumDtos.SyllabusResponse updateDraft(
            @PathVariable UUID syllabusId,
            @Valid @RequestBody CurriculumDtos.UpdateSyllabusDraftRequest req
    ) {
        return syllabusService.updateDraft(currentStudentService.requireUserId(), syllabusId, req);
    }

    @PostMapping("/{syllabusId}/approve")
    public CurriculumDtos.SubjectDetailResponse approve(@PathVariable UUID syllabusId) {
        return syllabusService.approve(currentStudentService.requireUserId(), syllabusId);
    }
}
