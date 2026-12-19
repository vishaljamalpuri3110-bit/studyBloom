package com.studybloom.student;

import com.studybloom.common.AuditService;
import com.studybloom.common.StudyBloomException;
import com.studybloom.identity.AuthDtos;
import com.studybloom.identity.AuthService;
import com.studybloom.identity.User;
import com.studybloom.identity.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class StudentService {

    private final UserRepository userRepository;
    private final StudentProfileRepository profileRepository;
    private final AuditService auditService;

    public StudentService(
            UserRepository userRepository,
            StudentProfileRepository profileRepository,
            AuditService auditService
    ) {
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.auditService = auditService;
    }

    @Transactional
    public AuthDtos.AuthUserResponse completeOnboarding(UUID userId, StudentDtos.OnboardingRequest req) {
        User user = findUser(userId);
        StudentProfile profile = findProfile(userId);
        profile.setDisplayName(req.displayName().trim());
        profile.setExamGoal(req.examGoal().trim());
        profile.setDailyStudyMinutes(req.dailyStudyMinutes());
        profile.setPreferredTone(req.preferredTone());
        profile.setOnboardingCompleted(true);
        profileRepository.save(profile);
        auditService.record(userId, "ONBOARDING_COMPLETE", "SUCCESS", "Student completed onboarding");
        return AuthService.toResponse(user, profile);
    }

    @Transactional
    public AuthDtos.AuthUserResponse updateProfile(UUID userId, StudentDtos.UpdateProfileRequest req) {
        User user = findUser(userId);
        StudentProfile profile = findProfile(userId);
        profile.setDisplayName(req.displayName().trim());
        profile.setExamGoal(req.examGoal() != null ? req.examGoal().trim() : null);
        profile.setDailyStudyMinutes(req.dailyStudyMinutes());
        profileRepository.save(profile);
        return AuthService.toResponse(user, profile);
    }

    @Transactional
    public AuthDtos.AuthUserResponse updatePreferences(UUID userId, StudentDtos.UpdatePreferencesRequest req) {
        User user = findUser(userId);
        StudentProfile profile = findProfile(userId);
        profile.setPreferredTone(req.preferredTone());
        profile.setReducedMotion(req.reducedMotion());
        profile.setHideCharacters(req.hideCharacters());
        profileRepository.save(profile);
        return AuthService.toResponse(user, profile);
    }

    @Transactional
    public void deleteAccount(UUID userId) {
        User user = findUser(userId);
        auditService.record(userId, "ACCOUNT_DELETE", "SUCCESS", "Student deleted their account");
        userRepository.delete(user);
    }

    private User findUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> StudyBloomException.notFound("Student account not found."));
    }

    private StudentProfile findProfile(UUID userId) {
        return profileRepository.findById(userId)
                .orElseThrow(() -> StudyBloomException.notFound("Student profile not found."));
    }
}
