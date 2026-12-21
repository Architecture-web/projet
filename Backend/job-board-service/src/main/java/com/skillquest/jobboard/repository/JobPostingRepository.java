package com.skillquest.jobboard.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import com.skillquest.jobboard.domain.JobPosting;
import com.skillquest.jobboard.domain.ModerationStatus;

import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface JobPostingRepository extends MongoRepository<JobPosting, String> {

    /** Nombre d'offres dont la décision n'est pas l'une de celles données (les offres sans décision comptent). */
    long countByModerationNotIn(Collection<ModerationStatus> excluded);

    /** Nombre d'offres actuellement ouvertes sur la plateforme. */
    long countByOpenTrue();

    /** Toutes les offres d'un recruteur (ouvertes ou fermées), les plus récentes d'abord. */
    List<JobPosting> findByRecruiterIdOrderByPostedAtDesc(String recruiterId);

    /** Offres encore ouvertes dont la date limite est strictement avant la date donnée (à fermer). */
    List<JobPosting> findByOpenTrueAndApplicationDeadlineBefore(LocalDate date);

    /** Offres dont le lieu n'a pas (encore) pu être placé sur la carte. */
    List<JobPosting> findByLatitudeIsNull();

    /** Offres ouvertes accessibles avec une XP donnée, les plus récentes d'abord. */
    List<JobPosting> findByOpenTrueAndMinimumRequiredXPLessThanEqualOrderByPostedAtDesc(
            int maxMinimumXP, Pageable pageable);
}
