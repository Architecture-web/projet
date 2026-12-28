package com.skillquest.community;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Tests d'intégration complets en profil {@code demo} couvrant le cycle CRUD complet
 * (Forum, Commentaires, Groupes, Ressources, Modération, Stats, Backoffice Admin et Démo).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("demo")
class CommunityEndToEndCoverageTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void fullForumGroupsModerationAndAdminCrudFlow() throws Exception {
        // 1. Listing et filtres Forum + Stats synchrones pour mentorship-service
        mockMvc.perform(get("/api/community/threads")).andExpect(status().isOk());
        mockMvc.perform(get("/api/community/threads").param("targetId", "crs_spring_01")).andExpect(status().isOk());
        mockMvc.perform(get("/api/community/threads").param("tag", "Spring")).andExpect(status().isOk());
        mockMvc.perform(get("/api/community/threads/thr_demo_1")).andExpect(status().isOk());
        mockMvc.perform(get("/api/community/threads/unknown-id")).andExpect(status().isNotFound());

        mockMvc.perform(get("/api/community/users/1029ab42-1111-2222-3333-000000000002/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reputationScore").isNumber())
                .andExpect(jsonPath("$.eligibleForMentorship").value(true));

        // 2. Création -> Upvote -> Commentaire -> Réponse imbriquée -> Vote -> Résolution -> Update -> Delete
        String threadJson = mockMvc.perform(post("/api/community/threads")
                        .header("X-User-Id", "usr-e2e-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targetType": "COURSE",
                                  "targetId": "crs-test",
                                  "authorName": "Test User",
                                  "title": "Question E2E",
                                  "contentMarkdown": "Contenu initial",
                                  "tags": ["Java", "Spring"]
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String threadId = objectMapper.readTree(threadJson).get("id").asText();

        mockMvc.perform(post("/api/community/threads/{id}/upvote", threadId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.upvotesCount").value(1));

        String commentJson = mockMvc.perform(post("/api/community/threads/{id}/comments", threadId)
                        .header("X-User-Id", "usr-e2e-2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"contentMarkdown": "Réponse principale"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String commentId = objectMapper.readTree(commentJson).get("id").asText();

        // Réponse imbriquée + vote +1
        mockMvc.perform(post("/api/community/threads/{id}/comments", threadId)
                        .header("X-User-Id", "usr-e2e-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"parentCommentId\":\"" + commentId + "\",\"contentMarkdown\":\"Merci !\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/community/comments/{id}/vote", commentId)
                        .header("X-User-Id", "usr-e2e-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\": 1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newScore").value(1));

        // Résolution refusée pour un tiers -> 403, acceptée pour l'auteur -> 200
        mockMvc.perform(patch("/api/community/threads/{t}/resolve/{c}", threadId, commentId)
                        .header("X-User-Id", "usr-other"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/community/threads/{t}/resolve/{c}", threadId, commentId)
                        .header("X-User-Id", "usr-e2e-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resolved").value(true));

        // Update thread & comment via Admin + Public
        mockMvc.perform(put("/api/community/threads/{id}", threadId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Question E2E Modifiée","contentMarkdown":"Contenu MAJ","targetType":"GENERAL","targetId":"t1","tags":["Spring"],"resolved":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Question E2E Modifiée"));

        mockMvc.perform(put("/api/community/admin/comments/{id}", commentId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"contentMarkdown":"Commentaire MAJ","accepted":true}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/community/admin/comments")).andExpect(status().isOk());
        mockMvc.perform(delete("/api/community/admin/comments/{id}", commentId)).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/community/threads/{id}", threadId)).andExpect(status().isNoContent());

        // 3. Groupes d'étude & Ressources CRUD
        mockMvc.perform(get("/api/community/groups").param("topicTag", "Spring")).andExpect(status().isOk());
        String grpJson = mockMvc.perform(post("/api/community/groups")
                        .header("X-User-Id", "usr-g-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Groupe E2E","description":"Desc","topicTag":"Docker","courseId":"c1","eventId":"e1","isPrivate":false}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String grpId = objectMapper.readTree(grpJson).get("id").asText();

        // Join + conflit doublon (409)
        mockMvc.perform(post("/api/community/groups/{id}/join", grpId)
                        .header("X-User-Id", "usr-g-2"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/community/groups/{id}/join", grpId)
                        .header("X-User-Id", "usr-g-2"))
                .andExpect(status().isConflict());

        // Share resource -> list -> like -> update -> delete
        String resJson = mockMvc.perform(post("/api/community/groups/{id}/resources", grpId)
                        .header("X-User-Id", "usr-g-2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Fiche Docker","resourceType":"NOTE","contentOrUrl":"Contenu fiche","tags":["Docker"]}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String resId = objectMapper.readTree(resJson).get("id").asText();

        mockMvc.perform(get("/api/community/groups/{id}/resources", grpId)).andExpect(status().isOk());
        mockMvc.perform(post("/api/community/resources/{id}/like", resId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.likesCount").value(1));
        mockMvc.perform(put("/api/community/resources/{id}", resId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Fiche Docker MAJ","resourceType":"SUMMARY","contentOrUrl":"Maj","tags":["Docker"]}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/community/resources/{id}", resId)).andExpect(status().isNoContent());

        // Admin group & resource endpoints
        mockMvc.perform(get("/api/community/admin/overview")).andExpect(status().isOk());
        mockMvc.perform(get("/api/community/admin/threads")).andExpect(status().isOk());
        mockMvc.perform(get("/api/community/admin/groups")).andExpect(status().isOk());
        mockMvc.perform(get("/api/community/admin/resources")).andExpect(status().isOk());
        mockMvc.perform(post("/api/community/admin/groups/{id}/resources", grpId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Officielle","resourceType":"LINK","contentOrUrl":"https://skillquest.dev","tags":["Admin"]}
                                """))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/community/admin/groups/{id}", grpId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Groupe E2E MAJ","description":"Nouvelle desc","topicTag":"K8s","courseId":"c2","eventId":"e2","isPrivate":true}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/community/admin/groups/{id}", grpId)).andExpect(status().isNoContent());

        // 4. Modération CRUD
        String repJson = mockMvc.perform(post("/api/community/reports")
                        .header("X-User-Id", "usr-rep-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"targetType":"THREAD","targetContentId":"thr_demo_1","targetUserId":"bad-user","reason":"Spam"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode repNode = objectMapper.readTree(repJson);
        String repId = repNode.get("reportId").asText();
        assertThat(repId).isNotBlank();

        mockMvc.perform(get("/api/community/reports")).andExpect(status().isOk());
        mockMvc.perform(get("/api/community/admin/reports")).andExpect(status().isOk());
        mockMvc.perform(patch("/api/community/admin/reports/{id}/status", repId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"REVIEWED"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVIEWED"));
        mockMvc.perform(delete("/api/community/admin/reports/{id}", repId)).andExpect(status().isNoContent());

        // 5. Demo endpoints
        mockMvc.perform(post("/api/community/demo/simulate-badge-unlocked")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId":"9823f4a1-7c2a-4a61-b952-000000000001","badgeCode":"SPRING_PRO","badgeTitle":"Spring Pro"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONSUMED"));
        mockMvc.perform(get("/api/community/demo/events")).andExpect(status().isOk());
    }
}
