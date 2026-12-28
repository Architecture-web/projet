package com.skillquest.course.web;

import java.util.List;
import java.util.UUID;

import com.skillquest.course.config.CorsConfig;
import com.skillquest.course.config.SecurityConfig;
import com.skillquest.course.domain.Course;
import com.skillquest.course.dto.ProgressResponse;
import com.skillquest.course.service.CourseService;
import com.skillquest.course.service.ProgressService;
import com.skillquest.course.support.TestJwt;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** L'identite vient du JWT de auth-service, jamais d'un en-tete fourni par le client. */
@WebMvcTest(controllers = {CourseController.class, CourseContentController.class, ProgressController.class})
@Import({SecurityConfig.class, CorsConfig.class})
class SecuredApiTest {

    private static final UUID USER = UUID.randomUUID();
    private static final String COURSE = "{\"title\":\"Java\",\"difficulty\":\"BEGINNER\"}";

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private CourseService courseService;
    @MockitoBean
    private ProgressService progressService;

    @Test
    void readingACourseIsPublicAndSpoofedHeadersAreIgnored() throws Exception {
        Course course = new Course();
        course.setTitle("Java");
        when(courseService.getVisible(eq("c1"), isNull(), isNull())).thenReturn(course);
        mvc.perform(get("/api/courses/c1").header("X-User-Id", USER).header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Java"));
    }

    @Test
    void writingRequiresAValidToken() throws Exception {
        mvc.perform(post("/api/courses").header("X-User-Id", USER).header("X-User-Role", "ADMIN")
                .contentType(MediaType.APPLICATION_JSON).content(COURSE)).andExpect(status().isUnauthorized());
        String forged = TestJwt.token(USER, "x".repeat(64), java.time.Instant.now().plusSeconds(60), "ROLE_ADMIN");
        mvc.perform(post("/api/courses").header("Authorization", "Bearer " + forged)
                .contentType(MediaType.APPLICATION_JSON).content(COURSE)).andExpect(status().isUnauthorized());
    }

    @Test
    void userAndRoleAreReadFromTheToken() throws Exception {
        Course course = new Course();
        course.setId("c1");
        when(courseService.create(any(), any(), any())).thenReturn(course);
        mvc.perform(post("/api/courses")
                .header("Authorization", "Bearer " + TestJwt.token(USER, "ROLE_STUDENT", "ROLE_INSTRUCTOR"))
                .contentType(MediaType.APPLICATION_JSON).content(COURSE)).andExpect(status().isCreated());
        verify(courseService).create(any(), eq(USER.toString()), eq("INSTRUCTOR"));
    }

    @Test
    void progressUpdateFollowsTheTeamContract() throws Exception {
        when(progressService.completeLesson("c1", "l1", USER.toString(), "STUDENT")).thenReturn(
                new ProgressResponse("c1", "Java", USER.toString(), null, null, 4, 1, 25, "l2", List.of()));
        mvc.perform(put("/api/courses/c1/progress").header("Authorization", "Bearer " + TestJwt.token(USER, "ROLE_STUDENT"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"completedLessonId\":\"l1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courseId").value("c1"))
                .andExpect(jsonPath("$.completionPercentage").value(25))
                .andExpect(jsonPath("$.isCompleted").value(false));
    }

    @Test
    void frontendOriginIsAllowedByCors() throws Exception {
        mvc.perform(options("/api/courses/c1/publish").header("Origin", "http://localhost:8081")
                .header("Access-Control-Request-Method", "PATCH"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:8081"));
    }
}
