package com.study.futureschole.enrollment.service;

import com.study.futureschole.common.exception.AccessDeniedException;
import com.study.futureschole.common.exception.EntityNotFoundException;
import com.study.futureschole.common.exception.InvalidStateTransitionException;
import com.study.futureschole.course.domain.Course;
import com.study.futureschole.course.repository.CourseRepository;
import com.study.futureschole.enrollment.domain.EnrollmentStatus;
import com.study.futureschole.enrollment.repository.EnrollmentRepository;
import com.study.futureschole.enrollment.event.PaymentConfirmedEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

/**
 * Enrollment 반영(Enrollment.confirm())은 커밋 이후 별도 스레드(@Async + AFTER_COMMIT)에서 일어나므로
 * 이 클래스엔 @Transactional을 걸지 않는다(걸면 테스트 트랜잭션이 끝까지 커밋되지 않아 AFTER_COMMIT
 * 리스너 자체가 실행되지 않는다). 대신 각 테스트가 만든 데이터는 @AfterEach에서 직접 정리하고,
 * 비동기 반영 완료는 Awaitility로 기다린다.
 */
@SpringBootTest
@RecordApplicationEvents
class PaymentServiceTest {

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private EnrollmentService enrollmentService;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @Autowired
    private ApplicationEvents applicationEvents;

    @AfterEach
    void tearDown() {
        enrollmentRepository.deleteAll();
        courseRepository.deleteAll();
    }

    private Long createPendingEnrollment(Long userId) {
        Course course = Course.create("스프링 입문", "설명", BigDecimal.valueOf(10_000), 10,
                LocalDate.now(), LocalDate.now().plusDays(30), 1L);
        course.open();
        Long courseId = courseRepository.save(course).getId();
        return enrollmentService.create(courseId, userId);
    }

    // Enrollment.confirm() 반영은 @Async + AFTER_COMMIT이라 확정 요청 직후엔 아직 안 끝났을 수 있다.
    // Thread.sleep은 대기 시간을 추측해야 해서 느리거나, 환경에 따라 실행할 때마다 결과가 달라질 수
    // 있으므로, 조건이 참이 되는 즉시 통과하는 Awaitility로 폴링한다.
    private void awaitConfirmed(Long enrollmentId) {
        await().atMost(Duration.ofSeconds(3)).untilAsserted(() ->
                assertThat(enrollmentRepository.findById(enrollmentId).orElseThrow().getStatus())
                        .isEqualTo(EnrollmentStatus.CONFIRMED));
    }

    @Test
    void PENDING_상태의_신청건에_대해_결제를_확정하면_Enrollment가_비동기로_CONFIRMED로_전환되고_confirmedAt이_채워진다() {
        // given
        Long enrollmentId = createPendingEnrollment(1L);

        // when
        paymentService.confirmPayment(enrollmentId, 1L);

        // then
        awaitConfirmed(enrollmentId);
        assertThat(enrollmentRepository.findById(enrollmentId).orElseThrow().getConfirmedAt()).isNotNull();
    }

    @Test
    void 결제를_확정하면_Enrollment_반영과_무관하게_PaymentConfirmedEvent가_즉시_발행된다() {
        // given
        Long enrollmentId = createPendingEnrollment(1L);

        // when
        paymentService.confirmPayment(enrollmentId, 1L);

        // then
        assertThat(applicationEvents.stream(PaymentConfirmedEvent.class))
                .singleElement()
                .satisfies(event -> assertThat(event.enrollmentId()).isEqualTo(enrollmentId));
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
    void 이미_결제가_확정된_신청건에_대해_결제를_다시_확정하려_하면_동기적으로_InvalidStateTransitionException이_발생한다() {
        // given
        Long enrollmentId = createPendingEnrollment(1L);
        paymentService.confirmPayment(enrollmentId, 1L);
        awaitConfirmed(enrollmentId);

        // when & then
        assertThatThrownBy(() -> paymentService.confirmPayment(enrollmentId, 1L))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessage("PENDING 상태에서만 확정할 수 있습니다");
    }
}
