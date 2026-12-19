package com.studybloom.student;

import com.studybloom.identity.AuthDtos;
import com.studybloom.identity.AuthService;
import com.studybloom.identity.CurrentStudentService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/student")
public class StudentController {

    private final StudentService studentService;
    private final AuthService authService;
    private final CurrentStudentService currentStudentService;

    public StudentController(
            StudentService studentService,
            AuthService authService,
            CurrentStudentService currentStudentService
    ) {
        this.studentService = studentService;
        this.authService = authService;
        this.currentStudentService = currentStudentService;
    }

    @GetMapping("/profile")
    public AuthDtos.AuthUserResponse profile() {
        return authService.getUserSummary(currentStudentService.requireUserId());
    }

    @PostMapping("/onboarding")
    public AuthDtos.AuthUserResponse completeOnboarding(@Valid @RequestBody StudentDtos.OnboardingRequest req) {
        return studentService.completeOnboarding(currentStudentService.requireUserId(), req);
    }

    @PutMapping("/profile")
    public AuthDtos.AuthUserResponse updateProfile(@Valid @RequestBody StudentDtos.UpdateProfileRequest req) {
        return studentService.updateProfile(currentStudentService.requireUserId(), req);
    }

    @PutMapping("/preferences")
    public AuthDtos.AuthUserResponse updatePreferences(@Valid @RequestBody StudentDtos.UpdatePreferencesRequest req) {
        return studentService.updatePreferences(currentStudentService.requireUserId(), req);
    }

    @DeleteMapping("/account")
    public AuthDtos.MessageResponse deleteAccount(HttpServletRequest request) {
        UUID userId = currentStudentService.requireUserId();
        studentService.deleteAccount(userId);
        SecurityContextHolder.clearContext();
        var session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return new AuthDtos.MessageResponse("Your StudyBloom account has been deleted.");
    }
}
