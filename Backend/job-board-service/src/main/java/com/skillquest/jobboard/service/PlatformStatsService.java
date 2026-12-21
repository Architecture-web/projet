package com.skillquest.jobboard.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.skillquest.jobboard.domain.ApplicationStatus;
import com.skillquest.jobboard.domain.JobPosting;
import com.skillquest.jobboard.domain.ModerationStatus;
import com.skillquest.jobboard.dto.Dtos.PlatformStatsResponse;
import com.skillquest.jobboard.dto.Dtos.RankedCompany;
import com.skillquest.jobboard.dto.Dtos.RankedJob;
import com.skillquest.jobboard.dto.Dtos.SkillCount;
import com.skillquest.jobboard.repository.JobPostingRepository;

import org.bson.Document;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.ConditionalOperators;
import org.springframework.data.mongodb.core.aggregation.StringOperators;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Service;

/**
 * Statistiques de toute la plateforme : offres les plus recrutées, entreprises qui recrutent le plus,
 * compétences les plus demandées. Calculées par des agrégations MongoDB (sans charger les candidatures en mémoire)
 * et sans aucune donnée personnelle sur les candidats.
 */
@Service
public class PlatformStatsService {

    static final int RANKING_SIZE = 10;
    static final int SKILLS_SIZE = 10;

    private final MongoTemplate mongo;
    private final JobPostingRepository jobs;

    public PlatformStatsService(MongoTemplate mongo, JobPostingRepository jobs) {
        this.mongo = mongo;
        this.jobs = jobs;
    }

    public PlatformStatsResponse overview() {
        List<Document> perJobRows = applicationsPerJob();

        long totalApplications = 0;
        long totalRecruited = 0;
        double scoreSum = 0;
        for (Document row : perJobRows) {
            long applications = number(row, "applications");
            totalApplications += applications;
            totalRecruited += number(row, "recruited");
            scoreSum += decimal(row, "avgScore") * applications;
        }
        Integer averageScore = totalApplications == 0 ? null : (int) Math.round(scoreSum / totalApplications);
        Integer recruitmentRate = totalApplications == 0 ? null
                : (int) Math.round(100.0 * totalRecruited / totalApplications);

        Map<String, JobPosting> jobsById = new HashMap<>();
        jobs.findAllById(perJobRows.stream().map(row -> row.getString("_id")).toList())
                .forEach(job -> jobsById.put(job.getId(), job));

        List<RankedJob> ranked = new ArrayList<>();
        for (Document row : perJobRows) {
            JobPosting job = jobsById.get(row.getString("_id"));
            if (job == null) {
                continue; // offre supprimée : ses candidatures ne comptent plus dans les classements
            }
            ranked.add(new RankedJob(job.getId(), job.getJobTitle(), job.getCompanyName(), job.isOpen(),
                    number(row, "applications"), number(row, "shortlisted"), number(row, "recruited"),
                    (int) Math.round(decimal(row, "avgScore"))));
        }
        ranked.sort(Comparator.comparingLong(RankedJob::recruited).reversed()
                .thenComparing(Comparator.comparingLong(RankedJob::applications).reversed())
                .thenComparing(RankedJob::jobTitle));

        // Les offres en attente ou refusées n'ont jamais été publiées : elles ne comptent pas
        long publishedJobs = jobs.countByModerationNotIn(List.of(ModerationStatus.PENDING, ModerationStatus.REJECTED));

        return new PlatformStatsResponse(publishedJobs, jobs.countByOpenTrue(), totalApplications, totalRecruited,
                recruitmentRate, averageScore,
                ranked.stream().limit(RANKING_SIZE).toList(), companies(ranked), topSkills());
    }

    /** Candidatures (hors retirées) regroupées par offre : nombre, retenus, recrutés et compatibilité moyenne. */
    private List<Document> applicationsPerJob() {
        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("status").ne(ApplicationStatus.WITHDRAWN.name())),
                Aggregation.group("jobPostingId")
                        .count().as("applications")
                        .sum(ConditionalOperators.when(Criteria.where("status").is(ApplicationStatus.ACCEPTED.name()))
                                .then(1).otherwise(0)).as("recruited")
                        .sum(ConditionalOperators.when(Criteria.where("status")
                                        .in(ApplicationStatus.INTERVIEW.name(), ApplicationStatus.ACCEPTED.name()))
                                .then(1).otherwise(0)).as("shortlisted")
                        .avg("matchingScore").as("avgScore"));
        return mongo.aggregate(aggregation, "job_applications", Document.class).getMappedResults();
    }

    /** Entreprises classées par nombre de recrutés (puis de candidatures), à partir des offres ayant des candidatures. */
    private static List<RankedCompany> companies(List<RankedJob> rankedJobs) {
        Map<String, long[]> totals = new LinkedHashMap<>();   // [offres, candidatures, recrutés]
        Map<String, String> display = new HashMap<>();
        for (RankedJob job : rankedJobs) {
            String key = job.companyName().trim().toLowerCase(Locale.ROOT);
            display.putIfAbsent(key, job.companyName().trim());
            long[] t = totals.computeIfAbsent(key, k -> new long[3]);
            t[0]++;
            t[1] += job.applications();
            t[2] += job.recruited();
        }
        return totals.entrySet().stream()
                .map(e -> new RankedCompany(display.get(e.getKey()), e.getValue()[0], e.getValue()[1], e.getValue()[2]))
                .sorted(Comparator.comparingLong(RankedCompany::recruited).reversed()
                        .thenComparing(Comparator.comparingLong(RankedCompany::applications).reversed())
                        .thenComparing(RankedCompany::companyName))
                .limit(RANKING_SIZE)
                .toList();
    }

    /** Compétences les plus demandées dans les offres ouvertes, sans tenir compte de la casse. */
    private List<SkillCount> topSkills() {
        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("open").is(true)),
                Aggregation.unwind("requiredSkills"),
                Aggregation.project()
                        .and(StringOperators.valueOf("requiredSkills").toLower()).as("key")
                        .and("requiredSkills").as("display"),
                Aggregation.group("key").first("display").as("display").count().as("jobs"),
                Aggregation.sort(Sort.by(Sort.Order.desc("jobs"), Sort.Order.asc("_id"))),
                Aggregation.limit(SKILLS_SIZE));
        return mongo.aggregate(aggregation, "job_postings", Document.class).getMappedResults().stream()
                .map(row -> new SkillCount(row.getString("display"), number(row, "jobs")))
                .toList();
    }

    private static long number(Document row, String field) {
        Object value = row.get(field);
        return value instanceof Number n ? n.longValue() : 0L;
    }

    private static double decimal(Document row, String field) {
        Object value = row.get(field);
        return value instanceof Number n ? n.doubleValue() : 0.0;
    }
}
