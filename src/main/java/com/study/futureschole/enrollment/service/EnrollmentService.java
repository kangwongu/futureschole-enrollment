package com.study.futureschole.enrollment.service;

import com.study.futureschole.common.exception.AccessDeniedException;
import com.study.futureschole.common.exception.CapacityExceededException;
import com.study.futureschole.common.exception.DuplicateEnrollmentException;
import com.study.futureschole.common.exception.EntityNotFoundException;
import com.study.futureschole.common.exception.InvalidStateTransitionException;
import com.study.futureschole.course.domain.Course;
import com.study.futureschole.course.domain.CourseStatus;
import com.study.futureschole.course.repository.CourseRepository;
import com.study.futureschole.enrollment.domain.Enrollment;
import com.study.futureschole.enrollment.domain.EnrollmentStatus;
import com.study.futureschole.enrollment.dto.EnrollmentResponse;
import com.study.futureschole.enrollment.repository.EnrollmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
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

        // DB 원자적 업데이트 방식을 사용해 race condition 문제 해소
        int affected = courseRepository.tryReserveSeat(courseId);

        // CANCELLED가 아니면 중복 신청으로 본다 — 취소 후 재신청은 허용한다.
        // affected==0 체크보다 먼저 확인해서, 정원이 꽉 찬 상태에서 이미 신청한 유저가 재신청해도
        // CapacityExceededException이 아니라 DuplicateEnrollmentException이 나가도록 한다.
        if (enrollmentRepository.existsByCourseIdAndUserIdAndStatusNot(courseId, userId, EnrollmentStatus.CANCELLED)) {
            throw new DuplicateEnrollmentException("이미 신청한 강의입니다");
        }

        // affected 0이면 정원 초과 → 예외를 던져야 Enrollment 저장까지 함께 롤백된다
        if (affected == 0) {
            throw new CapacityExceededException("정원이 초과되었습니다");
        }

        Enrollment enrollment = Enrollment.create(courseId, userId);
        return enrollmentRepository.save(enrollment).getId();
    }

    @Transactional
    public void cancel(Long enrollmentId, Long userId) {
        // 비관적 락 방식을 사용해 따닥 이슈를 방지
        // 따닥 이슈로 인해 강의의 currentCount 가 2회 이상 감소될 수 있는 부분 방어
        Enrollment enrollment = enrollmentRepository.findByIdAndUserIdForUpdate(enrollmentId, userId)
                .orElseThrow(() -> new EntityNotFoundException("수강 신청 내역을 찾을 수 없습니다: " + enrollmentId));

        enrollment.cancel(LocalDateTime.now());
        courseRepository.releaseSeat(enrollment.getCourseId());
    }

    public List<EnrollmentResponse> readMyList(Long userId) {
        return enrollmentRepository.findByUserIdOrderByIdDesc(userId).stream()
                .map(EnrollmentResponse::from)
                .toList();
    }

    public List<EnrollmentResponse> readByCourse(Long courseId, Long userId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new EntityNotFoundException("강의를 찾을 수 없습니다: " + courseId));

        if (!course.getCreatorId().equals(userId)) {
            throw new AccessDeniedException("본인이 등록한 강의의 수강생만 조회할 수 있습니다");
        }

        return enrollmentRepository.findByCourseIdOrderByIdDesc(courseId).stream()
                .map(EnrollmentResponse::from)
                .toList();
    }
}
