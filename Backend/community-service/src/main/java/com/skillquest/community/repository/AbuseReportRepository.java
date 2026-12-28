package com.skillquest.community.repository;

import java.util.List;

import com.skillquest.community.domain.AbuseReport;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface AbuseReportRepository extends MongoRepository<AbuseReport, String> {

    List<AbuseReport> findAllByOrderByReportedAtDesc();
}
