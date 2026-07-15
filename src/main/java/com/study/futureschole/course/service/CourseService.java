package com.study.futureschole.course.service;

import com.study.futureschole.common.exception.AccessDeniedException;
import com.study.futureschole.common.exception.EntityNotFoundException;
import com.study.futureschole.common.exception.InvalidStateTransitionException;
import com.study.futureschole.course.domain.Course;
import com.study.futureschole.course.domain.CourseStatus;
import com.study.futureschole.course.dto.CourseCreateRequest;
import com.study.futureschole.course.dto.CourseResponse;
import com.study.futureschole.course.repository.CourseRepository;
import com.study.futureschole.user.domain.User;
import com.study.futureschole.user.domain.UserRole;
import com.study.futureschole.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CourseService {

    private final CourseRepository courseRepository;
    private final UserRepository userRepository;

    @Transactional
    public Long create(CourseCreateRequest request) {
        User creator = userRepository.findById(request.creatorId())
                .orElseThrow(() -> new EntityNotFoundException("유저를 찾을 수 없습니다: " + request.creatorId()));

        if (creator.getRole() != UserRole.CREATOR) {
            throw new AccessDeniedException("CREATOR 권한을 가진 유저만 강의를 등록할 수 있습니다");
        }

        Course course = Course.create(request.title(), request.description(), request.price(),
                request.capacity(), request.startDate(), request.endDate(), request.creatorId());

        return courseRepository.save(course).getId();
    }

    // 상태별 조회 or 전체 조회
    public List<CourseResponse> readList(CourseStatus status) {
        List<Course> courses = status != null
                ? courseRepository.findByStatus(status)
                : courseRepository.findAll();
        
        return courses.stream().map(CourseResponse::from).toList();
    }

    public CourseResponse readDetail(Long courseId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new EntityNotFoundException("강의를 찾을 수 없습니다: " + courseId));
        
        return CourseResponse.from(course);
    }

    @Transactional
    public void updateStatus(Long courseId, CourseStatus targetStatus, Long userId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new EntityNotFoundException("강의를 찾을 수 없습니다: " + courseId));

        if (!course.getCreatorId().equals(userId)) {
            throw new AccessDeniedException("본인이 등록한 강의만 상태를 변경할 수 있습니다");
        }

        switch (targetStatus) {
            case OPEN -> course.open();
            case CLOSED -> course.close();
            case DRAFT -> throw new InvalidStateTransitionException("DRAFT로 전환할 수 없습니다");
        }
    }

}
