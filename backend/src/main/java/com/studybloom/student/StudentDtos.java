package com.studybloom.student;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class StudentDtos {

    private StudentDtos() {}

    public record OnboardingRequest(
            @NotBlank @Size(min = 2, max = 120) String displayName,
            @NotBlank @Size(min = 2, max = 160) String examGoal,
            @Min(15) @Max(600) int dailyStudyMinutes,
            @Pattern(regexp = "FRIENDLY|QUIET|PLAYFUL") String preferredTone
    ) {}

    public record UpdateProfileRequest(
            @NotBlank @Size(min = 2, max = 120) String displayName,
            @Size(max = 160) String examGoal,
            @Min(15) @Max(600) int dailyStudyMinutes
    ) {}

    public record UpdatePreferencesRequest(
            @Pattern(regexp = "FRIENDLY|QUIET|PLAYFUL") String preferredTone,
            boolean reducedMotion,
            boolean hideCharacters
    ) {}
}
