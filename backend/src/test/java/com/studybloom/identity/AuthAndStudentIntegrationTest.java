package com.studybloom.identity;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.studybloom.common.OwnershipGuard;
import com.studybloom.common.StudyBloomException;
import com.studybloom.student.StudentDtos;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthAndStudentIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OwnershipGuard ownershipGuard;

    @Test
    void healthIsPublicAndProtectedEndpointsRequireAuth() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("CSRF cookie ready"));

        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(get("/api/student/profile"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void postRequiresCsrfAndStudentLifecycleWorksEndToEnd() throws Exception {
        var registerReq = new AuthDtos.RegisterRequest("anni.student@example.com", "StrongPass123!", "Anni");

        // Missing CSRF token must be rejected
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerReq)))
                .andExpect(status().isForbidden());

        // Valid register creates student session cookie (HttpOnly)
        MvcResult regResult = mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("anni.student@example.com"))
                .andExpect(jsonPath("$.displayName").value("Anni"))
                .andExpect(jsonPath("$.onboardingCompleted").value(false))
                .andReturn();

        Cookie sessionCookie = regResult.getResponse().getCookie("SB_SESSION");
        assertThat(sessionCookie).isNotNull();
        assertThat(sessionCookie.isHttpOnly()).isTrue();

        User saved = userRepository.findByEmailIgnoreCase("anni.student@example.com").orElseThrow();
        assertThat(saved.getRole()).isEqualTo("STUDENT");
        assertThat(saved.getPasswordHash()).startsWith("$2");

        // Complete onboarding
        var onboarding = new StudentDtos.OnboardingRequest("Anni Verma", "GATE CS 2027", 90, "FRIENDLY");
        mockMvc.perform(post("/api/student/onboarding")
                        .cookie(sessionCookie)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(onboarding)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.examGoal").value("GATE CS 2027"))
                .andExpect(jsonPath("$.dailyStudyMinutes").value(90))
                .andExpect(jsonPath("$.onboardingCompleted").value(true));

        // Update profile
        var updateProfile = new StudentDtos.UpdateProfileRequest("Anni V.", "GATE CS & AI 2027", 120);
        mockMvc.perform(put("/api/student/profile")
                        .cookie(sessionCookie)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateProfile)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Anni V."))
                .andExpect(jsonPath("$.dailyStudyMinutes").value(120));

        // Update accessibility & character preferences
        var prefs = new StudentDtos.UpdatePreferencesRequest("QUIET", true, true);
        mockMvc.perform(put("/api/student/preferences")
                        .cookie(sessionCookie)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(prefs)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredTone").value("QUIET"))
                .andExpect(jsonPath("$.reducedMotion").value(true))
                .andExpect(jsonPath("$.hideCharacters").value(true));

        // Logout invalidates session
        mockMvc.perform(post("/api/auth/logout").cookie(sessionCookie).with(csrf()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/auth/me").cookie(sessionCookie))
                .andExpect(status().isUnauthorized());

        // Login with bad password fails
        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AuthDtos.LoginRequest("anni.student@example.com", "WrongPass!"))))
                .andExpect(status().isUnauthorized());

        // Login with valid password succeeds and allows account deletion
        MvcResult loginRes = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AuthDtos.LoginRequest("anni.student@example.com", "StrongPass123!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Anni V."))
                .andReturn();

        Cookie loginCookie = loginRes.getResponse().getCookie("SB_SESSION");
        assertThat(loginCookie).isNotNull();

        mockMvc.perform(delete("/api/student/account").cookie(loginCookie).with(csrf()))
                .andExpect(status().isOk());

        assertThat(userRepository.findByEmailIgnoreCase("anni.student@example.com")).isEmpty();
    }

    @Test
    void ownershipGuardBlocksCrossStudentAccess() {
        UUID owner = UUID.randomUUID();
        UUID otherStudent = UUID.randomUUID();

        ownershipGuard.verifyOwner(owner, owner, "subject");
        assertThatThrownBy(() -> ownershipGuard.verifyOwner(owner, otherStudent, "subject"))
                .isInstanceOf(StudyBloomException.class)
                .hasMessageContaining("subject");
    }
}
