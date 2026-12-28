package com.skillquest.course.dto;

import java.util.List;

/** Reponse paginee de GET /api/courses. */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
}
