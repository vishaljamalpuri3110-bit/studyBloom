package com.studybloom.identity;

import com.studybloom.common.AuditService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final CurrentStudentService currentStudentService;
    private final AuditService auditService;
    private final SecurityContextRepository securityContextRepository = new HttpSessionSecurityContextRepository();

    public AuthController(
            AuthService authService,
            CurrentStudentService currentStudentService,
            AuditService auditService
    ) {
        this.authService = authService;
        this.currentStudentService = currentStudentService;
        this.auditService = auditService;
    }

    @GetMapping("/csrf")
    public AuthDtos.MessageResponse csrf(CsrfToken token) {
        // Accessing CsrfToken ensures CookieCsrfTokenRepository writes the XSRF-TOKEN cookie for the SPA.
        token.getToken();
        return new AuthDtos.MessageResponse("CSRF cookie ready");
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthDtos.AuthUserResponse register(
            @Valid @RequestBody AuthDtos.RegisterRequest req,
            HttpServletRequest httpReq,
            HttpServletResponse httpRes
    ) {
        AuthDtos.AuthUserResponse created = authService.register(req, clientIp(httpReq));
        Authentication auth = authService.authenticate(
                new AuthDtos.LoginRequest(req.email(), req.password()),
                clientIp(httpReq)
        );
        establishSession(auth, httpReq, httpRes);
        return created;
    }

    @PostMapping("/login")
    public AuthDtos.AuthUserResponse login(
            @Valid @RequestBody AuthDtos.LoginRequest req,
            HttpServletRequest httpReq,
            HttpServletResponse httpRes
    ) {
        Authentication auth = authService.authenticate(req, clientIp(httpReq));
        establishSession(auth, httpReq, httpRes);
        StudentPrincipal principal = (StudentPrincipal) auth.getPrincipal();
        return authService.getUserSummary(principal.getUserId());
    }

    @PostMapping("/logout")
    public AuthDtos.MessageResponse logout(HttpServletRequest request) {
        var session = request.getSession(false);
        Authentication existing = SecurityContextHolder.getContext().getAuthentication();
        if (existing != null && existing.getPrincipal() instanceof StudentPrincipal p) {
            auditService.record(p.getUserId(), "LOGOUT", "SUCCESS", "Student signed out");
        }
        SecurityContextHolder.clearContext();
        if (session != null) {
            session.invalidate();
        }
        return new AuthDtos.MessageResponse("Signed out cleanly.");
    }

    @GetMapping("/me")
    public AuthDtos.AuthUserResponse me() {
        return authService.getUserSummary(currentStudentService.requireUserId());
    }

    @PostMapping("/verify-email")
    public AuthDtos.MessageResponse verifyEmail(@Valid @RequestBody AuthDtos.VerifyEmailRequest req) {
        return authService.verifyEmail(req.token());
    }

    @PostMapping("/forgot-password")
    public AuthDtos.MessageResponse forgotPassword(
            @Valid @RequestBody AuthDtos.ForgotPasswordRequest req,
            HttpServletRequest httpReq
    ) {
        return authService.requestPasswordReset(req.email(), clientIp(httpReq));
    }

    @PostMapping("/reset-password")
    public AuthDtos.MessageResponse resetPassword(@Valid @RequestBody AuthDtos.ResetPasswordRequest req) {
        return authService.resetPassword(req);
    }

    private void establishSession(Authentication auth, HttpServletRequest req, HttpServletResponse res) {
        if (req.getSession(false) != null) {
            req.changeSessionId();
        } else {
            req.getSession(true);
        }
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, req, res);
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
