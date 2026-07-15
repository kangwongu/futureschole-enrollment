package com.study.futureschole.enrollment.repository;

import com.study.futureschole.enrollment.domain.Enrollment;
import com.study.futureschole.enrollment.domain.EnrollmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {

    // CANCELLED가 아니면 중복 신청으로 본다 (재신청은 취소 후에만 허용)
    boolean existsByCourseIdAndUserIdAndStatusNot(Long courseId, Long userId, EnrollmentStatus status);
}
