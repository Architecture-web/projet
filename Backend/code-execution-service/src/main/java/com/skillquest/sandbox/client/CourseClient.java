package com.skillquest.sandbox.client;

import com.skillquest.sandbox.dto.ExerciseInfo;
import com.skillquest.sandbox.exception.CourseServiceUnavailableException;
import com.skillquest.sandbox.exception.ResourceNotFoundException;
import feign.FeignException;
import org.springframework.stereotype.Component;

/**
 * Facade autour du client OpenFeign : traduit les erreurs HTTP du Course Service
 * en erreurs metier de la Sandbox.
 *  - 404 du Course Service -> l'exercice n'est rattache a aucune lecon (404 pour l'appelant)
 *  - service arrete, 5xx -> 503 Service Unavailable
 */
@Component
public class CourseClient {

    private final CourseFeignClient feign;

    public CourseClient(CourseFeignClient feign) {
        this.feign = feign;
    }

    public ExerciseInfo getExercise(String exerciseId) {
        try {
            ExerciseInfo info = feign.getExercise(exerciseId);
            if (info == null) {
                throw new CourseServiceUnavailableException("Reponse vide du Course Service");
            }
            return info;
        } catch (FeignException.NotFound e) {
            throw new ResourceNotFoundException("L'exercice '" + exerciseId
                    + "' n'est rattache a aucune lecon d'un cours");
        } catch (FeignException e) {
            throw new CourseServiceUnavailableException(
                    "Le Course Service est indisponible : impossible de verifier l'exercice (HTTP " + e.status() + ")");
        }
    }
}
