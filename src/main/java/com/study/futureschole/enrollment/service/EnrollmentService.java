package com.study.futureschole.enrollment.service;

import com.study.futureschole.common.exception.AccessDeniedException;
import com.study.futureschole.common.exception.DuplicateEnrollmentException;
import com.study.futureschole.common.exception.EntityNotFoundException;
import com.study.futureschole.common.exception.InvalidStateTransitionException;
import com.study.futureschole.course.domain.Course;
import com.study.futureschole.course.repository.CourseRepository;
import com.study.futureschole.enrollment.domain.Enrollment;
import com.study.futureschole.enrollment.domain.EnrollmentStatus;
import com.study.futureschole.enrollment.dto.EnrollmentResponse;
import com.study.futureschole.enrollment.repository.EnrollmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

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

        if (!course.isOpen()) {
            throw new InvalidStateTransitionException("모집 중인 강의가 아닙니다");
        }

        // DB 원자적 업데이트 방식을 사용해 race condition 문제 해소
        int affected = courseRepository.tryReserveSeat(courseId);

        // CANCELLED가 아닌 상태로 이미 신청했다면 중복 신청으로 본다 — 취소 후 재신청은 허용한다.
        if (enrollmentRepository.existsByCourseIdAndUserIdAndStatusNot(courseId, userId, EnrollmentStatus.CANCELLED)) {
            throw new DuplicateEnrollmentException("이미 신청한 강의입니다");
        }

        // affected 0이면 정원 초과 → 좌석을 점유하지 못했으므로 대기열로 저장한다
        Enrollment enrollment = affected == 0
                ? Enrollment.createWaitlisted(courseId, userId)
                : Enrollment.create(courseId, userId);

        return enrollmentRepository.save(enrollment).getId();
    }

    @Transactional
    public void cancel(Long enrollmentId, Long userId) {
        // 비관적 락 방식을 사용해 따닥 이슈를 방지
        // 따닥 이슈로 인해 강의의 수강 인원이 2회 이상 감소될 수 있는 부분 방어
        Enrollment enrollment = enrollmentRepository.findByIdAndUserIdForUpdate(enrollmentId, userId)
                .orElseThrow(() -> new EntityNotFoundException("수강 신청 내역을 찾을 수 없습니다: " + enrollmentId));

        // WAITLISTED는 애초에 좌석을 점유한 적이 없으므로, 취소 전 상태가 좌석을 점유하고 있었을 때만 반환+승격한다
        boolean hadSeat = enrollment.occupiesSeat();

        enrollment.cancel(LocalDateTime.now());

        // 수강 취소 -> 수강 인원 차감 -> 대기열 1순위가 승격
        if (hadSeat) {
            releaseSeatAndPromoteWaitlist(enrollment.getCourseId());
        }
    }

    // 비관적 락 방식을 사용해 정합성 유지
    private void releaseSeatAndPromoteWaitlist(Long courseId) {
        Course course = courseRepository.findByIdForUpdate(courseId)
                .orElseThrow(() -> new EntityNotFoundException("강의를 찾을 수 없습니다: " + courseId));

        // 강의가 OPEN일 때만 대기열 1순위를 조회한다 — CLOSED면 승격시켜도 결제(confirm)가 막혀 좌석이 낭비되므로 승격하지 않는다
        Optional<Enrollment> candidate = course.isOpen()
                ? enrollmentRepository.findFirstByCourseIdAndStatusOrderByIdAsc(courseId, EnrollmentStatus.WAITLISTED)
                : Optional.empty();

        // 해당 강의에 대기자가 있다면 승격, 없다면 수강 인원 차감
        if (candidate.isPresent()) {
            candidate.get().promote();
        } else {
            course.decreaseCurrentCount();
        }
    }

    public Page<EnrollmentResponse> readMyList(Long userId, EnrollmentStatus status, Pageable pageable) {
        Page<Enrollment> enrollments = status != null
                ? enrollmentRepository.findByUserIdAndStatus(userId, status, pageable)
                : enrollmentRepository.findByUserId(userId, pageable);
        return enrollments.map(EnrollmentResponse::from);
    }

    public Page<EnrollmentResponse> readByCourse(Long courseId, Long userId, Pageable pageable) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new EntityNotFoundException("강의를 찾을 수 없습니다: " + courseId));

        if (!course.isOwnedBy(userId)) {
            throw new AccessDeniedException("본인이 등록한 강의의 수강생만 조회할 수 있습니다");
        }

        return enrollmentRepository.findByCourseId(courseId, pageable).map(EnrollmentResponse::from);
    }
}
