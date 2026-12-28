package com.skillquest.mentorship.repository;

import com.skillquest.mentorship.domain.ProcessedEvent;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, String> {
}
