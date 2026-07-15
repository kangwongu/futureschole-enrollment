package com.study.futureschole.enrollment.controller;

import tools.jackson.databind.ObjectMapper;
import com.study.futureschole.course.domain.Course;
import com.study.futureschole.course.repository.CourseRepository;
import com.study.futureschole.enrollment.dto.EnrollmentCreateRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class EnrollmentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CourseRepository courseRepository;

    private Long createOpenCourse(int capacity) {
        Course course = Course.create("스프링 입문", "설명", BigDecimal.valueOf(10_000), capacity,
                LocalDate.now(), LocalDate.now().plusDays(30), 1L);
        course.open();
        return courseRepository.save(course).getId();
    }

    // ---------- courseId ----------

    @Test
    void courseId가_null이면_수강_신청_요청이_400을_반환한다() throws Exception {
        // given
        EnrollmentCreateRequest request = new EnrollmentCreateRequest(null, 1L);

        // when & then
        mockMvc.perform(post("/api/enrollments")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    // ---------- userId ----------

    @Test
    void userId가_null이면_수강_신청_요청이_400을_반환한다() throws Exception {
        // given
        EnrollmentCreateRequest request = new EnrollmentCreateRequest(createOpenCourse(10), null);

        // when & then
        mockMvc.perform(post("/api/enrollments")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    // ---------- 정상 신청 ----------

    @Test
    void courseId와_userId가_유효하면_수강_신청_요청이_201을_반환한다() throws Exception {
        // given
        EnrollmentCreateRequest request = new EnrollmentCreateRequest(createOpenCourse(10), 1L);

        // when & then
        mockMvc.perform(post("/api/enrollments")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());
    }

    // ---------- 정원 초과 ----------

    @Test
    void 정원이_가득_찬_강의에_신청하면_수강_신청_요청이_400을_반환한다() throws Exception {
        // given
        Long courseId = createOpenCourse(1);
        EnrollmentCreateRequest first = new EnrollmentCreateRequest(courseId, 1L);
        mockMvc.perform(post("/api/enrollments")
                .contentType("application/json")
                .content(objectMapper.writeValueAsString(first)));
        EnrollmentCreateRequest second = new EnrollmentCreateRequest(courseId, 2L);

        // when & then
        mockMvc.perform(post("/api/enrollments")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(second)))
                .andExpect(status().isBadRequest());
    }

    // ---------- 중복 신청 ----------

    @Test
    void 이미_신청한_강의에_같은_유저가_다시_신청하면_수강_신청_요청이_400을_반환한다() throws Exception {
        // given
        Long courseId = createOpenCourse(10);
        EnrollmentCreateRequest request = new EnrollmentCreateRequest(courseId, 1L);
        mockMvc.perform(post("/api/enrollments")
                .contentType("application/json")
                .content(objectMapper.writeValueAsString(request)));

        // when & then
        mockMvc.perform(post("/api/enrollments")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }
}
