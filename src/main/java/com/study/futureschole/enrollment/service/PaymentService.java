package com.study.futureschole.enrollment.service;

import com.study.futureschole.common.exception.AccessDeniedException;
import com.study.futureschole.common.exception.EntityNotFoundException;
import com.study.futureschole.common.exception.InvalidStateTransitionException;
import com.study.futureschole.enrollment.domain.Enrollment;
import com.study.futureschole.enrollment.domain.EnrollmentStatus;
import com.study.futureschole.enrollment.repository.EnrollmentRepository;
import com.study.futureschole.enrollment.event.PaymentConfirmedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

// 클라이언트가 "결제를 마쳤다"고 알려주는 요청을 받아서, PaymentConfirmedEvent를 발행해 Enrollment 쪽이 반응하도록
// "결제 확정이 원인, 수강 확정이 결과"라는 순서를 코드로 표현하기 위함.
@Service
@RequiredArgsConstructor
public class PaymentService {

    private final EnrollmentRepository enrollmentRepository;
    private final ApplicationEventPublisher eventPublisher;

    // 결제 확정
    @Transactional
    public void confirmPayment(Long enrollmentId, Long userId) {
        Enrollment enrollment = enrollmentRepository.findById(enrollmentId)
                .orElseThrow(() -> new EntityNotFoundException("수강 신청 내역을 찾을 수 없습니다: " + enrollmentId));

        if (!enrollment.getUserId().equals(userId)) {
            throw new AccessDeniedException("본인의 신청 건만 결제를 확정할 수 있습니다");
        }

        if (enrollment.getStatus() != EnrollmentStatus.PENDING) {
            throw new InvalidStateTransitionException("PENDING 상태에서만 확정할 수 있습니다");
        }

        /**
         * 결제
         */

        // 결제가 확정됐음을 가정하고 이벤트 발행
        eventPublisher.publishEvent(new PaymentConfirmedEvent(enrollmentId, enrollment.getCourseId(), userId, LocalDateTime.now()));
    }
}
