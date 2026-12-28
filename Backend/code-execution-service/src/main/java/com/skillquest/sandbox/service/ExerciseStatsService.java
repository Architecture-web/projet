package com.skillquest.sandbox.service;

import com.skillquest.sandbox.client.CourseClient;
import com.skillquest.sandbox.dto.ExerciseInfo;
import com.skillquest.sandbox.dto.ExerciseStats;
import com.skillquest.sandbox.dto.MyExerciseStats;
import com.skillquest.sandbox.domain.CodeSubmission;
import com.skillquest.sandbox.domain.SubmissionStatus;
import com.skillquest.sandbox.repository.CodeSubmissionRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Scores, meilleure soumission, tentatives restantes et statistiques d'un exercice. */
@Service
public class ExerciseStatsService {

    private final CodeSubmissionRepository submissionRepository;
    private final CourseClient courseClient;

    @Value("${sandbox.submit-cooldown-seconds:5}")
    private long cooldownSeconds;

    public ExerciseStatsService(CodeSubmissionRepository submissionRepository, CourseClient courseClient) {
        this.submissionRepository = submissionRepository;
        this.courseClient = courseClient;
    }

    /** Pour l'apprenant : meilleur score, tentatives utilisees / restantes, delai avant la prochaine. */
    public MyExerciseStats myStats(String exerciseId, String userId, String role) {
        AccessGuard.requireUser(userId);
        ExerciseInfo info = courseClient.getExercise(exerciseId);
        List<CodeSubmission> mine = submissionRepository
                .findByUserIdAndExerciseIdOrderBySubmittedAtDesc(userId, exerciseId);

        // meilleure soumission = meilleur score ; a egalite, la plus ancienne
        Optional<CodeSubmission> best = mine.stream()
                .filter(s -> s.getScore() != null)
                .max(Comparator.comparing(CodeSubmission::getScore)
                        .thenComparing(CodeSubmission::getSubmittedAt, Comparator.reverseOrder()));
        boolean solved = mine.stream().anyMatch(s -> s.getStatus() == SubmissionStatus.PASSED);
        long used = mine.stream().filter(s -> s.getStatus() != SubmissionStatus.ERROR).count();
        Integer left = info.maxAttempts() == null ? null : (int) Math.max(0, info.maxAttempts() - used);
        long cooldown = mine.isEmpty() ? 0 : Math.max(0,
                cooldownSeconds - Duration.between(mine.get(0).getSubmittedAt(), Instant.now()).getSeconds());

        return new MyExerciseStats(exerciseId, info.courseId(), info.courseTitle(), info.lessonTitle(),
                info.points(), best.map(CodeSubmission::getScore).orElse(null),
                best.map(CodeSubmission::getId).orElse(null), solved, used, info.maxAttempts(), left,
                AccessGuard.isStaff(role) ? 0 : cooldown, info.enrolled(), info.locked(), info.previousLessonTitle());
    }

    /** Pour l'instructeur : combien d'apprenants ont essaye, reussi, score moyen... */
    public ExerciseStats stats(String exerciseId, String userId, String role) {
        ExerciseInfo info = courseClient.getExercise(exerciseId);
        AccessGuard.requireExerciseOwner(info, userId, role);

        List<CodeSubmission> all = submissionRepository.findByExerciseId(exerciseId).stream()
                .filter(s -> s.getStatus() == SubmissionStatus.PASSED || s.getStatus() == SubmissionStatus.FAILED)
                .toList();
        Set<String> learners = all.stream().map(CodeSubmission::getUserId).collect(Collectors.toSet());
        Set<String> solvers = all.stream().filter(s -> s.getStatus() == SubmissionStatus.PASSED)
                .map(CodeSubmission::getUserId).collect(Collectors.toSet());
        Double avgScore = all.stream().map(CodeSubmission::getScore).filter(Objects::nonNull)
                .mapToInt(Integer::intValue).average().stream().boxed().findFirst().orElse(null);
        Integer avgTime = all.stream().map(CodeSubmission::getExecutionTimeMs).filter(Objects::nonNull)
                .mapToInt(Integer::intValue).average().stream().mapToObj(d -> (int) Math.round(d))
                .findFirst().orElse(null);
        int rate = learners.isEmpty() ? 0 : Math.round(solvers.size() * 100f / learners.size());

        return new ExerciseStats(exerciseId, info.courseTitle(), all.size(), learners.size(), solvers.size(),
                rate, avgScore == null ? null : Math.round(avgScore * 10) / 10.0, avgTime);
    }
}
