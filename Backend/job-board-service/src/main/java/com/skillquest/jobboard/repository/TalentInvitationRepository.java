package com.skillquest.jobboard.repository;

import java.util.List;

import com.skillquest.jobboard.domain.TalentInvitation;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface TalentInvitationRepository extends MongoRepository<TalentInvitation, String> {

    /** Étudiants déjà invités à postuler à une offre. */
    List<TalentInvitation> findByJobId(String jobId);
}
