package com.study.futureschole.enrollment.service;

import com.study.futureschole.common.exception.CapacityExceededException;
import com.study.futureschole.common.exception.EntityNotFoundException;
import com.study.futureschole.common.exception.InvalidStateTransitionException;
import com.study.futureschole.course.domain.Course;
import com.study.futureschole.course.domain.CourseStatus;
import com.study.futureschole.course.repository.CourseRepository;
import com.study.futureschole.enrollment.domain.Enrollment;
import com.study.futureschole.enrollment.repository.EnrollmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EnrollmentService {

    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;

    @Transactional
    public Long create(Long courseId, Long userId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new EntityNotFoundException("강의를 찾을 수 없습니다: " + courseId));

        if (course.getStatus() != CourseStatus.OPEN) {
            throw new InvalidStateTransitionException("모집 중인 강의가 아닙니다");
        }

        // affected 0이면 정원 초과 → 예외를 던져야 Enrollment 저장까지 함께 롤백된다
        int affected = courseRepository.tryReserveSeat(courseId);
        if (affected == 0) {
            throw new CapacityExceededException("정원이 초과되었습니다");
        }

        Enrollment enrollment = Enrollment.create(courseId, userId);
        return enrollmentRepository.save(enrollment).getId();
    }
}
