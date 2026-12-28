package com.skillquest.course.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Test unitaire simple : ne demande ni MongoDB ni Eureka. Lancer avec : mvn test */
class SlugifyTest {

    @Test
    void retireAccentsEspacesEtPonctuation() {
        assertEquals("java-pour-debutants", CourseService.slugify("Java pour Débutants !"));
    }

    @Test
    void pasDeTiretAuDebutNiALaFin() {
        assertEquals("spring-boot-3", CourseService.slugify("  --Spring Boot 3--  "));
    }

    @Test
    void titreSansLettreDonneUnSlugParDefaut() {
        assertTrue(CourseService.slugify("!!!").startsWith("cours-"));
    }
}
