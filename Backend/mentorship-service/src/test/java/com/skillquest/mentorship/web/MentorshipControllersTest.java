package com.skillquest.mentorship.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Set;

import org.springframework.security.core.authority.SimpleGrantedAuthority;

import com.skillquest.mentorship.client.AuthClient;
import com.skillquest.mentorship.client.AuthClient.AuthUserSummary;
import com.skillquest.mentorship.client.CommunityClient;
import com.skillquest.mentorship.client.CommunityClient.CommunityUserStats;
import com.skillquest.mentorship.repository.AvailabilitySlotRepository;
import com.skillquest.mentorship.repository.MentorProfileRepository;
import com.skillquest.mentorship.repository.MentorshipSessionRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MentorshipControllersTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private MentorProfileRepository mentorRepo;
    @Autowired private AvailabilitySlotRepository slotRepo;
    @Autowired private MentorshipSessionRepository sessionRepo;

    @MockitoBean private CommunityClient communityClient;
    @MockitoBean private AuthClient authClient;

    @BeforeEach
    void setup() {
        sessionRepo.deleteAll();
        slotRepo.deleteAll();
        mentorRepo.deleteAll();
    }

    @Test
    void applyAndQueryMentorStatusEndpoint() throws Exception {
        String userId = "9823f4a1-7c2a-4a61-b952-000000000001";
        when(communityClient.fetchUserStats(userId)).thenReturn(
                new CommunityUserStats(userId, 2, 4, 1, 15, 1, 0, 45, true, true));
        when(authClient.fetchUserSummary(eq(userId), any())).thenReturn(
                new AuthUserSummary(userId, "Sarah Benali", null, true));

        mockMvc.perform(post("/api/mentorship/mentors/apply")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "9823f4a1-7c2a-4a61-b952-000000000001",
                                  "displayName": "Sarah Benali",
                                  "bio": "Experte Microservices",
                                  "specialties": ["Spring Boot", "RabbitMQ"]
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("VERIFIED"))
                .andExpect(jsonPath("$.syncedFromCommunityService").value(true));

        mockMvc.perform(get("/api/mentorship/mentors/{userId}/status", userId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isMentor").value(true))
                .andExpect(jsonPath("$.verified").value(true));
    }

    @Test
    void adminCrudRequiresRoleAdminAndSupportsFullLifecycle() throws Exception {
        // Sans JWT -> 401
        mockMvc.perform(get("/api/mentorship/admin/overview"))
                .andExpect(status().isUnauthorized());

        // Avec ROLE_STUDENT -> 403
        mockMvc.perform(get("/api/mentorship/admin/overview")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isForbidden());

        // Avec ROLE_ADMIN -> CRUD complet (POST -> PUT -> GET -> DELETE)
        var adminJwt = jwt()
                .jwt(j -> j.subject("admin-1").claim("roles", Set.of("ROLE_ADMIN")))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));

        mockMvc.perform(post("/api/mentorship/admin/mentors")
                        .with(adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "mentor-admin-1",
                                  "displayName": "Mentor Admin",
                                  "bio": "Bio initiale",
                                  "specialties": ["Spring Boot"],
                                  "status": "VERIFIED",
                                  "available": true
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value("mentor-admin-1"));

        mockMvc.perform(put("/api/mentorship/admin/mentors/mentor-admin-1")
                        .with(adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "displayName": "Mentor Admin Modifie",
                                  "bio": "Bio mise a jour",
                                  "specialties": ["Spring Boot", "PostgreSQL"],
                                  "status": "VERIFIED",
                                  "available": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Mentor Admin Modifie"));

        mockMvc.perform(get("/api/mentorship/admin/overview").with(adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verifiedMentors").value(1));

        mockMvc.perform(delete("/api/mentorship/admin/mentors/mentor-admin-1").with(adminJwt))
                .andExpect(status().isNoContent());
    }
}
