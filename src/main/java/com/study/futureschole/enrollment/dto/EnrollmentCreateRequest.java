package com.study.futureschole.enrollment.dto;

import jakarta.validation.constraints.NotNull;

public record EnrollmentCreateRequest(
        @NotNull Long courseId,
        @NotNull Long userId
) {
}
