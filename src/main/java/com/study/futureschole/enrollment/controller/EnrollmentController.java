package com.study.futureschole.enrollment.controller;

import com.study.futureschole.common.response.ApiResponse;
import com.study.futureschole.enrollment.dto.EnrollmentCancelRequest;
import com.study.futureschole.enrollment.dto.EnrollmentCreateRequest;
import com.study.futureschole.enrollment.dto.EnrollmentResponse;
import com.study.futureschole.enrollment.dto.PaymentConfirmRequest;
import com.study.futureschole.enrollment.service.EnrollmentService;
import com.study.futureschole.enrollment.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/enrollments")
@RequiredArgsConstructor
public class EnrollmentController {

    private final EnrollmentService enrollmentService;
    private final PaymentService paymentService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Long> create(@RequestBody @Valid EnrollmentCreateRequest request) {
        return ApiResponse.success(enrollmentService.create(request.courseId(), request.userId()));
    }

    @PostMapping("/{id}/confirm")
    public ApiResponse<Void> paymentConfirm(@PathVariable Long id, @RequestBody @Valid PaymentConfirmRequest request) {
        paymentService.confirmPayment(id, request.userId());
        return ApiResponse.success(null);
    }

    @PostMapping("/{id}/cancel")
    public ApiResponse<Void> cancel(@PathVariable Long id, @RequestBody @Valid EnrollmentCancelRequest request) {
        enrollmentService.cancel(id, request.userId());
        return ApiResponse.success(null);
    }

    @GetMapping
    public ApiResponse<List<EnrollmentResponse>> readMyList(@RequestParam Long userId) {
        return ApiResponse.success(enrollmentService.readMyList(userId));
    }
}
