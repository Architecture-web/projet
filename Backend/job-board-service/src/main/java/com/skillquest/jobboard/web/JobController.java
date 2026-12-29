package com.skillquest.jobboard.web;

import java.util.List;

import com.skillquest.jobboard.domain.ContractType;
import com.skillquest.jobboard.domain.ModerationStatus;
import com.skillquest.jobboard.domain.WorkMode;
import com.skillquest.jobboard.dto.Dtos.ApplicationResponse;
import com.skillquest.jobboard.dto.Dtos.ApplyResponse;
import com.skillquest.jobboard.dto.Dtos.CreateJobRequest;
import com.skillquest.jobboard.dto.Dtos.InvitationResponse;
import com.skillquest.jobboard.dto.Dtos.JobCreatedResponse;
import com.skillquest.jobboard.dto.Dtos.JobResponse;
import com.skillquest.jobboard.dto.Dtos.MatchedJobResponse;
import com.skillquest.jobboard.dto.Dtos.MyApplicationResponse;
import com.skillquest.jobboard.dto.Dtos.PageResponse;
import com.skillquest.jobboard.dto.Dtos.PlatformStatsResponse;
import com.skillquest.jobboard.dto.Dtos.RecruiterStatsResponse;
import com.skillquest.jobboard.dto.Dtos.RejectJobRequest;
import com.skillquest.jobboard.dto.Dtos.SkillGapResponse;
import com.skillquest.jobboard.dto.Dtos.TalentPoolResponse;
import com.skillquest.jobboard.dto.Dtos.UpdateStatusRequest;
import com.skillquest.jobboard.service.ApplicationService;
import com.skillquest.jobboard.service.JobService;
import com.skillquest.jobboard.service.PlatformStatsService;
import com.skillquest.jobboard.service.SkillGapService;
import com.skillquest.jobboard.service.TalentPoolService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Jobs", description = "Offres d'emploi, recommandations et candidatures")
@RestController
@RequestMapping("/api/jobs")
public class JobController {

    private final JobService jobService;
    private final ApplicationService applicationService;
    private final PlatformStatsService platformStatsService;
    private final SkillGapService skillGapService;
    private final TalentPoolService talentPoolService;

    public JobController(JobService jobService, ApplicationService applicationService,
                         PlatformStatsService platformStatsService, SkillGapService skillGapService,
                         TalentPoolService talentPoolService) {
        this.talentPoolService = talentPoolService;
        this.jobService = jobService;
        this.applicationService = applicationService;
        this.platformStatsService = platformStatsService;
        this.skillGapService = skillGapService;
    }

