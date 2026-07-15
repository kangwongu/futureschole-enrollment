package com.study.futureschole.course.controller;

import tools.jackson.databind.ObjectMapper;
import com.study.futureschole.course.domain.CourseStatus;
import com.study.futureschole.course.dto.CourseCreateRequest;
import com.study.futureschole.course.dto.CourseStatusUpdateRequest;
import com.study.futureschole.user.domain.User;
import com.study.futureschole.user.domain.UserRole;
import com.study.futureschole.user.repository.UserRepository;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CourseControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    private Long createCreatorId() {
        return userRepository.save(User.create("김강사", UserRole.CREATOR)).getId();
    }

    private CourseCreateRequest newRequest(BigDecimal price, int capacity) {
        return new CourseCreateRequest("스프링 입문", "설명", price, capacity,
                LocalDate.now(), LocalDate.now().plusDays(30), createCreatorId());
    }

    private Long createCourse(Long creatorId) throws Exception {
        CourseCreateRequest request = new CourseCreateRequest("스프링 입문", "설명",
                BigDecimal.valueOf(10_000), 30, LocalDate.now(), LocalDate.now().plusDays(30), creatorId);
        MvcResult result = mockMvc.perform(post("/api/classes")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("data").asLong();
    }

    private Long createCourse() throws Exception {
        return createCourse(createCreatorId());
    }

    // ---------- title ----------

    @Test
    void title이_null이면_강의_등록_요청이_400을_반환한다() throws Exception {
        // given
        CourseCreateRequest request = new CourseCreateRequest(null, "설명",
                BigDecimal.valueOf(10_000), 30, LocalDate.now(), LocalDate.now().plusDays(30), 1L);

        // when & then
        mockMvc.perform(post("/api/classes")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void title이_빈_문자열이면_강의_등록_요청이_400을_반환한다() throws Exception {
        // given
        CourseCreateRequest request = new CourseCreateRequest("", "설명",
                BigDecimal.valueOf(10_000), 30, LocalDate.now(), LocalDate.now().plusDays(30), 1L);

        // when & then
        mockMvc.perform(post("/api/classes")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void title이_공백만_있으면_강의_등록_요청이_400을_반환한다() throws Exception {
        // given
        CourseCreateRequest request = new CourseCreateRequest("   ", "설명",
                BigDecimal.valueOf(10_000), 30, LocalDate.now(), LocalDate.now().plusDays(30), 1L);

        // when & then
        mockMvc.perform(post("/api/classes")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    // ---------- description (제약 없음) ----------

    @Test
    void description이_null이어도_강의_등록_요청이_201을_반환한다() throws Exception {
        // given
        CourseCreateRequest request = new CourseCreateRequest("스프링 입문", null,
                BigDecimal.valueOf(10_000), 30, LocalDate.now(), LocalDate.now().plusDays(30), createCreatorId());

        // when & then
        mockMvc.perform(post("/api/classes")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());
    }

    // ---------- price ----------

    @Test
    void price가_null이면_강의_등록_요청이_400을_반환한다() throws Exception {
        // given
        CourseCreateRequest request = new CourseCreateRequest("스프링 입문", "설명",
                null, 30, LocalDate.now(), LocalDate.now().plusDays(30), 1L);

        // when & then
        mockMvc.perform(post("/api/classes")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void price가_음수면_강의_등록_요청이_400을_반환한다() throws Exception {
        // given
        CourseCreateRequest request = newRequest(BigDecimal.valueOf(-100), 30);

        // when & then
        mockMvc.perform(post("/api/classes")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void price가_0이면_강의_등록_요청이_400을_반환한다() throws Exception {
        // given
        CourseCreateRequest request = newRequest(BigDecimal.ZERO, 30);

        // when & then
        mockMvc.perform(post("/api/classes")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void price가_0_01이면_강의_등록_요청이_201을_반환한다() throws Exception {
        // given
        CourseCreateRequest request = newRequest(BigDecimal.valueOf(0.01), 30);

        // when & then
        mockMvc.perform(post("/api/classes")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());
    }

    // ---------- capacity ----------

    @Test
    void capacity가_음수면_강의_등록_요청이_400을_반환한다() throws Exception {
        // given
        CourseCreateRequest request = newRequest(BigDecimal.valueOf(10_000), -1);

        // when & then
        mockMvc.perform(post("/api/classes")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void capacity가_0이면_강의_등록_요청이_400을_반환한다() throws Exception {
        // given
        CourseCreateRequest request = newRequest(BigDecimal.valueOf(10_000), 0);

        // when & then
        mockMvc.perform(post("/api/classes")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void capacity가_1이면_강의_등록_요청이_201을_반환한다() throws Exception {
        // given
        CourseCreateRequest request = newRequest(BigDecimal.valueOf(10_000), 1);

        // when & then
        mockMvc.perform(post("/api/classes")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());
    }

    // ---------- startDate / endDate ----------

    @Test
    void startDate가_null이면_강의_등록_요청이_400을_반환한다() throws Exception {
        // given
        CourseCreateRequest request = new CourseCreateRequest("스프링 입문", "설명",
                BigDecimal.valueOf(10_000), 30, null, LocalDate.now().plusDays(30), 1L);

        // when & then
        mockMvc.perform(post("/api/classes")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void endDate가_null이면_강의_등록_요청이_400을_반환한다() throws Exception {
        // given
        CourseCreateRequest request = new CourseCreateRequest("스프링 입문", "설명",
                BigDecimal.valueOf(10_000), 30, LocalDate.now(), null, 1L);

        // when & then
        mockMvc.perform(post("/api/classes")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    // ---------- creatorId ----------

    @Test
    void creatorId가_null이면_강의_등록_요청이_400을_반환한다() throws Exception {
        // given
        CourseCreateRequest request = new CourseCreateRequest("스프링 입문", "설명",
                BigDecimal.valueOf(10_000), 30, LocalDate.now(), LocalDate.now().plusDays(30), null);

        // when & then
        mockMvc.perform(post("/api/classes")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void CREATOR가_아닌_유저가_강의_등록을_요청하면_400을_반환한다() throws Exception {
        // given
        Long classmateId = userRepository.save(User.create("이수강", UserRole.CLASSMATE)).getId();
        CourseCreateRequest request = new CourseCreateRequest("스프링 입문", "설명",
                BigDecimal.valueOf(10_000), 30, LocalDate.now(), LocalDate.now().plusDays(30), classmateId);

        // when & then
        mockMvc.perform(post("/api/classes")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    // ---------- CourseStatusUpdateRequest.status ----------

    @Test
    void status가_null이면_상태_전이_요청이_400을_반환한다() throws Exception {
        // given
        Long courseId = createCourse();

        // when & then
        mockMvc.perform(put("/api/classes/{id}/status", courseId)
                        .contentType("application/json")
                        .content("{\"status\":null,\"userId\":1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void status가_유효한_값이면_상태_전이_요청이_200을_반환한다() throws Exception {
        // given
        Long creatorId = createCreatorId();
        Long courseId = createCourse(creatorId);
        CourseStatusUpdateRequest request = new CourseStatusUpdateRequest(CourseStatus.OPEN, creatorId);

        // when & then
        mockMvc.perform(put("/api/classes/{id}/status", courseId)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());
    }

    // ---------- CourseStatusUpdateRequest.userId ----------

    @Test
    void userId가_null이면_상태_전이_요청이_400을_반환한다() throws Exception {
        // given
        Long courseId = createCourse();

        // when & then
        mockMvc.perform(put("/api/classes/{id}/status", courseId)
                        .contentType("application/json")
                        .content("{\"status\":\"OPEN\",\"userId\":null}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 강의_생성자가_아닌_유저가_상태_전이를_요청하면_400을_반환한다() throws Exception {
        // given
        Long courseId = createCourse();
        Long otherUserId = createCreatorId();
        CourseStatusUpdateRequest request = new CourseStatusUpdateRequest(CourseStatus.OPEN, otherUserId);

        // when & then
        mockMvc.perform(put("/api/classes/{id}/status", courseId)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    // ---------- 수강생 목록 조회 ----------

    @Test
    void 강의_생성자가_수강생_목록을_조회하면_200을_반환한다() throws Exception {
        // given
        Long creatorId = createCreatorId();
        Long courseId = createCourse(creatorId);

        // when & then
        mockMvc.perform(get("/api/classes/{id}/enrollments", courseId).param("userId", String.valueOf(creatorId)))
                .andExpect(status().isOk());
    }

    @Test
    void 강의_생성자가_아닌_유저가_수강생_목록_조회를_요청하면_400을_반환한다() throws Exception {
        // given
        Long courseId = createCourse();
        Long otherUserId = createCreatorId();

        // when & then
        mockMvc.perform(get("/api/classes/{id}/enrollments", courseId).param("userId", String.valueOf(otherUserId)))
                .andExpect(status().isBadRequest());
    }
}
