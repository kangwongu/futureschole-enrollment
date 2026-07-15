package com.study.futureschole.enrollment.controller;

import tools.jackson.databind.ObjectMapper;
import com.study.futureschole.course.domain.Course;
import com.study.futureschole.course.repository.CourseRepository;
import com.study.futureschole.enrollment.dto.EnrollmentCreateRequest;
import com.study.futureschole.enrollment.dto.PaymentConfirmRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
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

    private Long createEnrollment(Long courseId, Long userId) throws Exception {
        EnrollmentCreateRequest request = new EnrollmentCreateRequest(courseId, userId);
        MvcResult result = mockMvc.perform(post("/api/enrollments")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("data").asLong();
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

    // ---------- 결제 확정 ----------

    @Test
    void 본인의_PENDING_신청건에_대해_결제를_확정하면_200을_반환한다() throws Exception {
        // given
        Long enrollmentId = createEnrollment(createOpenCourse(10), 1L);
        PaymentConfirmRequest request = new PaymentConfirmRequest(1L);

        // when & then
        mockMvc.perform(post("/api/enrollments/{id}/confirm", enrollmentId)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());
    }

    @Test
    void userId가_null이면_결제_확정_요청이_400을_반환한다() throws Exception {
        // given
        Long enrollmentId = createEnrollment(createOpenCourse(10), 1L);
        PaymentConfirmRequest request = new PaymentConfirmRequest(null);

        // when & then
        mockMvc.perform(post("/api/enrollments/{id}/confirm", enrollmentId)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 존재하지_않는_신청건의_결제를_확정하려_하면_400을_반환한다() throws Exception {
        // given
        PaymentConfirmRequest request = new PaymentConfirmRequest(1L);

        // when & then
        mockMvc.perform(post("/api/enrollments/{id}/confirm", 999L)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 다른_유저의_신청건에_대해_결제를_확정하려_하면_400을_반환한다() throws Exception {
        // given
        Long enrollmentId = createEnrollment(createOpenCourse(10), 1L);
        PaymentConfirmRequest request = new PaymentConfirmRequest(2L);

        // when & then
        mockMvc.perform(post("/api/enrollments/{id}/confirm", enrollmentId)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    // "이미 확정된 건 재확정 → 400" 시나리오는 이 클래스에서 검증하지 않는다: Enrollment 반영이
    // 커밋 이후 비동기(@Async + AFTER_COMMIT)로 일어나는데, 이 클래스는 @Transactional로 각 테스트를
    // 롤백시켜서 커밋 자체가 없다 — 비동기 반영이 끝났는지까지 확인하려면 PaymentServiceTest처럼
    // @Transactional 없이 Awaitility로 기다려야 한다. 해당 시나리오는 PaymentServiceTest에서 검증한다.
}
