package com.skillquest.course.domain;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Ordre des lecons (prerequis) et recherche d'un exercice dans un cours. mvn test */
class CourseStructureTest {

    private static Lesson lesson(String id, LessonType type, String exerciseRefId) {
        Lesson l = new Lesson();
        l.setLessonId(id);
        l.setTitle("Lecon " + id);
        l.setType(type);
        l.setExerciseRefId(exerciseRefId);
        return l;
    }

    private static CourseModule module(String id, int order, Lesson... lessons) {
        CourseModule m = new CourseModule();
        m.setModuleId(id);
        m.setOrderIndex(order);
        m.setLessons(new ArrayList<>(List.of(lessons)));
        return m;
    }

    @Test
    void lesLeconsSuiventLOrdreDesModules() {
        Course c = new Course();
        c.setModules(new ArrayList<>(List.of(
                module("m2", 2, lesson("c", LessonType.EXERCISE, "ex-1")),
                module("m1", 1, lesson("a", LessonType.TEXT, null), lesson("b", LessonType.VIDEO, null)))));
        assertEquals(List.of("a", "b", "c"), c.orderedLessons().stream().map(Lesson::getLessonId).toList());
    }

    @Test
    void trouveLaLeconDUnExercice() {
        Course c = new Course();
        c.setModules(new ArrayList<>(List.of(module("m1", 1,
                lesson("a", LessonType.TEXT, "ex-1"),
                lesson("b", LessonType.EXERCISE, "ex-1")))));
        // seule une lecon EXERCISE compte, meme si une lecon TEXT porte la meme reference
        assertEquals("b", c.findExerciseLesson("ex-1").orElseThrow().getLessonId());
        assertTrue(c.findExerciseLesson("ex-2").isEmpty());
        assertEquals("m1", c.findModuleOfLesson("b").orElseThrow().getModuleId());
    }
}
