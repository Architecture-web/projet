package com.skillquest.course.repository;

import com.skillquest.course.domain.Course;
import org.springframework.data.mongodb.repository.MongoRepository;

/**
 * Spring Data genere l'implementation : save, findById, findAll, deleteById...
 * Les methodes ci-dessous sont des "requetes derivees" du nom de la methode.
 */
public interface CourseRepository extends MongoRepository<Course, String> {

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, String id);
}
