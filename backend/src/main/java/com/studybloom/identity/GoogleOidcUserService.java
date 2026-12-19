package com.studybloom.identity;

import com.studybloom.common.AuditService;
import com.studybloom.student.StudentProfile;
import com.studybloom.student.StudentProfileRepository;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GoogleOidcUserService extends OidcUserService {

    private final UserRepository userRepository;
    private final OAuthAccountRepository oauthAccountRepository;
    private final StudentProfileRepository profileRepository;
    private final AuditService auditService;

    public GoogleOidcUserService(
            UserRepository userRepository,
            OAuthAccountRepository oauthAccountRepository,
            StudentProfileRepository profileRepository,
            AuditService auditService
    ) {
        this.userRepository = userRepository;
        this.oauthAccountRepository = oauthAccountRepository;
        this.profileRepository = profileRepository;
        this.auditService = auditService;
    }

    @Override
    @Transactional
    public OidcUser loadUser(OidcUserRequest userRequest) throws OAuth2AuthenticationException {
        OidcUser oidcUser = super.loadUser(userRequest);
        String provider = userRequest.getClientRegistration().getRegistrationId();
        String subject = oidcUser.getSubject();
        String email = oidcUser.getEmail();
        Boolean emailVerified = oidcUser.getEmailVerified();

        if (email == null || email.isBlank() || !Boolean.TRUE.equals(emailVerified)) {
            throw new OAuth2AuthenticationException(
                    new OAuth2Error("unverified_email"),
                    "Google account email must be verified before signing in."
            );
        }

        String normalizedEmail = email.toLowerCase().trim();
        String displayName = oidcUser.getFullName() != null && !oidcUser.getFullName().isBlank()
                ? oidcUser.getFullName().trim()
                : normalizedEmail.split("@")[0];

        User user = oauthAccountRepository.findByProviderAndProviderUserId(provider, subject)
                .flatMap(linked -> userRepository.findById(linked.getUserId()))
                .orElseGet(() -> linkOrProvision(provider, subject, normalizedEmail, displayName));

        auditService.record(user.getId(), "OAUTH_LOGIN", "SUCCESS", "Google OIDC login");
        return new StudentPrincipal(user, oidcUser.getIdToken(), oidcUser.getUserInfo(), oidcUser.getAttributes());
    }

    private User linkOrProvision(String provider, String subject, String email, String displayName) {
        User existing = userRepository.findByEmailIgnoreCase(email).orElse(null);
        if (existing != null) {
            if (!existing.isEmailVerified()) {
                throw new OAuth2AuthenticationException(
                        new OAuth2Error("account_linking_blocked"),
                        "Verify your existing email/password account before linking Google sign-in."
                );
            }
            oauthAccountRepository.save(new OAuthAccount(existing.getId(), provider, subject, email));
            return existing;
        }

        User created = userRepository.save(new User(email, null, true));
        profileRepository.save(new StudentProfile(created.getId(), displayName));
        oauthAccountRepository.save(new OAuthAccount(created.getId(), provider, subject, email));
        return created;
    }
}
