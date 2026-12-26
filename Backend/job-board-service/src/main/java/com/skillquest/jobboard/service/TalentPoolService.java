package com.skillquest.jobboard.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.skillquest.jobboard.client.AuthClient;
import com.skillquest.jobboard.client.AuthClient.UserSummary;
import com.skillquest.jobboard.client.GamificationClient;
import com.skillquest.jobboard.client.GamificationClient.LeaderboardEntry;
import com.skillquest.jobboard.config.JobBoardProperties;
import com.skillquest.jobboard.domain.CandidateMatchingProfile;
import com.skillquest.jobboard.domain.JobApplication;
import com.skillquest.jobboard.domain.JobPosting;
import com.skillquest.jobboard.domain.TalentInvitation;
import com.skillquest.jobboard.dto.Dtos.InvitationResponse;
import com.skillquest.jobboard.dto.Dtos.TalentPoolResponse;
import com.skillquest.jobboard.dto.Dtos.TalentResponse;
import com.skillquest.jobboard.exception.ConflictException;
import com.skillquest.jobboard.exception.GamificationUnavailableException;
import com.skillquest.jobboard.exception.ResourceNotFoundException;
import com.skillquest.jobboard.messaging.JobEventPublisher;
import com.skillquest.jobboard.messaging.JobTalentInvitedEvent;
import com.skillquest.jobboard.repository.JobApplicationRepository;
import com.skillquest.jobboard.repository.TalentInvitationRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * Vivier de talents d'une offre : les meilleurs étudiants du classement de gamification-service qui remplissent
 * ses règles de recrutement (XP minimum atteinte, au moins une compétence demandée validée), classés par score de
 * compatibilité. Appels synchrones : gamification-service (classement, XP, badges) puis auth-service (nom,
 * compte actif). Le recruteur peut inviter un étudiant à postuler ; l'invitation part par e-mail (RabbitMQ puis
 * notification-service), l'adresse de l'étudiant n'est jamais montrée au recruteur.
 */
@Service
public class TalentPoolService {

    private static final Logger log = LoggerFactory.getLogger(TalentPoolService.class);

    /** Nombre maximum d'étudiants proposés au recruteur. */
    static final int MAX_TALENTS = 20;

    private final JobService jobService;
    private final GamificationClient gamification;
    private final ProfileService profiles;
    private final AuthClient auth;
    private final JobApplicationRepository applications;
    private final TalentInvitationRepository invitations;
    private final JobEventPublisher publisher;
    private final JobBoardProperties props;

    public TalentPoolService(JobService jobService, GamificationClient gamification, ProfileService profiles,
                             AuthClient auth, JobApplicationRepository applications,
                             TalentInvitationRepository invitations, JobEventPublisher publisher,
                             JobBoardProperties props) {
        this.jobService = jobService;
        this.gamification = gamification;
        this.profiles = profiles;
        this.auth = auth;
        this.applications = applications;
        this.invitations = invitations;
        this.publisher = publisher;
        this.props = props;
    }

