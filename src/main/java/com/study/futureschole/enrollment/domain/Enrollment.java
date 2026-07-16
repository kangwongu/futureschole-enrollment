package com.study.futureschole.enrollment.domain;

import com.study.futureschole.common.exception.CancellationPeriodExpiredException;
import com.study.futureschole.common.exception.InvalidStateTransitionException;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Getter
@NoArgsConstructor
public class Enrollment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long courseId;
    private Long userId;

    @Enumerated(EnumType.STRING)
    private EnrollmentStatus status;

    private LocalDateTime appliedAt;
    private LocalDateTime confirmedAt;
    private LocalDateTime cancelledAt;

    public static Enrollment create(Long courseId, Long userId) {
        Enrollment enrollment = new Enrollment();
        enrollment.courseId = courseId;
        enrollment.userId = userId;
        enrollment.status = EnrollmentStatus.PENDING;
        enrollment.appliedAt = LocalDateTime.now();
        return enrollment;
    }

    // 정원 초과로 대기열에 등록한다
    public static Enrollment createWaitlisted(Long courseId, Long userId) {
        Enrollment enrollment = new Enrollment();
        enrollment.courseId = courseId;
        enrollment.userId = userId;
        enrollment.status = EnrollmentStatus.WAITLISTED;
        enrollment.appliedAt = LocalDateTime.now();
        return enrollment;
    }

    // 결제 완료 후, 수강을 확정시킨다
    public void confirm() {
        // confirm, cancel 을 별도 케이스로 나눠서 예외처리 할 지 / 하나로 퉁칠지
        if (status != EnrollmentStatus.PENDING) {
            throw new InvalidStateTransitionException("PENDING 상태에서만 확정할 수 있습니다");
        }
        this.status = EnrollmentStatus.CONFIRMED;
        this.confirmedAt = LocalDateTime.now();
    }

    // 대기 1순위가 자리를 넘겨받아 정식 신청자가 된다
    public void promote() {
        if (status != EnrollmentStatus.WAITLISTED) {
            throw new InvalidStateTransitionException("WAITLISTED 상태에서만 승격할 수 있습니다");
        }
        this.status = EnrollmentStatus.PENDING;
    }

    // 결제 확정(CONFIRMED) 후 7일이 지나면 취소할 수 없다. PENDING/WAITLISTED는 기간 제한이 없다.
    public void cancel(LocalDateTime now) {
        if (status != EnrollmentStatus.PENDING && status != EnrollmentStatus.CONFIRMED && status != EnrollmentStatus.WAITLISTED) {
            throw new InvalidStateTransitionException("PENDING/CONFIRMED/WAITLISTED 상태에서만 취소할 수 있습니다");
        }
        if (status == EnrollmentStatus.CONFIRMED && now.isAfter(confirmedAt.plusDays(7))) {
            throw new CancellationPeriodExpiredException("결제 확정 후 7일이 지나 취소할 수 없습니다");
        }
        this.status = EnrollmentStatus.CANCELLED;
        this.cancelledAt = now;
    }

    public boolean isOwnedBy(Long userId) {
        return this.userId.equals(userId);
    }

    // PENDING/CONFIRMED는 좌석? 수강자리? 를 점유한 상태
    public boolean occupiesSeat() {
        return status == EnrollmentStatus.PENDING || status == EnrollmentStatus.CONFIRMED;
    }
}
