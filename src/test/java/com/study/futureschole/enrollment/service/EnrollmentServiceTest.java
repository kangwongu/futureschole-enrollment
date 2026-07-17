package com.study.futureschole.enrollment.service;

import com.study.futureschole.common.exception.AccessDeniedException;
import com.study.futureschole.common.exception.DuplicateEnrollmentException;
import com.study.futureschole.common.exception.EntityNotFoundException;
import com.study.futureschole.common.exception.InvalidStateTransitionException;
import com.study.futureschole.course.domain.Course;
import com.study.futureschole.course.repository.CourseRepository;
import com.study.futureschole.enrollment.domain.Enrollment;
import com.study.futureschole.enrollment.domain.EnrollmentStatus;
import com.study.futureschole.enrollment.dto.EnrollmentResponse;
import com.study.futureschole.enrollment.repository.EnrollmentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class EnrollmentServiceTest {

    @Autowired
    private EnrollmentService enrollmentService;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    private Course newDraftCourse(int capacity) {
        return Course.create("스프링 입문", "설명", BigDecimal.valueOf(10_000), capacity,
                LocalDate.now(), LocalDate.now().plusDays(30), 1L);
    }

    private Course newOpenCourse(int capacity) {
        Course course = newDraftCourse(capacity);
        course.open();
        return course;
    }

    @Test
    void OPEN_상태이고_정원이_남은_강의에_신청하면_PENDING으로_저장되고_강의_currentCount가_증가한다() {
        // given
        Long courseId = courseRepository.save(newOpenCourse(10)).getId();

        // when
        Long enrollmentId = enrollmentService.create(courseId, 1L);

        // then
        Enrollment saved = enrollmentRepository.findById(enrollmentId).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(EnrollmentStatus.PENDING);
        assertThat(courseRepository.findById(courseId).orElseThrow().getCurrentCount()).isEqualTo(1);
    }

    @Test
    void 존재하지_않는_강의에_신청하면_EntityNotFoundException이_발생한다() {
        // when & then
        assertThatThrownBy(() -> enrollmentService.create(999L, 1L))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("강의를 찾을 수 없습니다: 999");
    }

    @Test
    void DRAFT_상태인_강의에_신청하면_InvalidStateTransitionException이_발생한다() {
        // given
        Long courseId = courseRepository.save(newDraftCourse(10)).getId();

        // when & then
        assertThatThrownBy(() -> enrollmentService.create(courseId, 1L))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessage("모집 중인 강의가 아닙니다");
    }

    @Test
    void 정원이_가득_찬_강의에_신청하면_WAITLISTED_상태로_저장된다() {
        // given
        Long courseId = courseRepository.save(newOpenCourse(1)).getId();
        enrollmentService.create(courseId, 1L);

        // when
        Long waitlistedId = enrollmentService.create(courseId, 2L);

        // then
        assertThat(enrollmentRepository.findById(waitlistedId).orElseThrow().getStatus())
                .isEqualTo(EnrollmentStatus.WAITLISTED);
    }

    @Test
    void PENDING_상태로_이미_신청한_강의에_같은_유저가_다시_신청하면_DuplicateEnrollmentException이_발생한다() {
        // given
        Long courseId = courseRepository.save(newOpenCourse(10)).getId();
        enrollmentService.create(courseId, 1L);

        // when & then
        assertThatThrownBy(() -> enrollmentService.create(courseId, 1L))
                .isInstanceOf(DuplicateEnrollmentException.class)
                .hasMessage("이미 신청한 강의입니다");
    }

    @Test
    void 정원이_가득_찬_강의에_이미_신청한_유저가_다시_신청하면_정원_초과가_아니라_DuplicateEnrollmentException이_발생한다() {
        // given
        Long courseId = courseRepository.save(newOpenCourse(1)).getId();
        enrollmentService.create(courseId, 1L);

        // when & then
        assertThatThrownBy(() -> enrollmentService.create(courseId, 1L))
                .isInstanceOf(DuplicateEnrollmentException.class)
                .hasMessage("이미 신청한 강의입니다");
    }

    @Test
    void 신청을_취소한_강의는_같은_유저가_재신청할_수_있다() {
        // given
        Long courseId = courseRepository.save(newOpenCourse(10)).getId();
        Long firstEnrollmentId = enrollmentService.create(courseId, 1L);
        Enrollment first = enrollmentRepository.findById(firstEnrollmentId).orElseThrow();
        first.cancel(LocalDateTime.now());
        enrollmentRepository.save(first);

        // when
        Long secondEnrollmentId = enrollmentService.create(courseId, 1L);

        // then
        assertThat(secondEnrollmentId).isNotEqualTo(firstEnrollmentId);
        assertThat(enrollmentRepository.findById(secondEnrollmentId).orElseThrow().getStatus())
                .isEqualTo(EnrollmentStatus.PENDING);
    }

    // ---------- 취소 ----------

    @Test
    void PENDING_상태의_수강_신청을_취소하면_CANCELLED로_전환되고_강의_정원이_반환된다() {
        // given
        Long courseId = courseRepository.save(newOpenCourse(10)).getId();
        Long enrollmentId = enrollmentService.create(courseId, 1L);

        // when
        enrollmentService.cancel(enrollmentId, 1L);

        // then
        assertThat(enrollmentRepository.findById(enrollmentId).orElseThrow().getStatus())
                .isEqualTo(EnrollmentStatus.CANCELLED);
        assertThat(courseRepository.findById(courseId).orElseThrow().getCurrentCount()).isEqualTo(0);
    }

    @Test
    void CONFIRMED_상태의_수강_신청을_취소하면_CANCELLED로_전환되고_강의_정원이_반환된다() {
        // given
        Long courseId = courseRepository.save(newOpenCourse(10)).getId();
        Long enrollmentId = enrollmentService.create(courseId, 1L);
        Enrollment enrollment = enrollmentRepository.findById(enrollmentId).orElseThrow();
        enrollment.confirm();
        enrollmentRepository.save(enrollment);

        // when
        enrollmentService.cancel(enrollmentId, 1L);

        // then
        assertThat(enrollmentRepository.findById(enrollmentId).orElseThrow().getStatus())
                .isEqualTo(EnrollmentStatus.CANCELLED);
        assertThat(courseRepository.findById(courseId).orElseThrow().getCurrentCount()).isEqualTo(0);
    }

    @Test
    void 존재하지_않는_수강_신청을_취소하면_EntityNotFoundException이_발생한다() {
        // when & then
        assertThatThrownBy(() -> enrollmentService.cancel(999L, 1L))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("수강 신청 내역을 찾을 수 없습니다: 999");
    }

    @Test
    void 본인이_아닌_유저가_취소를_시도하면_EntityNotFoundException이_발생한다() {
        // given
        Long courseId = courseRepository.save(newOpenCourse(10)).getId();
        Long enrollmentId = enrollmentService.create(courseId, 1L);

        // when & then
        // id+userId를 함께 조회 조건으로 쓰기 때문에, 존재하지 않는 신청 건과 남의 신청 건을 구분하지 않는다
        assertThatThrownBy(() -> enrollmentService.cancel(enrollmentId, 2L))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("수강 신청 내역을 찾을 수 없습니다: " + enrollmentId);
    }

    @Test
    void 이미_CANCELLED된_수강_신청을_다시_취소하면_InvalidStateTransitionException이_발생한다() {
        // given
        Long courseId = courseRepository.save(newOpenCourse(10)).getId();
        Long enrollmentId = enrollmentService.create(courseId, 1L);
        enrollmentService.cancel(enrollmentId, 1L);

        // when & then
        assertThatThrownBy(() -> enrollmentService.cancel(enrollmentId, 1L))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessage("PENDING/CONFIRMED/WAITLISTED 상태에서만 취소할 수 있습니다");
    }

    @Test
    void 정원이_찬_강의에서_PENDING_신청을_취소하면_대기_1순위가_PENDING으로_승격된다() {
        // given
        Long courseId = courseRepository.save(newOpenCourse(1)).getId();
        Long pendingId = enrollmentService.create(courseId, 1L);
        Long waitlistedId = enrollmentService.create(courseId, 2L);

        // when
        enrollmentService.cancel(pendingId, 1L);

        // then
        assertThat(enrollmentRepository.findById(waitlistedId).orElseThrow().getStatus())
                .isEqualTo(EnrollmentStatus.PENDING);
        assertThat(courseRepository.findById(courseId).orElseThrow().getCurrentCount()).isEqualTo(1);
    }

    @Test
    void 대기자가_여러_명일_때_취소하면_id가_가장_작은_대기자가_승격된다() {
        // given
        Long courseId = courseRepository.save(newOpenCourse(1)).getId();
        Long pendingId = enrollmentService.create(courseId, 1L);
        Long firstWaitlistedId = enrollmentService.create(courseId, 2L);
        Long secondWaitlistedId = enrollmentService.create(courseId, 3L);

        // when
        enrollmentService.cancel(pendingId, 1L);

        // then
        assertThat(enrollmentRepository.findById(firstWaitlistedId).orElseThrow().getStatus())
                .isEqualTo(EnrollmentStatus.PENDING);
        assertThat(enrollmentRepository.findById(secondWaitlistedId).orElseThrow().getStatus())
                .isEqualTo(EnrollmentStatus.WAITLISTED);
    }

    @Test
    void 대기자가_없는_강의에서_취소하면_승격_없이_강의_정원만_차감된다() {
        // given
        Long courseId = courseRepository.save(newOpenCourse(10)).getId();
        Long enrollmentId = enrollmentService.create(courseId, 1L);

        // when
        enrollmentService.cancel(enrollmentId, 1L);

        // then
        assertThat(courseRepository.findById(courseId).orElseThrow().getCurrentCount()).isEqualTo(0);
    }

    @Test
    void CLOSED_상태의_강의에서_취소하면_대기자가_있어도_승격되지_않고_정원만_차감된다() {
        // given
        Long courseId = courseRepository.save(newOpenCourse(1)).getId();
        Long pendingId = enrollmentService.create(courseId, 1L);
        Long waitlistedId = enrollmentService.create(courseId, 2L);
        courseRepository.findById(courseId).orElseThrow().close();

        // when
        enrollmentService.cancel(pendingId, 1L);

        // then
        assertThat(enrollmentRepository.findById(waitlistedId).orElseThrow().getStatus())
                .isEqualTo(EnrollmentStatus.WAITLISTED);
        assertThat(courseRepository.findById(courseId).orElseThrow().getCurrentCount()).isEqualTo(0);
    }

    @Test
    void WAITLISTED_상태의_신청을_취소하면_좌석_반환이나_승격이_일어나지_않는다() {
        // given
        Long courseId = courseRepository.save(newOpenCourse(1)).getId();
        enrollmentService.create(courseId, 1L);
        Long waitlistedId = enrollmentService.create(courseId, 2L);

        // when
        enrollmentService.cancel(waitlistedId, 2L);

        // then
        assertThat(enrollmentRepository.findById(waitlistedId).orElseThrow().getStatus())
                .isEqualTo(EnrollmentStatus.CANCELLED);
        assertThat(courseRepository.findById(courseId).orElseThrow().getCurrentCount()).isEqualTo(1);
    }

    // ---------- 내 신청 목록 조회 ----------

    @Test
    void 신청_내역이_있으면_본인_신청_건만_목록으로_조회된다() {
        // given
        Long courseId = courseRepository.save(newOpenCourse(10)).getId();
        Long myEnrollmentId = enrollmentService.create(courseId, 1L);
        enrollmentService.create(courseId, 2L);

        // when
        Page<EnrollmentResponse> result = enrollmentService.readMyList(1L, null, PageRequest.of(0, 10));

        // then
        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).id()).isEqualTo(myEnrollmentId);
        assertThat(result.getContent().get(0).status()).isEqualTo(EnrollmentStatus.PENDING);
    }

    @Test
    void 신청_내역이_없으면_빈_목록이_조회된다() {
        // when
        Page<EnrollmentResponse> result = enrollmentService.readMyList(1L, null, PageRequest.of(0, 10));

        // then
        assertThat(result.getContent()).isEmpty();
        assertThat(result.getTotalElements()).isZero();
    }

    @Test
    void 여러_건을_신청하면_가장_최근에_신청한_건부터_내림차순으로_조회된다() {
        // given
        Long firstCourseId = courseRepository.save(newOpenCourse(10)).getId();
        Long secondCourseId = courseRepository.save(newOpenCourse(10)).getId();
        Long firstEnrollmentId = enrollmentService.create(firstCourseId, 1L);
        Long secondEnrollmentId = enrollmentService.create(secondCourseId, 1L);

        // when
        Page<EnrollmentResponse> result = enrollmentService.readMyList(1L, null,
                PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "id")));

        // then
        assertThat(result.getContent()).hasSize(2);
        assertThat(result.getContent().get(0).id()).isEqualTo(secondEnrollmentId);
        assertThat(result.getContent().get(1).id()).isEqualTo(firstEnrollmentId);
    }

    @Test
    void 두_번째_페이지를_요청하면_그_다음_신청_건들이_조회된다() {
        // given
        Long firstCourseId = courseRepository.save(newOpenCourse(10)).getId();
        Long secondCourseId = courseRepository.save(newOpenCourse(10)).getId();
        Long thirdCourseId = courseRepository.save(newOpenCourse(10)).getId();
        enrollmentService.create(firstCourseId, 1L);
        Long secondEnrollmentId = enrollmentService.create(secondCourseId, 1L);
        enrollmentService.create(thirdCourseId, 1L);

        // when
        Page<EnrollmentResponse> result = enrollmentService.readMyList(1L, null,
                PageRequest.of(1, 1, Sort.by(Sort.Direction.DESC, "id")));

        // then
        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).id()).isEqualTo(secondEnrollmentId);
        assertThat(result.getTotalElements()).isEqualTo(3);
        assertThat(result.getTotalPages()).isEqualTo(3);
    }

    @Test
    void status가_없으면_전체_상태의_신청_건이_섞여서_조회된다() {
        // given
        Long courseId = courseRepository.save(newOpenCourse(10)).getId();
        Long pendingId = enrollmentService.create(courseId, 1L);
        Long anotherCourseId = courseRepository.save(newOpenCourse(10)).getId();
        Long cancelledId = enrollmentService.create(anotherCourseId, 1L);
        enrollmentService.cancel(cancelledId, 1L);

        // when
        Page<EnrollmentResponse> result = enrollmentService.readMyList(1L, null, PageRequest.of(0, 10));

        // then
        assertThat(result.getContent()).hasSize(2);
        assertThat(result.getContent())
                .extracting(EnrollmentResponse::id)
                .containsExactlyInAnyOrder(pendingId, cancelledId);
    }

    @Test
    void status가_PENDING이면_PENDING_상태의_신청_건만_조회된다() {
        // given
        Long courseId = courseRepository.save(newOpenCourse(10)).getId();
        Long pendingId = enrollmentService.create(courseId, 1L);
        Long anotherCourseId = courseRepository.save(newOpenCourse(10)).getId();
        Long cancelledId = enrollmentService.create(anotherCourseId, 1L);
        enrollmentService.cancel(cancelledId, 1L);

        // when
        Page<EnrollmentResponse> result = enrollmentService.readMyList(1L, EnrollmentStatus.PENDING, PageRequest.of(0, 10));

        // then
        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).id()).isEqualTo(pendingId);
    }

    @Test
    void status가_CANCELLED이면_취소된_신청_건만_조회된다() {
        // given
        Long courseId = courseRepository.save(newOpenCourse(10)).getId();
        enrollmentService.create(courseId, 1L);
        Long anotherCourseId = courseRepository.save(newOpenCourse(10)).getId();
        Long cancelledId = enrollmentService.create(anotherCourseId, 1L);
        enrollmentService.cancel(cancelledId, 1L);

        // when
        Page<EnrollmentResponse> result = enrollmentService.readMyList(1L, EnrollmentStatus.CANCELLED, PageRequest.of(0, 10));

        // then
        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).id()).isEqualTo(cancelledId);
    }

    @Test
    void status가_WAITLISTED이면_대기열_신청_건만_조회된다() {
        // given
        Long courseId = courseRepository.save(newOpenCourse(1)).getId();
        enrollmentService.create(courseId, 2L);
        Long waitlistedId = enrollmentService.create(courseId, 1L);

        // when
        Page<EnrollmentResponse> result = enrollmentService.readMyList(1L, EnrollmentStatus.WAITLISTED, PageRequest.of(0, 10));

        // then
        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).id()).isEqualTo(waitlistedId);
    }

    @Test
    void 해당_status의_신청_건이_없으면_빈_목록이_조회된다() {
        // given
        Long courseId = courseRepository.save(newOpenCourse(10)).getId();
        enrollmentService.create(courseId, 1L);

        // when
        Page<EnrollmentResponse> result = enrollmentService.readMyList(1L, EnrollmentStatus.CANCELLED, PageRequest.of(0, 10));

        // then
        assertThat(result.getContent()).isEmpty();
        assertThat(result.getTotalElements()).isZero();
    }

    @Test
    void status_필터를_적용해도_본인_신청_건만_조회된다() {
        // given
        Long courseId = courseRepository.save(newOpenCourse(10)).getId();
        Long myEnrollmentId = enrollmentService.create(courseId, 1L);
        enrollmentService.create(courseId, 2L);

        // when
        Page<EnrollmentResponse> result = enrollmentService.readMyList(1L, EnrollmentStatus.PENDING, PageRequest.of(0, 10));

        // then
        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).id()).isEqualTo(myEnrollmentId);
    }

    // ---------- 크리에이터 수강생 목록 조회 ----------

    @Test
    void 강의_생성자가_본인_강의의_수강생_목록을_조회하면_전체_신청_내역을_반환한다() {
        // given
        Long courseId = courseRepository.save(newOpenCourse(10)).getId();
        Long firstEnrollmentId = enrollmentService.create(courseId, 1L);
        Long secondEnrollmentId = enrollmentService.create(courseId, 2L);

        // when
        Page<EnrollmentResponse> result = enrollmentService.readByCourse(courseId, 1L,
                PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "id")));

        // then
        assertThat(result.getContent()).hasSize(2);
        assertThat(result.getContent().get(0).id()).isEqualTo(secondEnrollmentId);
        assertThat(result.getContent().get(1).id()).isEqualTo(firstEnrollmentId);
    }

    @Test
    void 강의_생성자가_아닌_유저가_수강생_목록_조회를_요청하면_AccessDeniedException이_발생한다() {
        // given
        Long courseId = courseRepository.save(newOpenCourse(10)).getId();

        // when & then
        assertThatThrownBy(() -> enrollmentService.readByCourse(courseId, 2L, PageRequest.of(0, 10)))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("본인이 등록한 강의의 수강생만 조회할 수 있습니다");
    }

    @Test
    void 존재하지_않는_강의의_수강생_목록을_조회하면_EntityNotFoundException이_발생한다() {
        // when & then
        assertThatThrownBy(() -> enrollmentService.readByCourse(999L, 1L, PageRequest.of(0, 10)))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("강의를 찾을 수 없습니다: 999");
    }
}
