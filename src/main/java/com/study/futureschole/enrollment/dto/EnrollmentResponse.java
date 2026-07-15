package com.study.futureschole.enrollment.dto;

import com.study.futureschole.enrollment.domain.Enrollment;
import com.study.futureschole.enrollment.domain.EnrollmentStatus;

import java.time.LocalDateTime;

public record EnrollmentResponse(
        Long id,
        Long courseId,
        Long userId,
        EnrollmentStatus status,
        LocalDateTime appliedAt,
        LocalDateTime confirmedAt,
        LocalDateTime cancelledAt
) {

    public static EnrollmentResponse from(Enrollment enrollment) {
        return new EnrollmentResponse(
                enrollment.getId(),
                enrollment.getCourseId(),
                enrollment.getUserId(),
                enrollment.getStatus(),
                enrollment.getAppliedAt(),
                enrollment.getConfirmedAt(),
                enrollment.getCancelledAt()
        );
    }
}
