package com.studybloom.identity;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public final class AuthDtos {

    private AuthDtos() {}

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(min = 8, max = 100) String password,
            @NotBlank @Size(min = 2, max = 120) String displayName
    ) {}

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password
    ) {}

    public record VerifyEmailRequest(@NotBlank String token) {}

    public record ForgotPasswordRequest(@NotBlank @Email String email) {}

    public record ResetPasswordRequest(
            @NotBlank String token,
            @NotBlank @Size(min = 8, max = 100) String newPassword
    ) {}

    public record AuthUserResponse(
            UUID id,
            String email,
            boolean emailVerified,
            String displayName,
            String examGoal,
            int dailyStudyMinutes,
            String preferredTone,
            boolean reducedMotion,
            boolean hideCharacters,
            boolean onboardingCompleted,
            int xp,
            int currentStreak,
            int streakShields
    ) {}

    public record MessageResponse(String message) {}
}
