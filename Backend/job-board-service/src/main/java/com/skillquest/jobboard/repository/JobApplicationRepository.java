package com.skillquest.jobboard.repository;

import java.util.List;

import com.skillquest.jobboard.domain.JobApplication;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface JobApplicationRepository extends MongoRepository<JobApplication, String> {

    boolean existsByJobPostingIdAndCandidateId(String jobPostingId, String candidateId);

    List<JobApplication> findByJobPostingIdOrderByMatchingScoreDesc(String jobPostingId);

    /** Candidatures reçues sur un ensemble d'offres (statistiques d'un recruteur). */
    List<JobApplication> findByJobPostingIdIn(java.util.Collection<String> jobPostingIds);

    /** Candidatures d'un candidat, les plus récentes d'abord. */
    List<JobApplication> findByCandidateIdOrderByAppliedAtDesc(String candidateId);
}
