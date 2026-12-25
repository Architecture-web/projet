package com.skillquest.gamification.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import java.util.List;
import java.util.UUID;

import com.skillquest.gamification.dto.ApiDtos.BadgeResponse;
import com.skillquest.gamification.dto.BadgeStatDtos.BadgeStatView;
import com.skillquest.gamification.dto.QuizStatDtos.QuizStatView;
import com.skillquest.gamification.dto.ApiDtos.ProfileResponse;
import com.skillquest.gamification.dto.MetierDtos.MetierUpsert;
import com.skillquest.gamification.dto.MetierDtos.MetierView;
import com.skillquest.gamification.dto.QuizDtos.AdminCertificateView;
import com.skillquest.gamification.dto.QuizDtos.AdminPlayerView;
import com.skillquest.gamification.dto.QuizDtos.AdminQuizView;
import com.skillquest.gamification.dto.QuizDtos.BadgeUpsert;
import com.skillquest.gamification.dto.QuizDtos.QuizUpsert;
import com.skillquest.gamification.dto.QuizDtos.XpAdjustRequest;
import com.skillquest.gamification.service.AdminService;
import com.skillquest.gamification.service.BadgeStatsService;
import com.skillquest.gamification.service.QuizStatsService;
import com.skillquest.gamification.service.MetierService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** API du dashboard administrateur. Reservee au role ROLE_ADMIN (voir SecurityConfig). */
@Tag(name = "Administration", description = "CRUD quiz et badges, certificats, joueurs et XP : ROLE_ADMIN uniquement")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({@ApiResponse(responseCode = "401", description = "Jeton absent, invalide ou expire"), @ApiResponse(responseCode = "403", description = "Role ROLE_ADMIN requis")})
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService adminService;
    private final MetierService metierService;
    private final BadgeStatsService badgeStats;
    private final QuizStatsService quizStats;

    public AdminController(AdminService adminService, MetierService metierService, BadgeStatsService badgeStats,
                           QuizStatsService quizStats) {
        this.adminService = adminService;
        this.metierService = metierService;
        this.badgeStats = badgeStats;
        this.quizStats = quizStats;
    }

    // ---- statistiques des badges

    @Operation(summary = "Statistiques des badges : les plus débloqués d'abord, part des joueurs et rareté")
    @GetMapping("/badges/stats")
    public List<BadgeStatView> badgeStats() {
        return badgeStats.stats();
    }

    // ---- métiers (débutant et avancé)

    @GetMapping("/metiers")
    public List<MetierView> listMetiers() {
        return metierService.list(null);
    }

    @PostMapping("/metiers")
    @ResponseStatus(HttpStatus.CREATED)
    public MetierView createMetier(@Valid @RequestBody MetierUpsert request) {
        return metierService.create(request);
    }

    @PutMapping("/metiers/{id}")
    public MetierView updateMetier(@PathVariable UUID id, @Valid @RequestBody MetierUpsert request) {
        return metierService.update(id, request);
    }

    @DeleteMapping("/metiers/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMetier(@PathVariable UUID id) {
        metierService.delete(id);
    }

    // ---- quiz

    @GetMapping("/quizzes")
    public List<AdminQuizView> listQuizzes() {
        return adminService.listQuizzes();
    }

    @Operation(summary = "Statistiques des quiz : participants, moyenne, taux de réussite et répartition des scores")
    @GetMapping("/quizzes/stats")
    public List<QuizStatView> quizStats() {
        return quizStats.stats();
    }

    @GetMapping("/quizzes/{id}")
    public AdminQuizView getQuiz(@PathVariable UUID id) {
        return adminService.getQuiz(id);
    }

    @Operation(summary = "Cree un quiz : chaque question doit avoir exactement une bonne reponse")
    @ApiResponses({@ApiResponse(responseCode = "201", description = "Quiz cree"), @ApiResponse(responseCode = "400", description = "Donnees invalides")})
    @PostMapping("/quizzes")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminQuizView createQuiz(@Valid @RequestBody QuizUpsert request) {
        return adminService.createQuiz(request);
    }

    @PutMapping("/quizzes/{id}")
    public AdminQuizView updateQuiz(@PathVariable UUID id, @Valid @RequestBody QuizUpsert request) {
        return adminService.updateQuiz(id, request);
    }

    @DeleteMapping("/quizzes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteQuiz(@PathVariable UUID id) {
        adminService.deleteQuiz(id);
    }

    // ---- badges

    @PostMapping("/badges")
    @ResponseStatus(HttpStatus.CREATED)
    public BadgeResponse createBadge(@Valid @RequestBody BadgeUpsert request) {
        return adminService.createBadge(request);
    }

    @PutMapping("/badges/{id}")
    public BadgeResponse updateBadge(@PathVariable Long id, @Valid @RequestBody BadgeUpsert request) {
        return adminService.updateBadge(id, request);
    }

    @Operation(summary = "Supprime un badge (le retire aussi aux joueurs) ; COURSE_GRADUATE est protege")
    @ApiResponses({@ApiResponse(responseCode = "204", description = "Badge supprime"), @ApiResponse(responseCode = "400", description = "Badge systeme"), @ApiResponse(responseCode = "404", description = "Badge inconnu")})
    @DeleteMapping("/badges/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteBadge(@PathVariable Long id) {
        adminService.deleteBadge(id);
    }

    // ---- certificats

    @GetMapping("/certificates")
    public List<AdminCertificateView> listCertificates() {
        return adminService.listCertificates();
    }

    @Operation(summary = "Revoque un certificat : invalide a la verification publique, jamais re-emis")
    @PostMapping("/certificates/{id}/revoke")
    public AdminCertificateView revokeCertificate(@PathVariable UUID id) {
        return adminService.revokeCertificate(id);
    }

    // ---- joueurs et XP

    @GetMapping("/players")
    public List<AdminPlayerView> listPlayers(@RequestParam(defaultValue = "100") int limit) {
        return adminService.listPlayers(limit);
    }

    @Operation(summary = "Ajuste l'XP d'un joueur (positif ou negatif, jamais sous 0)")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Profil mis a jour"), @ApiResponse(responseCode = "400", description = "amount nul"), @ApiResponse(responseCode = "404", description = "Joueur inconnu")})
    @PostMapping("/players/{userId}/xp")
    public ProfileResponse adjustXP(@PathVariable UUID userId, @Valid @RequestBody XpAdjustRequest request) {
        return adminService.adjustXP(userId, request.amount());
    }
}
