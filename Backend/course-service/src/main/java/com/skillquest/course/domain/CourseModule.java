package com.skillquest.course.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * "Module" du diagramme de classes.
 * Nomme CourseModule car "Module" existe deja en Java (java.lang.Module).
 * Stocke DANS le document Course (document imbrique).
 */
public class CourseModule {

    private String moduleId;
    private String title;
    private Integer orderIndex;
    private List<Lesson> lessons = new ArrayList<>();

    public CourseModule() {
    }

    public void addLesson(Lesson lesson) {
        lessons.add(lesson);
    }

    public Optional<Lesson> findLesson(String lessonId) {
        return lessons.stream().filter(l -> l.getLessonId().equals(lessonId)).findFirst();
    }

    public boolean removeLesson(String lessonId) {
        return lessons.removeIf(l -> l.getLessonId().equals(lessonId));
    }

    public String getModuleId() { return moduleId; }
    public void setModuleId(String moduleId) { this.moduleId = moduleId; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public Integer getOrderIndex() { return orderIndex; }
    public void setOrderIndex(Integer orderIndex) { this.orderIndex = orderIndex; }

    public List<Lesson> getLessons() { return lessons; }
    public void setLessons(List<Lesson> lessons) { this.lessons = lessons; }
}
