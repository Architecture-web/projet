package com.skillquest.jobboard.web;

import java.time.Instant;
import java.util.stream.Collectors;

import com.skillquest.jobboard.exception.BadRequestException;
import com.skillquest.jobboard.exception.ConflictException;
import com.skillquest.jobboard.exception.EligibilityNotMetException;
import com.skillquest.jobboard.exception.ForbiddenException;
import com.skillquest.jobboard.exception.GamificationUnavailableException;
import com.skillquest.jobboard.exception.ResourceNotFoundException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Traduit les erreurs métier en réponses JSON {@code {timestamp, status, error, message}}. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    public record ErrorResponse(Instant timestamp, int status, String error, String message) {
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    ResponseEntity<ErrorResponse> notFound(ResourceNotFoundException ex) {
        return build(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(ConflictException.class)
    ResponseEntity<ErrorResponse> conflict(ConflictException ex) {
        return build(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(ForbiddenException.class)
    ResponseEntity<ErrorResponse> forbidden(ForbiddenException ex) {
        return build(HttpStatus.FORBIDDEN, ex.getMessage());
    }

    @ExceptionHandler(EligibilityNotMetException.class)
    ResponseEntity<ErrorResponse> notEligible(EligibilityNotMetException ex) {
        return build(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
    }

    @ExceptionHandler(BadRequestException.class)
    ResponseEntity<ErrorResponse> badRequest(BadRequestException ex) {
        return build(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(GamificationUnavailableException.class)
    ResponseEntity<ErrorResponse> gamificationDown(GamificationUnavailableException ex) {
        log.warn("gamification-service indisponible : {}", ex.getMessage());
        return build(HttpStatus.SERVICE_UNAVAILABLE,
                "Vérification du profil impossible pour le moment (gamification-service injoignable), réessayez plus tard");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorResponse> invalidBody(MethodArgumentNotValidException ex) {
        String details = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + " : " + error.getDefaultMessage())
                .collect(Collectors.joining(", "));
        return build(HttpStatus.BAD_REQUEST, details);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ErrorResponse> unreadableBody(HttpMessageNotReadableException ex) {
        return build(HttpStatus.BAD_REQUEST, "Corps de requête JSON invalide");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ErrorResponse> wrongType(MethodArgumentTypeMismatchException ex) {
        return build(HttpStatus.BAD_REQUEST, "Valeur invalide pour le paramètre '" + ex.getName() + "'");
    }

    /** MongoDB injoignable ou trop lente : 503 plutôt qu'une erreur interne opaque. */
    @ExceptionHandler(DataAccessResourceFailureException.class)
    ResponseEntity<ErrorResponse> databaseDown(DataAccessResourceFailureException ex) {
        log.error("Base de données indisponible : {}", ex.getMessage());
        return build(HttpStatus.SERVICE_UNAVAILABLE, "La base de données est momentanément indisponible, réessayez plus tard");
    }

    /** Filet de sécurité : toute erreur imprévue est journalisée et renvoyée en JSON, sans détail technique. */
    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorResponse> unexpected(Exception ex) throws Exception {
        // Les erreurs d'accès et de routage gérées par Spring Security / MVC gardent leur traitement habituel.
        // (erreurs de requête HTTP : ServletException, ou réponses d'erreur déjà typées)
        if (ex instanceof org.springframework.security.access.AccessDeniedException
                || ex instanceof jakarta.servlet.ServletException
                || ex instanceof org.springframework.web.ErrorResponse) {
            throw ex;
        }
        log.error("Erreur interne non prévue", ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur interne du serveur");
    }

    private ResponseEntity<ErrorResponse> build(HttpStatus status, String message) {
        return ResponseEntity.status(status)
                .body(new ErrorResponse(Instant.now(), status.value(), status.getReasonPhrase(), message));
    }
}
