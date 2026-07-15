package com.study.futureschole.enrollment.domain;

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

    // 결제 완료 후, 수강을 확정시킨다
    public void confirm() {
        // confirm, cancel 을 별도 케이스로 나눠서 예외처리 할 지 / 하나로 퉁칠지
        if (status != EnrollmentStatus.PENDING) {
            throw new InvalidStateTransitionException("PENDING 상태에서만 확정할 수 있습니다");
        }
        this.status = EnrollmentStatus.CONFIRMED;
        this.confirmedAt = LocalDateTime.now();
    }

    // 취소 기간 제한을 나중에 추가할 때 시그니처 변경 없이 로직만 넣을 수 있도록
    // 기간 체크 로직 자체는 아직 구현하지 않는다.
    public void cancel() {
        if (status != EnrollmentStatus.PENDING && status != EnrollmentStatus.CONFIRMED) {
            throw new InvalidStateTransitionException("PENDING/CONFIRMED 상태에서만 취소할 수 있습니다");
        }
        this.status = EnrollmentStatus.CANCELLED;
        this.cancelledAt = LocalDateTime.now();
    }
}
