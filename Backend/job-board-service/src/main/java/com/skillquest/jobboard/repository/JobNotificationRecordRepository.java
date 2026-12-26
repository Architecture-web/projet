package com.skillquest.jobboard.repository;

import com.skillquest.jobboard.domain.JobNotificationRecord;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface JobNotificationRecordRepository extends MongoRepository<JobNotificationRecord, String> {

    /** Nombre d'étudiants déjà notifiés pour une offre. */
    long countByJobId(String jobId);
}
