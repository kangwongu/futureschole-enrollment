package com.study.futureschole.enrollment.event;

import java.time.LocalDateTime;

// 결제 확정(Enrollment PENDING→CONFIRMED) 시점에 발행되는 이벤트
public record PaymentConfirmedEvent(
        Long enrollmentId,
        Long courseId,
        Long userId,
        LocalDateTime confirmedAt
) {
}
