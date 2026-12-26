package com.skillquest.jobboard.notification;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.skillquest.jobboard.client.AuthClient;
import com.skillquest.jobboard.client.AuthClient.UserSummary;
import com.skillquest.jobboard.client.GamificationClient;
import com.skillquest.jobboard.client.GamificationClient.LeaderboardEntry;
import com.skillquest.jobboard.config.JobBoardProperties;
import com.skillquest.jobboard.domain.CandidateMatchingProfile;
import com.skillquest.jobboard.domain.JobPosting;
import com.skillquest.jobboard.exception.GamificationUnavailableException;
import com.skillquest.jobboard.service.ProfileService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Trouve les étudiants qui remplissent les règles de recrutement d'une offre :
 * <ol>
 *   <li>leur XP atteint le minimum exigé ;</li>
 *   <li>ils ont validé au moins une des compétences demandées (ou l'offre n'en exige aucune) ;</li>
 *   <li>leur compte est actif, a le rôle étudiant et une adresse e-mail.</li>
 * </ol>
 * Ce sont exactement les critères des offres recommandées ({@code GET /api/jobs/matched}).
 * Les étudiants sont pris dans le classement de gamification-service (50 au maximum).
 */
@Component
public class EligibleStudentFinder {

    private static final Logger log = LoggerFactory.getLogger(EligibleStudentFinder.class);

    private final GamificationClient gamification;
    private final ProfileService profiles;
    private final AuthClient auth;
    private final JobBoardProperties props;

    public EligibleStudentFinder(GamificationClient gamification, ProfileService profiles, AuthClient auth,
                                 JobBoardProperties props) {
        this.gamification = gamification;
        this.profiles = profiles;
        this.auth = auth;
        this.props = props;
    }

    public List<EligibleStudent> findFor(JobPosting job) {
        List<LeaderboardEntry> board;
        try {
            board = gamification.getLeaderboard(props.notifications().leaderboardSize());
        } catch (GamificationUnavailableException ex) {
            log.warn("Notification de l'offre {} annulée : gamification-service est injoignable", job.getId());
            return List.of();
        }

        int minimumXP = job.getMinimumRequiredXP() == null ? 0 : job.getMinimumRequiredXP();
        int maxRecipients = props.notifications().maxRecipients();
        List<EligibleStudent> eligible = new ArrayList<>();

        for (LeaderboardEntry entry : board) {
            if (eligible.size() >= maxRecipients) {
                break;
            }
            if (entry.totalXP() < minimumXP) {
                continue; // le classement est trié par XP décroissante, mais on reste prudent
            }
            Optional<EligibleStudent> student = evaluate(job, entry.userId());
            student.ifPresent(eligible::add);
        }
        log.info("Offre {} : {} étudiant(s) éligible(s) sur {} examiné(s)", job.getId(), eligible.size(), board.size());
        return eligible;
    }

    private Optional<EligibleStudent> evaluate(JobPosting job, String userId) {
        CandidateMatchingProfile profile;
        try {
            profile = profiles.fetchLive(userId);
        } catch (GamificationUnavailableException ex) {
            log.warn("Profil de {} illisible, étudiant ignoré pour l'offre {}", userId, job.getId());
            return Optional.empty();
        }
        if (!profile.meetsMinimumXP(job)) {
            return Optional.empty();
        }
        int matchedSkills = profile.countMatchedSkills(job);
        if (!job.getRequiredSkills().isEmpty() && matchedSkills == 0) {
            return Optional.empty();
        }

        Optional<UserSummary> user = auth.getUser(userId);
        if (user.isEmpty() || !user.get().canReceiveJobNotifications()) {
            return Optional.empty();
        }
        return Optional.of(new EligibleStudent(userId, user.get().email(), displayName(user.get()),
                profile.calculateMatch(job), matchedSkills));
    }

    private static String displayName(UserSummary user) {
        return user.fullName() == null || user.fullName().isBlank() ? user.email() : user.fullName();
    }
}
