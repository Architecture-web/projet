package com.skillquest.notification.messaging;

import com.skillquest.notification.service.NotificationService;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** Reçoit les nouveaux comptes et envoie le message de bienvenue. Un message en échec part en file d'erreurs. */
@Component
public class UserRegisteredListener {

    private final NotificationService notifications;

    public UserRegisteredListener(NotificationService notifications) {
        this.notifications = notifications;
    }

    @RabbitListener(queues = "${notification.messaging.user-registered-queue}")
    public void onUserRegistered(UserRegisteredEvent event) {
        notifications.onUserRegistered(event);
    }
}
