package com.skillquest.sandbox.client;

import com.skillquest.sandbox.dto.ExerciseInfo;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Communication SYNCHRONE avec OpenFeign vers course-service, a l'adresse {@code COURSE_SERVICE_URL}
 * (comme les autres services du projet). Le JWT de l'utilisateur est transmis par FeignConfig.
 */
@FeignClient(name = "course-service", url = "${sandbox.course-service.base-url}")
public interface CourseFeignClient {

    @GetMapping("/api/courses/exercises/{exerciseId}")
    ExerciseInfo getExercise(@PathVariable("exerciseId") String exerciseId);
}
