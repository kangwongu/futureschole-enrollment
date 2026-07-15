package com.study.futureschole.enrollment.service;

import com.study.futureschole.common.exception.CapacityExceededException;
import com.study.futureschole.common.exception.DuplicateEnrollmentException;
import com.study.futureschole.common.exception.EntityNotFoundException;
import com.study.futureschole.common.exception.InvalidStateTransitionException;
import com.study.futureschole.course.domain.Course;
import com.study.futureschole.course.domain.CourseStatus;
import com.study.futureschole.course.repository.CourseRepository;
import com.study.futureschole.enrollment.domain.Enrollment;
import com.study.futureschole.enrollment.domain.EnrollmentStatus;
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

        // tryReserveSeat는 성공/실패 여부와 무관하게 먼저 실행한다 — 이 course row의 자리를 실제로
        // 확보하는 트랜잭션은 커밋할 때까지 락을 들고 있으므로, 동시에 들어온 다른 요청은 자기 차례의
        // tryReserveSeat를 마치기 위해서라도 그 커밋을 기다려야 한다. 그래서 이 뒤의 중복 체크 한 번만으로
        // 동시 요청까지 안전하게 걸러진다.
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
}
