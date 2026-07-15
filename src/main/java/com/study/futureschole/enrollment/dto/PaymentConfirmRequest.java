package com.study.futureschole.enrollment.dto;

import jakarta.validation.constraints.NotNull;

public record PaymentConfirmRequest(
        @NotNull Long userId
) {
}
