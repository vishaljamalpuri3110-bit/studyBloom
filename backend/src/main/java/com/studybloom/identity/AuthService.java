package com.studybloom.identity;

import com.studybloom.common.AuditService;
import com.studybloom.common.RateLimiterService;
import com.studybloom.common.StudyBloomException;
import com.studybloom.student.StudentProfile;
import com.studybloom.student.StudentProfileRepository;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final StudentProfileRepository profileRepository;
    private final AuthTokenRepository authTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final EmailDispatcher emailDispatcher;
    private final AuditService auditService;
    private final RateLimiterService rateLimiterService;

    public AuthService(
            UserRepository userRepository,
            StudentProfileRepository profileRepository,
            AuthTokenRepository authTokenRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            EmailDispatcher emailDispatcher,
            AuditService auditService,
            RateLimiterService rateLimiterService
    ) {
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.authTokenRepository = authTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.emailDispatcher = emailDispatcher;
        this.auditService = auditService;
        this.rateLimiterService = rateLimiterService;
    }

    @Transactional
    public AuthDtos.AuthUserResponse register(AuthDtos.RegisterRequest req, String clientKey) {
        rateLimiterService.checkLimit("auth:register:" + clientKey, 10, Duration.ofMinutes(15));
        String normalizedEmail = req.email().toLowerCase().trim();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw StudyBloomException.conflict("EMAIL_EXISTS", "An account with this email already exists.");
        }

        User user = userRepository.save(new User(normalizedEmail, passwordEncoder.encode(req.password()), false));
        StudentProfile profile = profileRepository.save(new StudentProfile(user.getId(), req.displayName().trim()));

        String rawToken = issueToken(user.getId(), AuthToken.TokenType.EMAIL_VERIFICATION, Duration.ofHours(24));
        emailDispatcher.sendVerificationEmail(user.getEmail(), rawToken);
        auditService.record(user.getId(), "REGISTER", "SUCCESS", "Student registered via email/password");

        return toResponse(user, profile);
    }

    public Authentication authenticate(AuthDtos.LoginRequest req, String clientKey) {
        rateLimiterService.checkLimit("auth:login:" + clientKey, 15, Duration.ofMinutes(5));
        try {
            Authentication auth = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(req.email().toLowerCase().trim(), req.password())
            );
            StudentPrincipal principal = (StudentPrincipal) auth.getPrincipal();
            auditService.record(principal.getUserId(), "LOGIN", "SUCCESS", "Password authentication succeeded");
            return auth;
        } catch (AuthenticationException ex) {
            auditService.record(null, "LOGIN", "FAILURE", "Invalid email or password attempt");
            throw StudyBloomException.unauthorized("Invalid email or password.");
        }
    }

    @Transactional
    public AuthDtos.MessageResponse verifyEmail(String rawToken) {
        AuthToken token = authTokenRepository
                .findByTokenHashAndTokenType(TokenHashUtil.sha256(rawToken), AuthToken.TokenType.EMAIL_VERIFICATION)
                .filter(AuthToken::isValidNow)
                .orElseThrow(() -> StudyBloomException.badRequest("INVALID_TOKEN", "Verification link is invalid or expired."));

        User user = userRepository.findById(token.getUserId())
                .orElseThrow(() -> StudyBloomException.notFound("Account not found."));
        user.setEmailVerified(true);
        userRepository.save(user);

        token.markUsed();
        authTokenRepository.save(token);
        auditService.record(user.getId(), "VERIFY_EMAIL", "SUCCESS", "Email verified");
        return new AuthDtos.MessageResponse("Your email has been verified. You can continue studying!");
    }

    @Transactional
    public AuthDtos.MessageResponse requestPasswordReset(String email, String clientKey) {
        rateLimiterService.checkLimit("auth:forgot:" + clientKey, 6, Duration.ofMinutes(15));
        userRepository.findByEmailIgnoreCase(email.trim()).ifPresent(user -> {
            String rawToken = issueToken(user.getId(), AuthToken.TokenType.PASSWORD_RESET, Duration.ofMinutes(30));
            emailDispatcher.sendPasswordResetEmail(user.getEmail(), rawToken);
            auditService.record(user.getId(), "PASSWORD_RESET_REQUEST", "SUCCESS", "Reset token issued");
        });
        return new AuthDtos.MessageResponse("If an account exists for that email, a password reset link has been sent.");
    }

    @Transactional
    public AuthDtos.MessageResponse resetPassword(AuthDtos.ResetPasswordRequest req) {
        AuthToken token = authTokenRepository
                .findByTokenHashAndTokenType(TokenHashUtil.sha256(req.token()), AuthToken.TokenType.PASSWORD_RESET)
                .filter(AuthToken::isValidNow)
                .orElseThrow(() -> StudyBloomException.badRequest("INVALID_TOKEN", "Reset link is invalid or expired."));

        User user = userRepository.findById(token.getUserId())
                .orElseThrow(() -> StudyBloomException.notFound("Account not found."));
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        userRepository.save(user);

        token.markUsed();
        authTokenRepository.save(token);
        auditService.record(user.getId(), "PASSWORD_RESET", "SUCCESS", "Password updated");
        return new AuthDtos.MessageResponse("Your password has been updated. Please sign in.");
    }

    @Transactional(readOnly = true)
    public AuthDtos.AuthUserResponse getUserSummary(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> StudyBloomException.notFound("Student account not found."));
        StudentProfile profile = profileRepository.findById(userId)
                .orElseThrow(() -> StudyBloomException.notFound("Student profile not found."));
        return toResponse(user, profile);
    }

    private String issueToken(UUID userId, AuthToken.TokenType type, Duration ttl) {
        authTokenRepository.deleteByUserIdAndTokenType(userId, type);
        String raw = TokenHashUtil.generateUrlSafeToken();
        authTokenRepository.save(new AuthToken(userId, TokenHashUtil.sha256(raw), type, Instant.now().plus(ttl)));
        return raw;
    }

    public static AuthDtos.AuthUserResponse toResponse(User user, StudentProfile profile) {
        return new AuthDtos.AuthUserResponse(
                user.getId(),
                user.getEmail(),
                user.isEmailVerified(),
                profile.getDisplayName(),
                profile.getExamGoal(),
                profile.getDailyStudyMinutes(),
                profile.getPreferredTone(),
                profile.isReducedMotion(),
                profile.isHideCharacters(),
                profile.isOnboardingCompleted(),
                profile.getXp(),
                profile.getCurrentStreak(),
                profile.getStreakShields()
        );
    }
}
