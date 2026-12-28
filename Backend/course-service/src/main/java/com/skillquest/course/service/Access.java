package com.skillquest.course.service;

import com.skillquest.course.exception.ForbiddenException;
import com.skillquest.course.exception.UnauthorizedException;
import com.skillquest.course.domain.Course;

/**
 * Regles d'acces communes, a partir du JWT de auth-service (sub, roles). Utilisees par CourseService et ProgressService.
 */
public final class Access {

    private Access() {
    }

    public static boolean isStaff(String role) {
        return "INSTRUCTOR".equalsIgnoreCase(role) || "ADMIN".equalsIgnoreCase(role);
    }

    public static boolean isAdmin(String role) {
        return "ADMIN".equalsIgnoreCase(role);
    }

    /** L'auteur du cours ou un administrateur. */
    public static boolean canManage(Course course, String userId, String role) {
        return isAdmin(role) || (userId != null && userId.equals(course.getInstructorId()));
    }

    public static void requireUser(String userId) {
        if (userId == null || userId.isBlank()) {
            throw new UnauthorizedException("Utilisateur non authentifie : jeton JWT manquant");
        }
    }

    /** Seuls INSTRUCTOR et ADMIN peuvent modifier le catalogue. */
    public static void requireInstructor(String userId, String role) {
        requireUser(userId);
        if (!isStaff(role)) {
            throw new ForbiddenException("Seul un instructeur ou un administrateur peut modifier le catalogue");
        }
    }

    /** Un instructeur ne modifie que SES cours ; l'ADMIN peut tout modifier. */
    public static void requireOwner(Course course, String userId, String role) {
        if (!canManage(course, userId, role)) {
            throw new ForbiddenException("Vous n'etes pas l'auteur de ce cours");
        }
    }
}
