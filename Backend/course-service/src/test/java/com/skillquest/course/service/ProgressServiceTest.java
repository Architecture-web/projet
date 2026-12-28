package com.skillquest.course.service;

import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.skillquest.course.client.AuthClient;
import com.skillquest.course.domain.Course;
import com.skillquest.course.domain.CourseModule;
import com.skillquest.course.domain.Lesson;
import com.skillquest.course.domain.LessonType;
import com.skillquest.course.domain.UserProgress;
import com.skillquest.course.messaging.CourseCompletedEvent;
import com.skillquest.course.messaging.EventPublisher;
import com.skillquest.course.repository.UserProgressRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Fin de cours : l'evenement doit porter tout ce que gamification-service lit pour le certificat. */
class ProgressServiceTest {

    private final String userId = UUID.randomUUID().toString();
    private final CourseService courses = mock(CourseService.class);
    private final UserProgressRepository repository = mock(UserProgressRepository.class);
    private final EventPublisher publisher = mock(EventPublisher.class);
    private final AuthClient auth = mock(AuthClient.class);
    private final ProgressService service = new ProgressService(courses, repository, publisher, auth);

    @BeforeEach
    void courseWithOneExercise() {
        Lesson lesson = new Lesson();
        lesson.setLessonId("l1");
        lesson.setType(LessonType.EXERCISE);
        lesson.setExerciseRefId("ex-1");
        CourseModule module = new CourseModule();
        module.setModuleId("m1");
        module.setOrderIndex(1);
        module.addLesson(lesson);
        Course course = new Course();
        course.setId("c1");
        course.setTitle("Java");
        course.addModule(module);
        when(courses.findByExercise("ex-1")).thenReturn(Optional.of(course));
        when(repository.findByUserIdAndCourseId(userId, "c1"))
                .thenReturn(Optional.of(new UserProgress(userId, "c1")));
    }

    @Test
    void completionEventCarriesTheStudentNameAndIsPublishedOnce() {
        when(auth.fetchFullName(userId)).thenReturn(Optional.of("Ada Lovelace"));
        service.completeExerciseFromEvent(userId, "ex-1");
        service.completeExerciseFromEvent(userId, "ex-1");

        ArgumentCaptor<CourseCompletedEvent> event = ArgumentCaptor.forClass(CourseCompletedEvent.class);
        verify(publisher, times(1)).publishCourseCompleted(event.capture());
        JsonNode json = new ObjectMapper().registerModule(new JavaTimeModule()).valueToTree(event.getValue());
        assertEquals(userId, json.get("userId").asText());
        assertEquals("c1", json.get("courseId").asText());
        assertEquals("Ada Lovelace", json.get("studentFullName").asText());
        assertTrue(json.hasNonNull("eventId") && json.hasNonNull("occurredAt"));
    }

    @Test
    void completionIsNotBlockedWhenAuthServiceIsDown() {
        when(auth.fetchFullName(any())).thenReturn(Optional.empty());
        service.completeExerciseFromEvent(userId, "ex-1");
        ArgumentCaptor<CourseCompletedEvent> event = ArgumentCaptor.forClass(CourseCompletedEvent.class);
        verify(publisher).publishCourseCompleted(event.capture());
        assertNull(event.getValue().studentFullName());
    }
}
