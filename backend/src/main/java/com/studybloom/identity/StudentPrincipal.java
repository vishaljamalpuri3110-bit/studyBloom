package com.studybloom.identity;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class StudentPrincipal implements UserDetails, OidcUser {

    private final UUID userId;
    private final String email;
    private final String passwordHash;
    private final boolean emailVerified;
    private final List<GrantedAuthority> authorities;
    private final transient OidcIdToken idToken;
    private final transient OidcUserInfo userInfo;
    private final Map<String, Object> attributes;

    public StudentPrincipal(User user) {
        this(user, null, null, Map.of("sub", user.getId().toString(), "email", user.getEmail()));
    }

    public StudentPrincipal(User user, OidcIdToken idToken, OidcUserInfo userInfo, Map<String, Object> attributes) {
        this.userId = user.getId();
        this.email = user.getEmail();
        this.passwordHash = user.getPasswordHash();
        this.emailVerified = user.isEmailVerified();
        this.authorities = List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole()));
        this.idToken = idToken;
        this.userInfo = userInfo;
        this.attributes = attributes;
    }

    public UUID getUserId() { return userId; }
    public String getEmail() { return email; }
    public boolean isEmailVerified() { return emailVerified; }

    @Override
    public Map<String, Object> getClaims() { return attributes; }

    @Override
    public OidcUserInfo getUserInfo() { return userInfo; }

    @Override
    public OidcIdToken getIdToken() { return idToken; }

    @Override
    public Map<String, Object> getAttributes() { return attributes; }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() { return authorities; }

    @Override
    public String getPassword() { return passwordHash; }

    @Override
    public String getUsername() { return email; }

    @Override
    public String getName() { return userId.toString(); }
}
