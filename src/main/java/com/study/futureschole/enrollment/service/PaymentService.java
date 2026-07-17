package com.study.futureschole.enrollment.service;

import com.study.futureschole.common.exception.AccessDeniedException;
import com.study.futureschole.common.exception.EntityNotFoundException;
import com.study.futureschole.common.exception.InvalidStateTransitionException;
import com.study.futureschole.course.domain.Course;
import com.study.futureschole.course.repository.CourseRepository;
import com.study.futureschole.enrollment.domain.Enrollment;
import com.study.futureschole.enrollment.repository.EnrollmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;

    // 결제 확정 -> 수강 확정
    @Transactional
    public void confirmPayment(Long enrollmentId, Long userId) {
        Enrollment enrollment = enrollmentRepository.findById(enrollmentId)
                .orElseThrow(() -> new EntityNotFoundException("수강 신청 내역을 찾을 수 없습니다: " + enrollmentId));

        if (!enrollment.isOwnedBy(userId)) {
            throw new AccessDeniedException("본인의 신청 건만 결제를 확정할 수 있습니다");
        }

        Course course = courseRepository.findById(enrollment.getCourseId())
                .orElseThrow(() -> new EntityNotFoundException("강의를 찾을 수 없습니다: " + enrollment.getCourseId()));

        if (!course.isOpen()) {
            throw new InvalidStateTransitionException("모집 중인 강의가 아닙니다");
        }

        // 결제 확정 가정 (실제 PG 연동은 없음)

        // 수강 확정
        enrollment.confirm();
    }
}
