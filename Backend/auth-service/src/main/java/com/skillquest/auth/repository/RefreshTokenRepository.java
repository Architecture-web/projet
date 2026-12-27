package com.skillquest.auth.repository;

import com.skillquest.auth.model.RefreshToken;
import com.skillquest.auth.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import jakarta.persistence.LockModeType;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {
    Optional<RefreshToken> findByToken(String token);

    /** Verrouille la ligne : deux renouvellements simultanés avec le même jeton sont traités l'un après l'autre. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT rt FROM RefreshToken rt WHERE rt.token = :token")
    Optional<RefreshToken> findByTokenForUpdate(@Param("token") String token);

    @Modifying
    @Query("UPDATE RefreshToken rt SET rt.isRevoked = true WHERE rt.user = :user AND rt.isRevoked = false")
    int revokeAllByUser(@Param("user") User user);

    /** Sessions dont le jeton d'accès est encore valable, renouvelées ou non. */
    List<RefreshToken> findByUserAndAccessExpiresAtAfter(User user, Instant now);

    @Modifying
    int deleteByUser(User user);
}
