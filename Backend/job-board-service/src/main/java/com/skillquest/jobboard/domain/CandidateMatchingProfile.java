package com.skillquest.jobboard.domain;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Objet valeur : snapshot des compétences validées d'un candidat (XP, badges, certificats),
 * construit à partir des données de gamification-service.
 */
public final class CandidateMatchingProfile {

    /** Poids du score de compétences dans le score final (le reste revient à l'XP). */
    static final double SKILLS_WEIGHT = 0.7;

    private final String candidateId;
    private final int totalXP;
    private final List<String> verifiedBadges;
    private final Set<String> verifiedSkillTags;

    public CandidateMatchingProfile(String candidateId, int totalXP, List<String> verifiedBadges,
                                    Collection<String> verifiedSkillTags) {
        this.candidateId = candidateId;
        this.totalXP = Math.max(0, totalXP);
        this.verifiedBadges = verifiedBadges == null ? List.of() : List.copyOf(verifiedBadges);
        this.verifiedSkillTags = normalizeAll(verifiedSkillTags);
    }

    /** Profil vide (0 XP, aucun badge) pour un candidat inconnu de gamification-service. */
    public static CandidateMatchingProfile empty(String candidateId) {
        return new CandidateMatchingProfile(candidateId, 0, List.of(), List.of());
    }

    /**
     * Score de compatibilité de 0 à 100 : 70 % couverture des compétences demandées,
     * 30 % XP rapportée à l'XP minimum exigée.
     */
    public int calculateMatch(JobPosting job) {
        List<String> required = job.getRequiredSkills();
        double skillRatio = required.isEmpty() ? 1.0 : (double) countMatchedSkills(job) / required.size();

        int minimumXP = job.getMinimumRequiredXP() == null ? 0 : job.getMinimumRequiredXP();
        double xpRatio = minimumXP <= 0 ? 1.0 : Math.min(1.0, (double) totalXP / minimumXP);

        return (int) Math.round(100 * (SKILLS_WEIGHT * skillRatio + (1 - SKILLS_WEIGHT) * xpRatio));
    }

    /** Nombre de compétences demandées par l'offre que le candidat a validées. */
    public int countMatchedSkills(JobPosting job) {
        int matched = 0;
        for (String skill : job.getRequiredSkills()) {
            if (hasSkill(skill)) {
                matched++;
            }
        }
        return matched;
    }

    /** Compétences demandées par l'offre que le candidat a validées, dans l'ordre de l'offre. */
    public List<String> matchedSkills(JobPosting job) {
        return job.getRequiredSkills().stream().filter(this::hasSkill).toList();
    }

    /** Compétences demandées par l'offre que le candidat n'a pas encore validées, dans l'ordre de l'offre. */
    public List<String> missingSkills(JobPosting job) {
        return job.getRequiredSkills().stream().filter(skill -> !hasSkill(skill)).toList();
    }

    /** L'XP du candidat atteint-elle le minimum exigé par l'offre ? */
    public boolean meetsMinimumXP(JobPosting job) {
        int minimumXP = job.getMinimumRequiredXP() == null ? 0 : job.getMinimumRequiredXP();
        return totalXP >= minimumXP;
    }

    /**
     * Une compétence est validée si un tag la contient comme mot entier : « java » correspond à
     * « expert java » mais pas à « javascript ».
     */
    private boolean hasSkill(String skill) {
        String normalized = normalize(skill);
        if (normalized.isEmpty()) {
            return false;
        }
        Pattern wholeWord = Pattern.compile(
                "(^|[^a-z0-9+#])" + Pattern.quote(normalized) + "($|[^a-z0-9+#])");
        for (String tag : verifiedSkillTags) {
            if (wholeWord.matcher(tag).find()) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> normalizeAll(Collection<String> values) {
        Set<String> result = new LinkedHashSet<>();
        if (values != null) {
            for (String value : values) {
                String normalized = normalize(value);
                if (!normalized.isEmpty()) {
                    result.add(normalized);
                }
            }
        }
        return result;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    public String getCandidateId() {
        return candidateId;
    }

    public int getTotalXP() {
        return totalXP;
    }

    public List<String> getVerifiedBadges() {
        return verifiedBadges;
    }

    public Set<String> getVerifiedSkillTags() {
        return verifiedSkillTags;
    }
}
