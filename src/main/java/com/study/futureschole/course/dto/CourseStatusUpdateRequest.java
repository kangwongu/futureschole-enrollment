package com.study.futureschole.course.dto;

import com.study.futureschole.course.domain.CourseStatus;
import jakarta.validation.constraints.NotNull;

public record CourseStatusUpdateRequest(
        @NotNull CourseStatus status,
        @NotNull Long userId
) {
}
