package com.skillquest.sandbox.service;

import com.skillquest.sandbox.dto.ExerciseInfo;
import com.skillquest.sandbox.exception.ForbiddenException;
import com.skillquest.sandbox.exception.ResourceNotFoundException;
import com.skillquest.sandbox.exception.UnauthorizedException;

/**
 * Regles d'acces, a partir du JWT de auth-service (sub, roles).
 * Memes regles que dans le Course Service.
 */
public final class AccessGuard {

    private AccessGuard() {
    }

    public static void requireUser(String userId) {
        if (userId == null || userId.isBlank()) {
            throw new UnauthorizedException("Utilisateur non authentifie : jeton JWT manquant");
        }
    }

    public static boolean isStaff(String role) {
        return "INSTRUCTOR".equalsIgnoreCase(role) || "ADMIN".equalsIgnoreCase(role);
    }

    public static void requireInstructor(String userId, String role) {
        requireUser(userId);
        if (!isStaff(role)) {
            throw new ForbiddenException("Seul un instructeur ou un administrateur peut gerer les cas de test");
        }
    }

    /**
     * Un apprenant ne peut executer / soumettre que si (reponse du Course Service) :
     *  - le cours est publie,
     *  - il est inscrit au cours,
     *  - la lecon de l'exercice est deverrouillee (lecon precedente terminee).
     * Un instructeur ou un admin peut toujours tester.
     */
    public static void requireExerciseAccess(ExerciseInfo info, String role) {
        if (isStaff(role)) {
            return;
        }
        if (!info.coursePublished()) {
            throw new ResourceNotFoundException("Exercice '" + info.exerciseId() + "' indisponible");
        }
        if (!info.enrolled()) {
            throw new ForbiddenException("Inscris-toi au cours « " + info.courseTitle()
                    + " » pour faire cet exercice");
        }
        if (info.locked()) {
            throw new ForbiddenException("Exercice verrouille : termine d'abord la lecon « "
                    + info.previousLessonTitle() + " »");
        }
    }

    /** Gerer les cas de test d'un exercice = etre l'auteur du cours ou admin. */
    public static void requireExerciseOwner(ExerciseInfo info, String userId, String role) {
        requireInstructor(userId, role);
        if (!"ADMIN".equalsIgnoreCase(role) && !userId.equals(info.instructorId())) {
            throw new ForbiddenException("Seul l'auteur du cours « " + info.courseTitle()
                    + " » peut gerer les tests de cet exercice");
        }
    }
}
