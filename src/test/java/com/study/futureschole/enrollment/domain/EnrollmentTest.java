package com.study.futureschole.enrollment.domain;

import com.study.futureschole.common.exception.InvalidStateTransitionException;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EnrollmentTest {

    @Test
    void 수강신청하면_PENDING_상태이고_appliedAt이_채워진다() {
        // given & when
        Enrollment enrollment = Enrollment.create(1L, 1L);

        // then
        assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.PENDING);
        assertThat(enrollment.getAppliedAt()).isNotNull();
    }

    @Test
    void 수강신청이_PENDING_상태에서_결제가_완료되면_CONFIRMED로_전환되고_confirmedAt이_채워진다() {
        // given
        Enrollment enrollment = Enrollment.create(1L, 1L);

        // when
        enrollment.confirm();

        // then
        assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.CONFIRMED);
        assertThat(enrollment.getConfirmedAt()).isNotNull();
    }

    @Test
    void PENDING이_아닌_상태에서_confirm을_호출하면_예외가_발생한다() {
        // given
        Enrollment enrollment = Enrollment.create(1L, 1L);
        enrollment.confirm();

        // when & then
        assertThatThrownBy(enrollment::confirm)
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessage("PENDING 상태에서만 확정할 수 있습니다");
    }

    @Test
    void PENDING_상태에서_수강을_취소하면_CANCELLED로_전환되고_cancelledAt이_채워진다() {
        // given
        Enrollment enrollment = Enrollment.create(1L, 1L);
        LocalDateTime before = LocalDateTime.now();

        // when
        enrollment.cancel();

        // then
        LocalDateTime after = LocalDateTime.now();
        assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.CANCELLED);
        assertThat(enrollment.getCancelledAt()).isBetween(before, after);
    }

    @Test
    void CONFIRMED_상태에서_수강을_취소하면_CANCELLED로_전환된다() {
        // given
        Enrollment enrollment = Enrollment.create(1L, 1L);
        enrollment.confirm();

        // when
        enrollment.cancel();

        // then
        assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.CANCELLED);
    }

    @Test
    void CANCELLED_상태에서_cancel을_호출하면_예외가_발생한다() {
        // given
        Enrollment enrollment = Enrollment.create(1L, 1L);
        enrollment.cancel();

        // when & then
        assertThatThrownBy(enrollment::cancel)
                .isInstanceOf(InvalidStateTransitionException.class);
    }
}
