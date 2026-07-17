package com.study.futureschole.enrollment.controller;

import tools.jackson.databind.ObjectMapper;
import com.study.futureschole.course.domain.Course;
import com.study.futureschole.course.repository.CourseRepository;
import com.study.futureschole.enrollment.dto.EnrollmentCancelRequest;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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

    private void cancelEnrollment(Long enrollmentId, Long userId) throws Exception {
        EnrollmentCancelRequest request = new EnrollmentCancelRequest(userId);
        mockMvc.perform(post("/api/enrollments/{id}/cancel", enrollmentId)
                .contentType("application/json")
                .content(objectMapper.writeValueAsString(request)));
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
    void 정원이_가득_찬_강의에_신청하면_WAITLISTED로_저장되어_수강_신청_요청이_201을_반환한다() throws Exception {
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
                .andExpect(status().isCreated());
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

    @Test
    void 이미_결제가_확정된_신청건을_다시_확정하려_하면_400을_반환한다() throws Exception {
        // given
        Long enrollmentId = createEnrollment(createOpenCourse(10), 1L);
        PaymentConfirmRequest request = new PaymentConfirmRequest(1L);
        mockMvc.perform(post("/api/enrollments/{id}/confirm", enrollmentId)
                .contentType("application/json")
                .content(objectMapper.writeValueAsString(request)));

        // when & then
        mockMvc.perform(post("/api/enrollments/{id}/confirm", enrollmentId)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    // ---------- 취소 ----------

    @Test
    void 본인의_PENDING_신청건을_취소하면_200을_반환한다() throws Exception {
        // given
        Long enrollmentId = createEnrollment(createOpenCourse(10), 1L);
        EnrollmentCancelRequest request = new EnrollmentCancelRequest(1L);

        // when & then
        mockMvc.perform(post("/api/enrollments/{id}/cancel", enrollmentId)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());
    }

    @Test
    void userId가_null이면_취소_요청이_400을_반환한다() throws Exception {
        // given
        Long enrollmentId = createEnrollment(createOpenCourse(10), 1L);
        EnrollmentCancelRequest request = new EnrollmentCancelRequest(null);

        // when & then
        mockMvc.perform(post("/api/enrollments/{id}/cancel", enrollmentId)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 존재하지_않는_신청건을_취소하려_하면_400을_반환한다() throws Exception {
        // given
        EnrollmentCancelRequest request = new EnrollmentCancelRequest(1L);

        // when & then
        mockMvc.perform(post("/api/enrollments/{id}/cancel", 999L)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 다른_유저의_신청건을_취소하려_하면_400을_반환한다() throws Exception {
        // given
        Long enrollmentId = createEnrollment(createOpenCourse(10), 1L);
        EnrollmentCancelRequest request = new EnrollmentCancelRequest(2L);

        // when & then
        mockMvc.perform(post("/api/enrollments/{id}/cancel", enrollmentId)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 이미_취소된_신청건을_다시_취소하려_하면_400을_반환한다() throws Exception {
        // given
        Long enrollmentId = createEnrollment(createOpenCourse(10), 1L);
        EnrollmentCancelRequest request = new EnrollmentCancelRequest(1L);
        mockMvc.perform(post("/api/enrollments/{id}/cancel", enrollmentId)
                .contentType("application/json")
                .content(objectMapper.writeValueAsString(request)));

        // when & then
        mockMvc.perform(post("/api/enrollments/{id}/cancel", enrollmentId)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    // ---------- 내 신청 목록 조회 ----------

    @Test
    void userId로_조회하면_본인_신청_건만_200으로_반환한다() throws Exception {
        // given
        Long courseId = createOpenCourse(10);
        Long myEnrollmentId = createEnrollment(courseId, 1L);
        createEnrollment(courseId, 2L);

        // when & then
        mockMvc.perform(get("/api/enrollments").param("userId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(myEnrollmentId))
                .andExpect(jsonPath("$.data.totalElements").value(1));
    }

    @Test
    void userId_파라미터가_없으면_내_신청_목록_조회_요청이_400을_반환한다() throws Exception {
        // when & then
        mockMvc.perform(get("/api/enrollments"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void page가_음수이면_내_신청_목록_조회는_첫_페이지로_보정되어_200을_반환한다() throws Exception {
        // given
        Long courseId = createOpenCourse(10);
        Long myEnrollmentId = createEnrollment(courseId, 1L);

        // when & then
        mockMvc.perform(get("/api/enrollments").param("userId", "1").param("page", "-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.number").value(0))
                .andExpect(jsonPath("$.data.content[0].id").value(myEnrollmentId));
    }

    @Test
    void status_파라미터_없이_조회하면_전체_상태가_섞여서_200으로_반환한다() throws Exception {
        // given
        Long pendingId = createEnrollment(createOpenCourse(10), 1L);
        Long cancelledId = createEnrollment(createOpenCourse(10), 1L);
        cancelEnrollment(cancelledId, 1L);

        // when & then
        mockMvc.perform(get("/api/enrollments").param("userId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(2));
    }

    @Test
    void status가_PENDING이면_PENDING_상태의_신청_건만_200으로_반환한다() throws Exception {
        // given
        Long pendingId = createEnrollment(createOpenCourse(10), 1L);
        Long cancelledId = createEnrollment(createOpenCourse(10), 1L);
        cancelEnrollment(cancelledId, 1L);

        // when & then
        mockMvc.perform(get("/api/enrollments").param("userId", "1").param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(pendingId))
                .andExpect(jsonPath("$.data.content[0].status").value("PENDING"));
    }

    @Test
    void status가_CANCELLED이면_취소된_신청_건만_200으로_반환한다() throws Exception {
        // given
        createEnrollment(createOpenCourse(10), 1L);
        Long cancelledId = createEnrollment(createOpenCourse(10), 1L);
        cancelEnrollment(cancelledId, 1L);

        // when & then
        mockMvc.perform(get("/api/enrollments").param("userId", "1").param("status", "CANCELLED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(cancelledId))
                .andExpect(jsonPath("$.data.content[0].status").value("CANCELLED"));
    }

    @Test
    void 존재하지_않는_status_값이면_내_신청_목록_조회_요청이_400을_반환한다() throws Exception {
        // when & then
        mockMvc.perform(get("/api/enrollments").param("userId", "1").param("status", "INVALID_STATUS"))
                .andExpect(status().isBadRequest());
    }
}
