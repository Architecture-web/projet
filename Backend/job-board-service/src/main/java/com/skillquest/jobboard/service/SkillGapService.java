package com.skillquest.jobboard.service;

import java.util.ArrayList;
import java.util.List;

import com.skillquest.jobboard.client.CourseClient;
import com.skillquest.jobboard.client.CourseClient.CourseSummary;
import com.skillquest.jobboard.config.CourseServiceProperties;
import com.skillquest.jobboard.domain.CandidateMatchingProfile;
import com.skillquest.jobboard.domain.JobPosting;
import com.skillquest.jobboard.dto.Dtos.CourseSuggestion;
import com.skillquest.jobboard.dto.Dtos.MissingSkill;
import com.skillquest.jobboard.dto.Dtos.SkillGapResponse;
import com.skillquest.jobboard.exception.CourseServiceUnavailableException;
import com.skillquest.jobboard.exception.ResourceNotFoundException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * « Que me manque-t-il pour cette offre ? » : compare les compétences demandées avec celles que l'étudiant a
 * validées (profil certifié de gamification-service) puis, pour chaque compétence manquante, demande à
 * course-service les cours qui l'enseignent. Si course-service ne répond pas, l'écart de compétences est quand
 * même renvoyé, sans suggestion de cours.
 */
@Service
public class SkillGapService {

    private static final Logger log = LoggerFactory.getLogger(SkillGapService.class);

    private final JobService jobService;
    private final ProfileService profiles;
    private final CourseClient courseClient;
    private final CourseServiceProperties props;

    public SkillGapService(JobService jobService, ProfileService profiles, CourseClient courseClient,
                           CourseServiceProperties props) {
        this.jobService = jobService;
        this.profiles = profiles;
        this.courseClient = courseClient;
        this.props = props;
    }

    public SkillGapResponse analyse(String jobId, String candidateId) {
        JobPosting job = jobService.getEntity(jobId);
        if (!job.isPublished()) {
            throw new ResourceNotFoundException("Offre introuvable : " + jobId);
        }
        CandidateMatchingProfile profile = profiles.fetchWithFallback(candidateId);

        boolean coursesAvailable = true;
        int skillsAsked = 0;
        List<MissingSkill> missing = new ArrayList<>();
        for (String skill : profile.missingSkills(job)) {
            List<CourseSuggestion> courses = List.of();
            // Dès que course-service échoue, on n'insiste pas pour les compétences suivantes (évite d'attendre
            // le délai d'expiration à chaque compétence).
            if (coursesAvailable && skillsAsked < props.maxSkills()) {
                skillsAsked++;
                try {
                    courses = courseClient.findByTag(skill, props.coursesPerSkill()).stream()
                            .map(SkillGapService::toSuggestion)
                            .toList();
                } catch (CourseServiceUnavailableException ex) {
                    log.warn("Suggestions de cours indisponibles pour l'offre {} : {}", jobId, ex.getMessage());
                    coursesAvailable = false;
                }
            }
            missing.add(new MissingSkill(skill, courses));
        }

        int requiredXP = job.getMinimumRequiredXP() == null ? 0 : job.getMinimumRequiredXP();
        return new SkillGapResponse(job.getId(), job.getJobTitle(), profile.calculateMatch(job),
                profile.getTotalXP(), requiredXP, profile.meetsMinimumXP(job), profile.matchedSkills(job),
                missing, coursesAvailable);
    }

    private static CourseSuggestion toSuggestion(CourseSummary course) {
        return new CourseSuggestion(course.id(), course.title(), course.difficulty(), course.modulesCount(),
                course.totalDurationMinutes(), course.tags() == null ? List.of() : course.tags());
    }
}
