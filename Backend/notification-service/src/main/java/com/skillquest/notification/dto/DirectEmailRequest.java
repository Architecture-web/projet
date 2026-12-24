package com.skillquest.notification.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Corps de {@code POST /api/notifications/direct-email} : e-mail transactionnel envoyé immédiatement. */
public record DirectEmailRequest(
        @NotBlank @Email @Size(max = 254) String to,
        @NotBlank @Size(max = 200) String subject,
        @NotBlank @Size(max = 5000) String body) {
}
