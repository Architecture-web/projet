package com.skillquest.jobboard.service;

import java.util.List;

import com.skillquest.jobboard.domain.JobPosting;
import com.skillquest.jobboard.repository.JobPostingRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Place les offres sur la carte : cherche les coordonnées de celles qui n'en ont pas encore (offre nouvelle,
 * lieu modifié, offre antérieure à cette fonction). Le travail se fait en arrière-plan : une panne du service de
 * géocodage ne ralentit ni ne bloque jamais le dépôt d'une offre, et les lieux introuvables sont retentés au
 * passage suivant. Un nombre maximum d'offres est traité par passage (le service externe limite le débit).
 */
@Component
public class JobGeocodingScheduler {

    private static final Logger log = LoggerFactory.getLogger(JobGeocodingScheduler.class);
    static final int MAX_PER_RUN = 25;

    private final JobPostingRepository jobs;
    private final GeocodingService geocoding;

    public JobGeocodingScheduler(JobPostingRepository jobs, GeocodingService geocoding) {
        this.jobs = jobs;
        this.geocoding = geocoding;
    }

    @Scheduled(initialDelayString = "${jobboard.geocoding.initial-delay:PT8S}",
            fixedDelayString = "${jobboard.geocoding.interval:PT2M}")
    public void geocodePendingJobs() {
        try {
            geocodePending();
        } catch (RuntimeException ex) {
            log.warn("[Carte] géocodage des offres impossible pour le moment : {}", ex.getMessage());
        }
    }

    /** Un passage ; renvoie le nombre d'offres placées sur la carte. */
    int geocodePending() {
        List<JobPosting> pending = jobs.findByLatitudeIsNull();
        int placed = 0;
        for (JobPosting job : pending.stream().limit(MAX_PER_RUN).toList()) {
            var found = geocoding.locate(job.getLocation());
            if (found.isPresent()) {
                job.setCoordinates(found.get().latitude(), found.get().longitude());
                jobs.save(job);
                placed++;
            }
        }
        if (placed > 0) {
            log.info("[Carte] {} offre(s) placée(s) sur la carte", placed);
        }
        return placed;
    }
}
