package com.skillquest.gamification.web;

import java.util.List;

import com.skillquest.gamification.domain.MetierLevel;
import com.skillquest.gamification.dto.MetierDtos.MetierView;
import com.skillquest.gamification.service.MetierService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Consultation publique des métiers (débutant et avancé). */
@Tag(name = "Métiers", description = "Parcours métiers débutant et avancé")
@RestController
@RequestMapping("/api/gamification/metiers")
public class MetierController {

    private final MetierService metierService;

    public MetierController(MetierService metierService) {
        this.metierService = metierService;
    }

    @Operation(summary = "Liste les métiers, filtrables par niveau (DEBUTANT ou AVANCE)")
    @GetMapping
    public List<MetierView> list(@RequestParam(required = false) MetierLevel level) {
        return metierService.list(level);
    }
}
