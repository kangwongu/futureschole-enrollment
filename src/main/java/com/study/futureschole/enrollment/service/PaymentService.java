package com.study.futureschole.enrollment.service;

import com.study.futureschole.common.exception.AccessDeniedException;
import com.study.futureschole.common.exception.EntityNotFoundException;
import com.study.futureschole.enrollment.domain.Enrollment;
import com.study.futureschole.enrollment.repository.EnrollmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private final EnrollmentRepository enrollmentRepository;

    // 결제 확정 -> 수강 확정
    @Transactional
    public void confirmPayment(Long enrollmentId, Long userId) {
        Enrollment enrollment = enrollmentRepository.findById(enrollmentId)
                .orElseThrow(() -> new EntityNotFoundException("수강 신청 내역을 찾을 수 없습니다: " + enrollmentId));

        if (!enrollment.getUserId().equals(userId)) {
            throw new AccessDeniedException("본인의 신청 건만 결제를 확정할 수 있습니다");
        }

        // 결제 확정 가정 (실제 PG 연동은 없음)
        
        // 수강 확정
        enrollment.confirm();
    }
}
