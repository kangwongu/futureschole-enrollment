package com.study.futureschole.enrollment.domain;

import com.study.futureschole.common.exception.CancellationPeriodExpiredException;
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
        enrollment.cancel(LocalDateTime.now());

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
        enrollment.cancel(LocalDateTime.now());

        // then
        assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.CANCELLED);
    }

    @Test
    void CANCELLED_상태에서_cancel을_호출하면_예외가_발생한다() {
        // given
        Enrollment enrollment = Enrollment.create(1L, 1L);
        enrollment.cancel(LocalDateTime.now());

        // when & then
        assertThatThrownBy(() -> enrollment.cancel(LocalDateTime.now()))
                .isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void CONFIRMED_상태에서_확정_후_7일_이내에_취소하면_CANCELLED로_전환된다() {
        // given
        Enrollment enrollment = Enrollment.create(1L, 1L);
        enrollment.confirm();

        // when
        enrollment.cancel(LocalDateTime.now().plusDays(6));

        // then
        assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.CANCELLED);
    }

    @Test
    void CONFIRMED_상태에서_확정_후_7일이_지나서_취소하면_CancellationPeriodExpiredException이_발생한다() {
        // given
        Enrollment enrollment = Enrollment.create(1L, 1L);
        enrollment.confirm();

        // when & then
        assertThatThrownBy(() -> enrollment.cancel(LocalDateTime.now().plusDays(8)))
                .isInstanceOf(CancellationPeriodExpiredException.class)
                .hasMessage("결제 확정 후 7일이 지나 취소할 수 없습니다");
    }

    @Test
    void PENDING_상태는_7일이_지나도_취소_기간_제한_없이_취소된다() {
        // given
        Enrollment enrollment = Enrollment.create(1L, 1L);

        // when
        enrollment.cancel(LocalDateTime.now().plusDays(8));

        // then
        assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.CANCELLED);
    }

    @Test
    void 정원_초과로_대기열에_등록하면_WAITLISTED_상태이고_appliedAt이_채워진다() {
        // given & when
        Enrollment enrollment = Enrollment.createWaitlisted(1L, 1L);

        // then
        assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.WAITLISTED);
        assertThat(enrollment.getAppliedAt()).isNotNull();
    }

    @Test
    void WAITLISTED_상태에서_promote를_호출하면_PENDING으로_전환된다() {
        // given
        Enrollment enrollment = Enrollment.createWaitlisted(1L, 1L);

        // when
        enrollment.promote();

        // then
        assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.PENDING);
    }

    @Test
    void WAITLISTED가_아닌_상태에서_promote를_호출하면_예외가_발생한다() {
        // given
        Enrollment enrollment = Enrollment.create(1L, 1L);

        // when & then
        assertThatThrownBy(enrollment::promote)
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessage("WAITLISTED 상태에서만 승격할 수 있습니다");
    }

    @Test
    void WAITLISTED_상태에서_수강을_취소하면_CANCELLED로_전환되고_cancelledAt이_채워진다() {
        // given
        Enrollment enrollment = Enrollment.createWaitlisted(1L, 1L);
        LocalDateTime before = LocalDateTime.now();

        // when
        enrollment.cancel(LocalDateTime.now());

        // then
        LocalDateTime after = LocalDateTime.now();
        assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.CANCELLED);
        assertThat(enrollment.getCancelledAt()).isBetween(before, after);
    }

    @Test
    void 신청자_id와_동일한_userId를_전달하면_isOwnedBy가_true를_반환한다() {
        // given & when
        Enrollment enrollment = Enrollment.create(1L, 1L);

        // then
        assertThat(enrollment.isOwnedBy(1L)).isTrue();
    }

    @Test
    void 신청자_id와_다른_userId를_전달하면_isOwnedBy가_false를_반환한다() {
        // given & when
        Enrollment enrollment = Enrollment.create(1L, 1L);

        // then
        assertThat(enrollment.isOwnedBy(2L)).isFalse();
    }

    @Test
    void PENDING_상태의_수강신청은_occupiesSeat가_true를_반환한다() {
        // given & when
        Enrollment enrollment = Enrollment.create(1L, 1L);

        // then
        assertThat(enrollment.occupiesSeat()).isTrue();
    }

    @Test
    void CONFIRMED_상태의_수강신청은_occupiesSeat가_true를_반환한다() {
        // given
        Enrollment enrollment = Enrollment.create(1L, 1L);

        // when
        enrollment.confirm();

        // then
        assertThat(enrollment.occupiesSeat()).isTrue();
    }

    @Test
    void WAITLISTED_상태의_수강신청은_occupiesSeat가_false를_반환한다() {
        // given & when
        Enrollment enrollment = Enrollment.createWaitlisted(1L, 1L);

        // then
        assertThat(enrollment.occupiesSeat()).isFalse();
    }

    @Test
    void CANCELLED_상태의_수강신청은_occupiesSeat가_false를_반환한다() {
        // given
        Enrollment enrollment = Enrollment.create(1L, 1L);

        // when
        enrollment.cancel(LocalDateTime.now());

        // then
        assertThat(enrollment.occupiesSeat()).isFalse();
    }
}
