package com.studybloom.student;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "student_profiles")
public class StudentProfile {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "display_name", nullable = false, length = 120)
    private String displayName;

    @Column(name = "exam_goal", length = 160)
    private String examGoal;

    @Column(name = "daily_study_minutes", nullable = false)
    private int dailyStudyMinutes = 60;

    @Column(name = "preferred_tone", nullable = false, length = 32)
    private String preferredTone = "FRIENDLY";

    @Column(name = "reduced_motion", nullable = false)
    private boolean reducedMotion = false;

    @Column(name = "hide_characters", nullable = false)
    private boolean hideCharacters = false;

    @Column(name = "onboarding_completed", nullable = false)
    private boolean onboardingCompleted = false;

    @Column(nullable = false)
    private int xp = 0;

    @Column(name = "current_streak", nullable = false)
    private int currentStreak = 0;

    @Column(name = "streak_shields", nullable = false)
    private int streakShields = 1;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected StudentProfile() {}

    public StudentProfile(UUID userId, String displayName) {
        this.userId = userId;
        this.displayName = displayName;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public UUID getUserId() { return userId; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; touch(); }
    public String getExamGoal() { return examGoal; }
    public void setExamGoal(String examGoal) { this.examGoal = examGoal; touch(); }
    public int getDailyStudyMinutes() { return dailyStudyMinutes; }
    public void setDailyStudyMinutes(int dailyStudyMinutes) { this.dailyStudyMinutes = dailyStudyMinutes; touch(); }
    public String getPreferredTone() { return preferredTone; }
    public void setPreferredTone(String preferredTone) { this.preferredTone = preferredTone; touch(); }
    public boolean isReducedMotion() { return reducedMotion; }
    public void setReducedMotion(boolean reducedMotion) { this.reducedMotion = reducedMotion; touch(); }
    public boolean isHideCharacters() { return hideCharacters; }
    public void setHideCharacters(boolean hideCharacters) { this.hideCharacters = hideCharacters; touch(); }
    public boolean isOnboardingCompleted() { return onboardingCompleted; }
    public void setOnboardingCompleted(boolean onboardingCompleted) { this.onboardingCompleted = onboardingCompleted; touch(); }
    public int getXp() { return xp; }
    public void setXp(int xp) { this.xp = xp; touch(); }
    public int getCurrentStreak() { return currentStreak; }
    public void setCurrentStreak(int currentStreak) { this.currentStreak = currentStreak; touch(); }
    public int getStreakShields() { return streakShields; }
    public void setStreakShields(int streakShields) { this.streakShields = streakShields; touch(); }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    private void touch() {
        this.updatedAt = Instant.now();
    }
}
