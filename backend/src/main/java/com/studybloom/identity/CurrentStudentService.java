package com.studybloom.identity;

import com.studybloom.common.StudyBloomException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class CurrentStudentService {

    public UUID requireUserId() {
        return requirePrincipal().getUserId();
    }

    public StudentPrincipal requirePrincipal() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof StudentPrincipal principal)) {
            throw StudyBloomException.unauthorized("Authentication required.");
        }
        return principal;
    }
}
