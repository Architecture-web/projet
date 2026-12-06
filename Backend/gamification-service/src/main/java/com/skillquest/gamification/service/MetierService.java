package com.skillquest.gamification.service;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import com.skillquest.gamification.domain.Metier;
import com.skillquest.gamification.domain.MetierLevel;
import com.skillquest.gamification.dto.MetierDtos.MetierUpsert;
import com.skillquest.gamification.dto.MetierDtos.MetierView;
import com.skillquest.gamification.exception.ResourceNotFoundException;
import com.skillquest.gamification.repository.MetierRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Catalogue des métiers (débutant et avancé). Lecture publique, écriture réservée à l'administrateur. */
@Service
public class MetierService {

    private final MetierRepository repository;

    public MetierService(MetierRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<MetierView> list(MetierLevel level) {
        // Tri en Java : l'ordre des niveaux suit l'ordre de l'enum (débutant avant avancé), pas l'ordre alphabétique SQL.
        return repository.findAll().stream()
                .filter(m -> level == null || m.getLevel() == level)
                .sorted(Comparator.comparing(Metier::getLevel)
                        .thenComparingInt(Metier::getRequiredXP)
                        .thenComparing(Metier::getTitle))
                .map(MetierService::toView)
                .toList();
    }

    @Transactional
    public MetierView create(MetierUpsert request) {
        Metier metier = new Metier(request.title().trim(), trimmed(request.description()), request.level(),
                xp(request), courses(request));
        return toView(repository.save(metier));
    }

    @Transactional
    public MetierView update(UUID id, MetierUpsert request) {
        Metier metier = require(id);
        metier.update(request.title().trim(), trimmed(request.description()), request.level(), xp(request),
                courses(request));
        return toView(repository.save(metier));
    }

    @Transactional
    public void delete(UUID id) {
        repository.delete(require(id));
    }

    private Metier require(UUID id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Metier " + id + " not found"));
    }

    private static int xp(MetierUpsert request) {
        return request.requiredXP() == null ? 0 : request.requiredXP();
    }

    private static List<String> courses(MetierUpsert request) {
        return request.courseIds() == null ? List.of() : request.courseIds().stream().map(String::trim).toList();
    }

    private static String trimmed(String value) {
        return value == null ? null : value.trim();
    }

    static MetierView toView(Metier m) {
        return new MetierView(m.getId(), m.getTitle(), m.getDescription(), m.getLevel(), m.getRequiredXP(),
                List.copyOf(m.getCourseIds()));
    }
}
