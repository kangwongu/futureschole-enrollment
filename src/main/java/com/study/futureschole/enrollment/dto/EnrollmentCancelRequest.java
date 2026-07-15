package com.study.futureschole.enrollment.dto;

import jakarta.validation.constraints.NotNull;

public record EnrollmentCancelRequest(
        @NotNull Long userId
) {
}
