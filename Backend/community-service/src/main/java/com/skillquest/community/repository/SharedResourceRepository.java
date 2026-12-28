package com.skillquest.community.repository;

import java.util.List;

import com.skillquest.community.domain.SharedResource;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface SharedResourceRepository extends MongoRepository<SharedResource, String> {

    List<SharedResource> findByGroupIdOrderByCreatedAtDesc(String groupId);

    List<SharedResource> findAllByOrderByCreatedAtDesc();

    void deleteByGroupId(String groupId);
}
