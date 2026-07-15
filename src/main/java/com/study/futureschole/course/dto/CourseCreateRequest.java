package com.study.futureschole.course.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CourseCreateRequest(
        @NotBlank String title,
        String description,
        @NotNull @Positive BigDecimal price,
        @Positive int capacity,
        @NotNull LocalDate startDate,
        @NotNull LocalDate endDate,
        @NotNull Long creatorId
) {
}
