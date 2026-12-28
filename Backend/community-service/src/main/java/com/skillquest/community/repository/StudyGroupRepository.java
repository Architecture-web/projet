package com.skillquest.community.repository;

import java.util.List;

import com.skillquest.community.domain.StudyGroup;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface StudyGroupRepository extends MongoRepository<StudyGroup, String> {

    List<StudyGroup> findByMemberIdsContaining(String userId);

    List<StudyGroup> findByTopicTagIgnoreCaseOrderByCreatedAtDesc(String topicTag);

    List<StudyGroup> findAllByOrderByCreatedAtDesc();
}
