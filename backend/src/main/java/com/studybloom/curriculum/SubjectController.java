package com.studybloom.curriculum;

import com.studybloom.identity.AuthDtos;
import com.studybloom.identity.CurrentStudentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/subjects")
public class SubjectController {

    private final SubjectService subjectService;
    private final CurrentStudentService currentStudentService;

    public SubjectController(SubjectService subjectService, CurrentStudentService currentStudentService) {
        this.subjectService = subjectService;
        this.currentStudentService = currentStudentService;
    }

    @GetMapping
    public List<CurriculumDtos.SubjectSummaryResponse> list() {
        return subjectService.list(currentStudentService.requireUserId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CurriculumDtos.SubjectSummaryResponse create(@Valid @RequestBody CurriculumDtos.CreateSubjectRequest req) {
        return subjectService.create(currentStudentService.requireUserId(), req);
    }

    @GetMapping("/{subjectId}")
    public CurriculumDtos.SubjectDetailResponse getOne(@PathVariable UUID subjectId) {
        return subjectService.getDetail(currentStudentService.requireUserId(), subjectId);
    }

    @PutMapping("/{subjectId}")
    public CurriculumDtos.SubjectSummaryResponse update(
            @PathVariable UUID subjectId,
            @Valid @RequestBody CurriculumDtos.UpdateSubjectRequest req
    ) {
        return subjectService.update(currentStudentService.requireUserId(), subjectId, req);
    }

    @DeleteMapping("/{subjectId}")
    public AuthDtos.MessageResponse delete(@PathVariable UUID subjectId) {
        subjectService.delete(currentStudentService.requireUserId(), subjectId);
        return new AuthDtos.MessageResponse("Subject deleted.");
    }
}
