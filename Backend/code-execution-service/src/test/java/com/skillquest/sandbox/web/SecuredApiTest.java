package com.skillquest.sandbox.web;

import java.util.UUID;

import com.skillquest.sandbox.client.CourseClient;
import com.skillquest.sandbox.dto.ExerciseInfo;
import com.skillquest.sandbox.sandbox.DockerSandbox;
import com.skillquest.sandbox.support.TestJwt;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Contexte Spring complet (H2) ; course-service et Docker sont simules. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecuredApiTest {

    private static final UUID AUTHOR = UUID.randomUUID();
    private static final UUID STUDENT = UUID.randomUUID();
    private static final String TEST_CASE = "{\"inputData\":\"2 3\",\"expectedOutput\":\"5\",\"isHidden\":true}";

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private CourseClient courseClient;
    @MockitoBean
    private DockerSandbox sandbox;

    @BeforeEach
    void exercise() {
        when(courseClient.getExercise("ex-1")).thenReturn(new ExerciseInfo("ex-1", "c1", "Java", true,
                AUTHOR.toString(), "m1", "l1", "Somme", 100, null, false, false, false, null));
    }

    @Test
    void everyRouteRequiresATokenEvenWithIdentityHeaders() throws Exception {
        mvc.perform(get("/api/submissions").header("X-User-Id", STUDENT)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/exercises/ex-1/test-cases").header("X-User-Id", AUTHOR).header("X-User-Role", "ADMIN")
                .contentType(MediaType.APPLICATION_JSON).content(TEST_CASE)).andExpect(status().isUnauthorized());
    }

    @Test
    void onlyTheCourseAuthorManagesTestCasesAndHiddenOnesStaySecret() throws Exception {
        mvc.perform(post("/api/exercises/ex-1/test-cases").header("Authorization", bearer(STUDENT, "ROLE_STUDENT"))
                .contentType(MediaType.APPLICATION_JSON).content(TEST_CASE)).andExpect(status().isForbidden());
        mvc.perform(post("/api/exercises/ex-1/test-cases")
                .header("Authorization", bearer(UUID.randomUUID(), "ROLE_INSTRUCTOR"))
                .contentType(MediaType.APPLICATION_JSON).content(TEST_CASE)).andExpect(status().isForbidden());
        mvc.perform(post("/api/exercises/ex-1/test-cases").header("Authorization", bearer(AUTHOR, "ROLE_INSTRUCTOR"))
                .contentType(MediaType.APPLICATION_JSON).content(TEST_CASE)).andExpect(status().isCreated());
        mvc.perform(get("/api/exercises/ex-1/test-cases").header("Authorization", bearer(STUDENT, "ROLE_STUDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void aStudentWhoIsNotEnrolledCannotRunCode() throws Exception {
        mvc.perform(post("/api/submissions/run").header("Authorization", bearer(STUDENT, "ROLE_STUDENT"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"exerciseId\":\"ex-1\",\"language\":\"PYTHON\",\"sourceCode\":\"print(5)\"}"))
                .andExpect(status().isForbidden());
    }

    private static String bearer(UUID user, String role) {
        return "Bearer " + TestJwt.token(user, role);
    }
}
