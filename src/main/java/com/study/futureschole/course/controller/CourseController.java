package com.study.futureschole.course.controller;

import com.study.futureschole.common.response.ApiResponse;
import com.study.futureschole.course.domain.CourseStatus;
import com.study.futureschole.course.dto.CourseCreateRequest;
import com.study.futureschole.course.dto.CourseResponse;
import com.study.futureschole.course.dto.CourseStatusUpdateRequest;
import com.study.futureschole.course.service.CourseService;
import com.study.futureschole.enrollment.dto.EnrollmentResponse;
import com.study.futureschole.enrollment.service.EnrollmentService;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Course", description = "강의 등록/조회/상태 변경 API")
@RestController
@RequestMapping("/api/classes")
@RequiredArgsConstructor
public class CourseController {

    private final CourseService courseService;
    private final EnrollmentService enrollmentService;

    @Operation(summary = "강의 등록", description = "새로운 강의를 등록합니다.")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Long> create(@RequestBody @Valid CourseCreateRequest request) {
        return ApiResponse.success(courseService.create(request));
    }

    @Operation(summary = "강의 목록 조회", description = "강의 목록을 조회합니다. status 파라미터로 특정 상태의 강의만 필터링할 수 있습니다.")
    @GetMapping
    public ApiResponse<List<CourseResponse>> readList(@RequestParam(required = false) CourseStatus status) {
        return ApiResponse.success(courseService.readList(status));
    }

    @Operation(summary = "강의 상세 조회", description = "강의 ID로 단건 상세 정보를 조회합니다.")
    @GetMapping("/{id}")
    public ApiResponse<CourseResponse> readDetail(@PathVariable Long id) {
        return ApiResponse.success(courseService.readDetail(id));
    }

    @Operation(summary = "강의 상태 변경", description = "강의 상태를 변경합니다 (예: DRAFT → OPEN).")
    @PutMapping("/{id}/status")
    public ApiResponse<Void> updateStatus(@PathVariable Long id, @RequestBody @Valid CourseStatusUpdateRequest request) {
        courseService.updateStatus(id, request.status(), request.userId());
        return ApiResponse.success(null);
    }

    @Operation(summary = "수강생 목록 조회", description = "강의 생성자가 본인 강의의 수강 신청 내역을 조회합니다.")
    @GetMapping("/{id}/enrollments")
    public ApiResponse<Page<EnrollmentResponse>> readEnrollments(
            @PathVariable Long id,
            @RequestParam Long userId,
            // id로 최신순 정렬을 기본값으로 삼는다
            @ParameterObject @PageableDefault(size = 10, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.success(enrollmentService.readByCourse(id, userId, pageable));
    }
}
