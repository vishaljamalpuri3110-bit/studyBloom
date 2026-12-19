package com.studybloom.identity;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AuthTokenRepository extends JpaRepository<AuthToken, UUID> {
    Optional<AuthToken> findByTokenHashAndTokenType(String tokenHash, AuthToken.TokenType tokenType);
    void deleteByUserIdAndTokenType(UUID userId, AuthToken.TokenType tokenType);
}
