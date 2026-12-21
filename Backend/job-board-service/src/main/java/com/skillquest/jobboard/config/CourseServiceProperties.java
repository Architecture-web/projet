package com.skillquest.jobboard.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * course-service (Course Content, port 8082) : sert à proposer des cours pour les compétences qu'il manque
 * à un étudiant. {@code maxSkills} limite le nombre de compétences interrogées pour une même offre et
 * {@code coursesPerSkill} le nombre de cours proposés pour chacune.
 */
@ConfigurationProperties(prefix = "jobboard.course")
public record CourseServiceProperties(String baseUrl, Duration connectTimeout, Duration readTimeout,
                                      int maxSkills, int coursesPerSkill) {
}
