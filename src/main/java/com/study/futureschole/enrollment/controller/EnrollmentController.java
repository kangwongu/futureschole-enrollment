package com.study.futureschole.enrollment.controller;

import com.study.futureschole.common.response.ApiResponse;
import com.study.futureschole.enrollment.dto.EnrollmentCreateRequest;
import com.study.futureschole.enrollment.service.EnrollmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/enrollments")
@RequiredArgsConstructor
public class EnrollmentController {

    private final EnrollmentService enrollmentService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Long> apply(@RequestBody @Valid EnrollmentCreateRequest request) {
        return ApiResponse.success(enrollmentService.create(request.courseId(), request.userId()));
    }
}
