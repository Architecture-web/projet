package com.skillquest.community.web;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import com.skillquest.community.config.CommunityProperties;
import com.skillquest.community.config.SecurityConfig;
import com.skillquest.community.domain.ReportStatus;
import com.skillquest.community.domain.ReportTargetType;
import com.skillquest.community.domain.TargetType;
import com.skillquest.community.dto.CommunityDtos.AbuseReportResponse;
import com.skillquest.community.dto.CommunityDtos.CommunityAdminOverviewDto;
import com.skillquest.community.dto.CommunityDtos.ThreadSummaryDto;
import com.skillquest.community.exception.GlobalExceptionHandler;
import com.skillquest.community.messaging.CommunityEventPublisher;
import com.skillquest.community.service.CommunityAdminService;
import com.skillquest.community.service.ForumService;
import com.skillquest.community.service.ModerationService;
import com.skillquest.community.service.StudyGroupService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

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

@WebMvcTest(controllers = {ForumController.class, StudyGroupController.class, ModerationController.class, CommunityAdminController.class})
@Import({SecurityConfig.class, GlobalExceptionHandler.class, CurrentUserResolver.class})
@EnableConfigurationProperties(CommunityProperties.class)
@ActiveProfiles("test")
class CommunityControllersTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ForumService forumService;
    @MockitoBean
    private StudyGroupService studyGroupService;
    @MockitoBean
    private ModerationService moderationService;
    @MockitoBean
    private CommunityAdminService communityAdminService;
    @MockitoBean
    private CommunityEventPublisher eventPublisher;

    @Test
    void createThreadAcceptsJwtAndReturnsCreated() throws Exception {
        ThreadSummaryDto dto = new ThreadSummaryDto(
                "thr-1", TargetType.COURSE, "crs-1", "usr-jwt-1", "Sarah Benali", null, true,
                true, 5.0, true,
                "Titre", "Contenu", List.of("Java"), 0, 0, false, null, Instant.now());
        when(forumService.createThread(eq("usr-jwt-1"), any())).thenReturn(dto);

        mockMvc.perform(post("/api/community/threads")
                        .with(jwt().jwt(j -> j.subject("usr-jwt-1").claim("roles", Set.of("ROLE_STUDENT"))))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targetType": "COURSE",
                                  "targetId": "crs-1",
                                  "title": "Titre",
                                  "contentMarkdown": "Contenu",
                                  "tags": ["Java"]
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("thr-1"))
                .andExpect(jsonPath("$.authorId").value("usr-jwt-1"))
                .andExpect(jsonPath("$.enrichedFromAuthService").value(true));
    }

    @Test
    void reportAbuseAcceptsGatewayHeaderAndPublishesEvent() throws Exception {
        AbuseReportResponse resp = new AbuseReportResponse(
                "rep-1", ReportTargetType.THREAD, "thr-1", "bad-user", "usr-hdr-1",
                "Spam", ReportStatus.PENDING, true, Instant.now());
        when(moderationService.reportAbuse(eq("usr-hdr-1"), any())).thenReturn(resp);

        mockMvc.perform(post("/api/community/reports")
                        .header("X-User-Id", "usr-hdr-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targetType": "THREAD",
                                  "targetContentId": "thr-1",
                                  "targetUserId": "bad-user",
                                  "reason": "Spam"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reportId").value("rep-1"))
                .andExpect(jsonPath("$.eventPublishedToRabbitMq").value(true));
    }

    @Test
    void listGroupsReturnsOk() throws Exception {
        when(studyGroupService.listGroups(null)).thenReturn(List.of());
        mockMvc.perform(get("/api/community/groups"))
                .andExpect(status().isOk());
    }

    @Test
    void invalidThreadPayloadReturnsStandardBadRequest() throws Exception {
        mockMvc.perform(post("/api/community/threads")
                        .header("X-User-Id", "usr-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "",
                                  "contentMarkdown": ""
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"));
    }

    @Test
    void adminBackofficeEndpointsRequireRoleAdminAndSupportCrud() throws Exception {
        // Sans JWT -> 401
        mockMvc.perform(get("/api/community/admin/overview"))
                .andExpect(status().isUnauthorized());

        // Avec ROLE_STUDENT -> 403
        mockMvc.perform(get("/api/community/admin/overview")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isForbidden());

        // Avec ROLE_ADMIN -> 200 / 204
        var adminJwt = jwt()
                .jwt(j -> j.subject("admin-1").claim("roles", Set.of("ROLE_ADMIN")))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));

        when(communityAdminService.getOverview())
                .thenReturn(new CommunityAdminOverviewDto(2, 1, 3, 2, 2, 1, 1));
        mockMvc.perform(get("/api/community/admin/overview").with(adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.threadsCount").value(2))
                .andExpect(jsonPath("$.pendingReportsCount").value(1));

        ThreadSummaryDto updated = new ThreadSummaryDto(
                "thr-1", TargetType.COURSE, "crs-1", "admin-1", "Admin", null, false,
                false, 0.0, false,
                "Titre Modifie", "Contenu Modifie", List.of("Spring"), 0, 0, true, null, Instant.now());
        when(forumService.updateThread(eq("thr-1"), any())).thenReturn(updated);

        mockMvc.perform(put("/api/community/admin/threads/thr-1")
                        .with(adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Titre Modifie",
                                  "contentMarkdown": "Contenu Modifie",
                                  "resolved": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Titre Modifie"));

        mockMvc.perform(delete("/api/community/admin/threads/thr-1").with(adminJwt))
                .andExpect(status().isNoContent());
    }
}
