package com.study.futureschole.enrollment.controller;

import com.study.futureschole.common.response.ApiResponse;
import com.study.futureschole.enrollment.domain.EnrollmentStatus;
import com.study.futureschole.enrollment.dto.EnrollmentCancelRequest;
import com.study.futureschole.enrollment.dto.EnrollmentCreateRequest;
import com.study.futureschole.enrollment.dto.EnrollmentResponse;
import com.study.futureschole.enrollment.dto.PaymentConfirmRequest;
import com.study.futureschole.enrollment.service.EnrollmentService;
import com.study.futureschole.enrollment.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Enrollment", description = "수강 신청/결제 확정/취소/내역 조회 API")
@RestController
@RequestMapping("/api/enrollments")
@RequiredArgsConstructor
public class EnrollmentController {

    private final EnrollmentService enrollmentService;
    private final PaymentService paymentService;

    @Operation(summary = "수강 신청", description = "특정 강의에 대해 수강 신청을 생성합니다.")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Long> create(@RequestBody @Valid EnrollmentCreateRequest request) {
        return ApiResponse.success(enrollmentService.create(request.courseId(), request.userId()));
    }

    @Operation(summary = "결제 확정", description = "수강 신청 건의 결제를 확정합니다.")
    @PostMapping("/{id}/confirm")
    public ApiResponse<Void> paymentConfirm(@PathVariable Long id, @RequestBody @Valid PaymentConfirmRequest request) {
        paymentService.confirmPayment(id, request.userId());
        return ApiResponse.success(null);
    }

    @Operation(summary = "수강 취소", description = "수강 신청을 취소합니다.")
    @PostMapping("/{id}/cancel")
    public ApiResponse<Void> cancel(@PathVariable Long id, @RequestBody @Valid EnrollmentCancelRequest request) {
        enrollmentService.cancel(id, request.userId());
        return ApiResponse.success(null);
    }

    @Operation(summary = "내 수강 신청 목록 조회", description = "특정 유저의 수강 신청 목록을 조회합니다. status 파라미터로 특정 상태의 신청 건만 필터링할 수 있습니다.")
    @GetMapping
    public ApiResponse<Page<EnrollmentResponse>> readMyList(
            @RequestParam Long userId,
            @RequestParam(required = false) EnrollmentStatus status,
            // id로 최신순 정렬을 기본값으로 삼는다
            @ParameterObject @PageableDefault(size = 10, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.success(enrollmentService.readMyList(userId, status, pageable));
    }
}
