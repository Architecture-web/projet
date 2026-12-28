package com.skillquest.community.repository;

import java.util.List;

import com.skillquest.community.domain.ForumThread;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface ForumThreadRepository extends MongoRepository<ForumThread, String> {

    List<ForumThread> findByTargetIdOrderByCreatedAtDesc(String targetId);

    List<ForumThread> findByTagsContainingIgnoreCaseOrderByCreatedAtDesc(String tag);

    List<ForumThread> findAllByOrderByCreatedAtDesc();
}