    @Operation(summary = "Dépôt d'une offre : en attente de validation pour un recruteur, publiée pour un admin")
    @PostMapping
    public ResponseEntity<JobCreatedResponse> create(@Valid @RequestBody CreateJobRequest request,
                                                     Authentication authentication) {
        JobCreatedResponse created = jobService.create(subject(authentication), isAdmin(authentication), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @Operation(summary = "Recherche paginée des offres tech (texte, compétence, ville, contrat, mode de travail)")
    @GetMapping
    public PageResponse<JobResponse> search(@RequestParam(required = false) String q,
                                            @RequestParam(required = false) String skill,
                                            @RequestParam(required = false) String location,
                                            @RequestParam(required = false) ContractType contractType,
                                            @RequestParam(required = false) WorkMode workMode,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "20") int size) {
        return jobService.search(q, skill, location, contractType, workMode, page, size);
    }

    @Operation(summary = "Offres recommandées selon les badges et l'XP de l'élève connecté")
    @GetMapping("/matched")
    public List<MatchedJobResponse> matched(Authentication authentication) {
        return jobService.matchedFor(subject(authentication));
    }

    @Operation(summary = "Mes offres (ouvertes et fermées), pour le recruteur connecté")
    @GetMapping("/mine")
    public List<JobResponse> mine(Authentication authentication) {
        return jobService.listMine(subject(authentication));
    }

    @Operation(summary = "Toutes les offres à gérer, filtrables par décision : PENDING, APPROVED, REJECTED (admin)")
    @GetMapping("/review")
    public List<JobResponse> review(@RequestParam(required = false) ModerationStatus status) {
        return jobService.listForReview(status);
    }

    @Operation(summary = "Accepter une offre : elle est publiée et les étudiants éligibles sont prévenus (admin)")
    @PatchMapping("/{id}/approve")
    public JobResponse approve(@PathVariable String id) {
        return jobService.approve(id);
    }

    @Operation(summary = "Refuser une offre en attente, avec un motif facultatif (admin)")
    @PatchMapping("/{id}/reject")
    public JobResponse reject(@PathVariable String id,
                              @Valid @RequestBody(required = false) RejectJobRequest request) {
        return jobService.reject(id, request == null ? null : request.reason());
    }

    @Operation(summary = "Statistiques de toute la plateforme : offres les plus recrutées, entreprises, compétences (admin)")
    @GetMapping("/stats/overview")
    public PlatformStatsResponse platformStats() {
        return platformStatsService.overview();
    }

    @Operation(summary = "Statistiques de mes propres offres (admin)")
    @GetMapping("/stats")
    public RecruiterStatsResponse stats(Authentication authentication) {
        return applicationService.statsFor(subject(authentication));
    }

    @Operation(summary = "Mes candidatures (étudiant), avec l'état de chacune")
    @GetMapping("/applications/mine")
    public List<MyApplicationResponse> myApplications(Authentication authentication) {
        return applicationService.listMine(subject(authentication));
    }

    @Operation(summary = "Retirer ma candidature (impossible une fois acceptée ou refusée)")
    @DeleteMapping("/applications/{applicationId}")
    public MyApplicationResponse withdraw(@PathVariable String applicationId, Authentication authentication) {
        return applicationService.withdraw(applicationId, subject(authentication));
    }

    @Operation(summary = "Modifier une offre (recruteur propriétaire : elle repasse en validation ; ou admin)")
    @PutMapping("/{id}")
    public JobResponse update(@PathVariable String id, @Valid @RequestBody CreateJobRequest request,
                              Authentication authentication) {
        return jobService.update(id, subject(authentication), isAdmin(authentication), request);
    }

    @Operation(summary = "Supprimer une offre avec ses candidatures (recruteur propriétaire ou admin)")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id, Authentication authentication) {
        jobService.delete(id, subject(authentication), isAdmin(authentication));
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Rouvrir une offre fermée (recruteur propriétaire ou admin)")
    @PatchMapping("/{id}/reopen")
    public JobResponse reopen(@PathVariable String id, Authentication authentication) {
        return jobService.reopen(id, subject(authentication), isAdmin(authentication));
    }

    @Operation(summary = "Détail d'une offre")
    @GetMapping("/{id}")
    public JobResponse get(@PathVariable String id, Authentication authentication) {
        // Route publique : authentication est null pour un visiteur anonyme
        if (authentication == null) {
            return jobService.get(id, null, false);
        }
        return jobService.get(id, subject(authentication), isAdmin(authentication));
    }

    @Operation(summary = "Compétences manquantes pour une offre, avec les cours proposés par course-service (étudiant)")
    @GetMapping("/{id}/skill-gap")
    public SkillGapResponse skillGap(@PathVariable String id, Authentication authentication) {
        return skillGapService.analyse(id, subject(authentication));
    }

    @Operation(summary = "Postuler avec vérification synchrone du profil auprès de gamification-service")
    @PostMapping("/{id}/apply")
    public ResponseEntity<ApplyResponse> apply(@PathVariable String id, Authentication authentication) {
        ApplyResponse response = applicationService.apply(id, subject(authentication));
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Operation(summary = "Fermer une offre (recruteur propriétaire ou admin)")
    @PatchMapping("/{id}/close")
    public JobResponse close(@PathVariable String id, Authentication authentication) {
        return jobService.close(id, subject(authentication), isAdmin(authentication));
    }

    @Operation(summary = "Candidatures reçues par une offre, les mieux notées d'abord (admin)")
    @GetMapping("/{id}/applications")
    public List<ApplicationResponse> applications(@PathVariable String id, Authentication authentication) {
        return applicationService.listForJob(id, subject(authentication), isAdmin(authentication));
    }

    @Operation(summary = "Vivier de talents : les meilleurs étudiants pour cette offre, classés par compatibilité (recruteur propriétaire ou admin)")
    @GetMapping("/{id}/talents")
    public TalentPoolResponse talents(@PathVariable String id, Authentication authentication) {
        return talentPoolService.findTalents(id, subject(authentication), isAdmin(authentication));
    }

    @Operation(summary = "Inviter un étudiant du vivier à postuler : il reçoit un e-mail (recruteur propriétaire ou admin)")
    @PostMapping("/{id}/talents/{candidateId}/invite")
    public InvitationResponse invite(@PathVariable String id, @PathVariable String candidateId,
                                     Authentication authentication) {
        return talentPoolService.invite(id, candidateId, subject(authentication), isAdmin(authentication));
    }

    @Operation(summary = "Changer le statut d'une candidature : UNDER_REVIEW, INTERVIEW, ACCEPTED, REJECTED (admin)")
    @PatchMapping("/{id}/applications/{applicationId}/status")
    public ApplicationResponse updateStatus(@PathVariable String id, @PathVariable String applicationId,
                                            @Valid @RequestBody UpdateStatusRequest request,
                                            Authentication authentication) {
        return applicationService.updateStatus(id, applicationId, request.status(), request.interviewAt(),
                request.interviewLocation(), subject(authentication), isAdmin(authentication));
    }

    /** Identifiant de l'utilisateur : champ {@code sub} du JWT émis par auth-service. */
    private static String subject(Authentication authentication) {
        return ((Jwt) authentication.getPrincipal()).getSubject();
    }

    private static boolean isAdmin(Authentication authentication) {
        return authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    }
}
