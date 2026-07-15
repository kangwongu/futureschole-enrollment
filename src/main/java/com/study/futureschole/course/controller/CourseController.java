package com.study.futureschole.course.controller;

import com.study.futureschole.common.response.ApiResponse;
import com.study.futureschole.course.domain.CourseStatus;
import com.study.futureschole.course.dto.CourseCreateRequest;
import com.study.futureschole.course.dto.CourseResponse;
import com.study.futureschole.course.dto.CourseStatusUpdateRequest;
import com.study.futureschole.course.service.CourseService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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

@RestController
@RequestMapping("/api/classes")
@RequiredArgsConstructor
public class CourseController {

    private final CourseService courseService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Long> create(@RequestBody @Valid CourseCreateRequest request) {
        return ApiResponse.success(courseService.create(request));
    }

    @GetMapping
    public ApiResponse<List<CourseResponse>> readList(@RequestParam(required = false) CourseStatus status) {
        return ApiResponse.success(courseService.readList(status));
    }

    @GetMapping("/{id}")
    public ApiResponse<CourseResponse> readDetail(@PathVariable Long id) {
        return ApiResponse.success(courseService.readDetail(id));
    }

    @PutMapping("/{id}/status")
    public ApiResponse<Void> updateStatus(@PathVariable Long id, @RequestBody @Valid CourseStatusUpdateRequest request) {
        courseService.updateStatus(id, request.status());
        return ApiResponse.success(null);
    }
}
