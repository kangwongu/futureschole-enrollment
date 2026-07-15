package com.study.futureschole.course.dto;

import com.study.futureschole.course.domain.Course;
import com.study.futureschole.course.domain.CourseStatus;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CourseResponse(
        Long id,
        String title,
        String description,
        BigDecimal price,
        int capacity,
        int currentCount,
        LocalDate startDate,
        LocalDate endDate,
        CourseStatus status,
        Long creatorId
) {

    public static CourseResponse from(Course course) {
        return new CourseResponse(
                course.getId(),
                course.getTitle(),
                course.getDescription(),
                course.getPrice(),
                course.getCapacity(),
                course.getCurrentCount(),
                course.getStartDate(),
                course.getEndDate(),
                course.getStatus(),
                course.getCreatorId()
        );
    }
}
