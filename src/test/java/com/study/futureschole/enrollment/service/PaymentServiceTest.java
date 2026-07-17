package com.study.futureschole.enrollment.service;

import com.study.futureschole.common.exception.AccessDeniedException;
import com.study.futureschole.common.exception.EntityNotFoundException;
import com.study.futureschole.common.exception.InvalidStateTransitionException;
import com.study.futureschole.course.domain.Course;
import com.study.futureschole.course.repository.CourseRepository;
import com.study.futureschole.enrollment.domain.Enrollment;
import com.study.futureschole.enrollment.domain.EnrollmentStatus;
import com.study.futureschole.enrollment.repository.EnrollmentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class PaymentServiceTest {

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private EnrollmentService enrollmentService;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    private Long createPendingEnrollment(Long userId) {
        Course course = Course.create("스프링 입문", "설명", BigDecimal.valueOf(10_000), 10,
                LocalDate.now(), LocalDate.now().plusDays(30), 1L);
        course.open();
        Long courseId = courseRepository.save(course).getId();
        return enrollmentService.create(courseId, userId);
    }

    @Test
    void PENDING_상태의_신청건에_대해_결제를_확정하면_Enrollment가_CONFIRMED로_전환되고_confirmedAt이_채워진다() {
        // given
        Long enrollmentId = createPendingEnrollment(1L);
        LocalDateTime before = LocalDateTime.now();

        // when
        paymentService.confirmPayment(enrollmentId, 1L);

        // then
        LocalDateTime after = LocalDateTime.now();
        Enrollment enrollment = enrollmentRepository.findById(enrollmentId).orElseThrow();
        assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.CONFIRMED);
        assertThat(enrollment.getConfirmedAt()).isBetween(before, after);
    }

    @Test
    void 존재하지_않는_신청건의_결제를_확정하려_하면_EntityNotFoundException이_발생한다() {
        // when & then
        assertThatThrownBy(() -> paymentService.confirmPayment(999L, 1L))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("수강 신청 내역을 찾을 수 없습니다: 999");
    }

    @Test
    void 다른_유저의_신청건에_대해_결제를_확정하려_하면_AccessDeniedException이_발생한다() {
        // given
        Long enrollmentId = createPendingEnrollment(1L);

        // when & then
        assertThatThrownBy(() -> paymentService.confirmPayment(enrollmentId, 2L))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("본인의 신청 건만 결제를 확정할 수 있습니다");
    }

    @Test
    void 이미_결제가_확정된_신청건에_대해_결제를_다시_확정하려_하면_InvalidStateTransitionException이_발생한다() {
        // given
        Long enrollmentId = createPendingEnrollment(1L);
        paymentService.confirmPayment(enrollmentId, 1L);

        // when & then
        assertThatThrownBy(() -> paymentService.confirmPayment(enrollmentId, 1L))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessage("PENDING 상태에서만 확정할 수 있습니다");
    }

    @Test
    void 강의가_CLOSED된_이후_PENDING_신청건의_결제를_확정하려_하면_InvalidStateTransitionException이_발생한다() {
        // given
        Long enrollmentId = createPendingEnrollment(1L);
        Enrollment enrollment = enrollmentRepository.findById(enrollmentId).orElseThrow();
        Course course = courseRepository.findById(enrollment.getCourseId()).orElseThrow();
        course.close();

        // when & then
        assertThatThrownBy(() -> paymentService.confirmPayment(enrollmentId, 1L))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessage("모집 중인 강의가 아닙니다");
    }
}
