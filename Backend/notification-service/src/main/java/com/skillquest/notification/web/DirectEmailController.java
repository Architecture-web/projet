package com.skillquest.notification.web;

import java.util.Map;

import com.skillquest.notification.dto.DirectEmailRequest;
import com.skillquest.notification.email.EmailService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Réservé aux autres microservices (en-tête X-Internal-Key, voir SecurityConfig) : e-mails sensibles. */
@RestController
@RequestMapping("/api/notifications")
public class DirectEmailController {

    private final EmailService emailService;

    public DirectEmailController(EmailService emailService) {
        this.emailService = emailService;
    }

    @PostMapping("/direct-email")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void directEmail(@Valid @RequestBody DirectEmailRequest request) {
        emailService.sendDirect(request.to(), request.subject(), request.body());
    }

    /** Le SMTP est indisponible : le demandeur peut réessayer plus tard. */
    @ExceptionHandler(MailException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public Map<String, String> mailUnavailable(MailException ex) {
        return Map.of("error", "Envoi de l'e-mail impossible pour le moment, réessayez plus tard");
    }
}
