package com.skillquest.community.repository;

import java.util.List;

import com.skillquest.community.domain.ThreadComment;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface ThreadCommentRepository extends MongoRepository<ThreadComment, String> {

    List<ThreadComment> findByThreadIdOrderByCreatedAtAsc(String threadId);

    List<ThreadComment> findAllByOrderByCreatedAtDesc();

    void deleteByThreadId(String threadId);
}
