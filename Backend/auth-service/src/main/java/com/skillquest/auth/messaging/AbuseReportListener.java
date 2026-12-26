package com.skillquest.auth.messaging;

import com.skillquest.auth.config.RabbitConfig;
import com.skillquest.auth.event.UserReportedAbuseEvent;
import com.skillquest.auth.service.AuthService;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** Consomme UserReportedAbuseEvent (émis par community-service). Un message incomplet part en file d'erreurs. */
@Component
public class AbuseReportListener {

    private final AuthService authService;

    public AbuseReportListener(AuthService authService) {
        this.authService = authService;
    }

    @RabbitListener(queues = RabbitConfig.ABUSE_QUEUE)
    public void onAbuseReported(UserReportedAbuseEvent event) {
        if (event.getTargetUserId() == null || event.getReporterId() == null || event.getReporterId().isBlank()
            || event.getReporterId().length() > 64) {
            throw new AmqpRejectAndDontRequeueException("UserReportedAbuseEvent sans targetUserId ou reporterId valide");
        }
        authService.handleUserReportedAbuse(event);
    }
}
