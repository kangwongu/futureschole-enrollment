package com.study.futureschole.enrollment.event;

import com.study.futureschole.common.exception.EntityNotFoundException;
import com.study.futureschole.enrollment.domain.Enrollment;
import com.study.futureschole.enrollment.repository.EnrollmentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

// 결제 확정 → 수강 확정"
// Kafka/SQS 같은 MQ의 컨슈머가 이 역할을 한다. 
// 여기서 실패한다면 그 사이에 끼어든 레이스뿐이라 에러 로그만 남긴다(실무라면 재시도/DLQ/알림 필요).
@Slf4j
@Component
@RequiredArgsConstructor
public class EnrollmentPaymentConfirmedListener {

    private final EnrollmentRepository enrollmentRepository;

    @Async("enrollmentEventExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void handle(PaymentConfirmedEvent event) {
        try {
            Enrollment enrollment = enrollmentRepository.findById(event.enrollmentId())
                    .orElseThrow(() -> new EntityNotFoundException("수강 신청 내역을 찾을 수 없습니다: " + event.enrollmentId()));

            // 수강 확정
            enrollment.confirm();
        } catch (Exception e) {
            // 재시도/DLQ/알림 필요
            log.error("결제는 확정됐으나 수강 확정 반영에 실패했습니다 — 확인이 필요합니다: enrollmentId={}",event.enrollmentId(), e);
        }
    }
}
