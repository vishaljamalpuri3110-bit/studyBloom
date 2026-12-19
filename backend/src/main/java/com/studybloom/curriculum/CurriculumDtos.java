package com.studybloom.curriculum;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class CurriculumDtos {

    private CurriculumDtos() {}

    public record CreateSubjectRequest(
            @NotBlank @Size(min = 2, max = 160) String name,
            @Size(max = 40) String code,
            @Size(max = 32) String colorToken,
            LocalDate targetExamDate
    ) {}

    public record UpdateSubjectRequest(
            @NotBlank @Size(min = 2, max = 160) String name,
            @Size(max = 40) String code,
            @Size(max = 32) String colorToken,
            LocalDate targetExamDate
    ) {}

    public record SubjectSummaryResponse(
            UUID id,
            String name,
            String code,
            String colorToken,
            LocalDate targetExamDate,
            long unitCount,
            long topicCount,
            Instant createdAt
    ) {}

    public record TopicResponse(
            UUID id,
            UUID unitId,
            String title,
            String moduleName,
            String description,
            String learningObjectives,
            int estimatedMinutes,
            double curriculumWeight,
            int difficultyLevel,
            List<UUID> prerequisiteTopicIds
    ) {}

    public record UnitWithTopicsResponse(
            UUID id,
            String title,
            String description,
            int orderIndex,
            List<TopicResponse> topics
    ) {}

    public record SubjectDetailResponse(
            UUID id,
            String name,
            String code,
            String colorToken,
            LocalDate targetExamDate,
            List<UnitWithTopicsResponse> units
    ) {}

    public record DecomposeSyllabusRequest(
            @NotNull UUID subjectId,
            @NotNull UUID documentId
    ) {}

    public record EditableTopicDraft(
            @NotBlank @Size(max = 200) String title,
            @Size(max = 160) String moduleName,
            @Size(max = 1000) String description,
            List<String> learningObjectives,
            List<String> prerequisiteTitles,
            @Min(15) @Max(240) int estimatedMinutes,
            @Min(1) @Max(3) int difficultyLevel
    ) {}

    public record EditableUnitDraft(
            @NotBlank @Size(max = 200) String title,
            @Size(max = 600) String description,
            @NotEmpty List<@Valid EditableTopicDraft> topics
    ) {}

    public record UpdateSyllabusDraftRequest(
            @NotEmpty List<@Valid EditableUnitDraft> units
    ) {}

    public record SyllabusResponse(
            UUID id,
            UUID subjectId,
            UUID documentId,
            String status,
            String aiSource,
            List<EditableUnitDraft> units,
            Instant updatedAt
    ) {}
}
