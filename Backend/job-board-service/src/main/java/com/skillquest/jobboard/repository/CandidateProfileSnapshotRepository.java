package com.skillquest.jobboard.repository;

import com.skillquest.jobboard.domain.CandidateProfileSnapshot;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface CandidateProfileSnapshotRepository extends MongoRepository<CandidateProfileSnapshot, String> {
}
