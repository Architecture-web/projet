package com.skillquest.jobboard.service;

import java.time.Clock;
import java.time.LocalDate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Ferme toute seule une offre le lendemain de sa date limite : un passage quelques secondes après le démarrage
 * (rattrape les dates passées pendant que le service était arrêté), puis un passage à intervalle régulier
 * ({@code jobboard.expiration.interval}, 15 minutes par défaut).
 */
@Component
public class JobExpirationScheduler {

    private static final Logger log = LoggerFactory.getLogger(JobExpirationScheduler.class);

    private final JobService jobService;
    private final Clock clock;

    public JobExpirationScheduler(JobService jobService, Clock clock) {
        this.jobService = jobService;
        this.clock = clock;
    }

    @Scheduled(initialDelayString = "${jobboard.expiration.initial-delay:PT5S}",
            fixedDelayString = "${jobboard.expiration.interval:PT15M}")
    public void closeExpiredJobs() {
        try {
            int closed = jobService.closeExpiredJobs(LocalDate.now(clock));
            if (closed > 0) {
                log.info("[Date limite] {} offre(s) fermée(s) automatiquement", closed);
            }
        } catch (RuntimeException ex) {
            // Une base momentanément injoignable ne doit pas arrêter les passages suivants
            log.warn("[Date limite] fermeture automatique impossible pour le moment : {}", ex.getMessage());
        }
    }
}