    /**
     * @throws GamificationUnavailableException si gamification-service ne répond pas (le vivier ne peut pas être
     *                                          construit sans classement)
     */
    public TalentPoolResponse findTalents(String jobId, String requesterId, boolean admin) {
        JobPosting job = jobService.getEntity(jobId);
        jobService.assertCanManage(job, requesterId, admin);
        if (!job.isPublished()) {
            throw new ConflictException("Le vivier n'est disponible que pour une offre acceptée");
        }

        List<LeaderboardEntry> board = gamification.getLeaderboard(props.notifications().leaderboardSize());
        List<Candidate> ranked = new ArrayList<>();
        for (LeaderboardEntry entry : board) {
            CandidateMatchingProfile profile;
            try {
                profile = profiles.fetchLive(entry.userId());
            } catch (GamificationUnavailableException ex) {
                log.warn("Vivier de l'offre {} : profil de {} illisible, étudiant ignoré", jobId, entry.userId());
                continue;
            }
            if (!profile.meetsMinimumXP(job)) {
                continue;
            }
            if (!job.getRequiredSkills().isEmpty() && profile.countMatchedSkills(job) == 0) {
                continue;
            }
            ranked.add(new Candidate(entry, profile, profile.calculateMatch(job)));
        }
        ranked.sort(Comparator.comparingInt(Candidate::score).reversed()
                .thenComparing(Comparator.comparingInt((Candidate c) -> c.profile().getTotalXP()).reversed()));

        Map<String, String> applied = new HashMap<>();
        for (JobApplication application : applications.findByJobPostingIdOrderByMatchingScoreDesc(jobId)) {
            applied.put(application.getCandidateId(), application.getStatus().name());
        }
        Set<String> invited = new HashSet<>();
        invitations.findByJobId(jobId).forEach(i -> invited.add(i.getCandidateId()));

        // Le nom vient d'auth-service : on ne le demande que pour les étudiants retenus, du meilleur au moins bon
        List<TalentResponse> talents = new ArrayList<>();
        for (Candidate candidate : ranked) {
            if (talents.size() >= MAX_TALENTS) {
                break;
            }
            String id = candidate.entry().userId();
            Optional<UserSummary> user = auth.getUser(id);
            if (user.isEmpty() || !user.get().canReceiveJobNotifications()) {
                continue; // compte inconnu, désactivé ou qui n'est pas un compte étudiant
            }
            CandidateMatchingProfile profile = candidate.profile();
            talents.add(new TalentResponse(id, displayName(user.get()), profile.getTotalXP(),
                    candidate.entry().currentLevel(), candidate.score(), profile.matchedSkills(job),
                    profile.missingSkills(job), profile.getVerifiedBadges(), invited.contains(id), applied.get(id)));
        }
        log.info("Vivier de l'offre {} : {} étudiant(s) proposé(s) sur {} examiné(s)", jobId, talents.size(), board.size());
        return new TalentPoolResponse(job.getId(), job.getJobTitle(), board.size(), talents);
    }

    /**
     * Invite un étudiant à postuler à l'offre. Un étudiant n'est invité qu'une fois par offre, et pas s'il a déjà
     * postulé ou ne peut pas postuler (XP minimum non atteinte).
     */
    public InvitationResponse invite(String jobId, String candidateId, String requesterId, boolean admin) {
        JobPosting job = jobService.getEntity(jobId);
        jobService.assertCanManage(job, requesterId, admin);
        if (!job.isPublished() || !job.isOpen() || job.isExpired(LocalDate.now())) {
            throw new ConflictException("Cette offre n'accepte plus de candidatures : impossible d'inviter un étudiant");
        }
        UserSummary user = auth.getUser(candidateId)
                .filter(UserSummary::canReceiveJobNotifications)
                .orElseThrow(() -> new ResourceNotFoundException("Étudiant introuvable : " + candidateId));
        if (applications.existsByJobPostingIdAndCandidateId(jobId, candidateId)) {
            throw new ConflictException("Cet étudiant a déjà postulé à cette offre");
        }
        CandidateMatchingProfile profile = profiles.fetchLive(candidateId);
        if (!profile.meetsMinimumXP(job)) {
            throw new ConflictException("Cet étudiant n'a pas l'XP minimum exigée par l'offre : il ne pourrait pas postuler");
        }

        TalentInvitation invitation;
        try {
            invitation = invitations.save(new TalentInvitation(jobId, candidateId, requesterId));
        } catch (DuplicateKeyException ex) {
            throw new ConflictException("Cet étudiant a déjà été invité à cette offre");
        }
        publisher.publishTalentInvited(JobTalentInvitedEvent.of(job, candidateId, user.email(), displayName(user),
                profile.calculateMatch(job)));
        return new InvitationResponse(jobId, candidateId, displayName(user), invitation.getInvitedAt());
    }

    private static String displayName(UserSummary user) {
        return user.fullName() == null || user.fullName().isBlank() ? user.email() : user.fullName();
    }

    private record Candidate(LeaderboardEntry entry, CandidateMatchingProfile profile, int score) {
    }
}
