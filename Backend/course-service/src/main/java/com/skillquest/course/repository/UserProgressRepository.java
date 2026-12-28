package com.skillquest.course.repository;

import com.skillquest.course.domain.UserProgress;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface UserProgressRepository extends MongoRepository<UserProgress, String> {

    Optional<UserProgress> findByUserIdAndCourseId(String userId, String courseId);

    boolean existsByUserIdAndCourseId(String userId, String courseId);

    List<UserProgress> findByUserIdOrderByLastActivityAtDesc(String userId);

    List<UserProgress> findByCourseId(String courseId);

    void deleteByCourseId(String courseId);
}
