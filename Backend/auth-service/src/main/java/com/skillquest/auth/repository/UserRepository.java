package com.skillquest.auth.repository;

import com.skillquest.auth.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, UUID>, JpaSpecificationExecutor<User> {
    Optional<User> findByEmail(String email);
    boolean existsByEmail(String email);

    List<User> findTop50ByProfileSyncedFalseOrRegistrationPublishedFalseOrderByCreatedAtAsc();

    @Modifying
    @Transactional
    @Query("UPDATE User u SET u.profileSynced = true WHERE u.id = :id")
    void markProfileSynced(@Param("id") UUID id);

    @Modifying
    @Transactional
    @Query("UPDATE User u SET u.registrationPublished = true WHERE u.id = :id")
    void markRegistrationPublished(@Param("id") UUID id);
}
