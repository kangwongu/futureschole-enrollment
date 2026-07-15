package com.study.futureschole.enrollment.service;

import com.study.futureschole.common.exception.CapacityExceededException;
import com.study.futureschole.common.exception.DuplicateEnrollmentException;
import com.study.futureschole.common.exception.EntityNotFoundException;
import com.study.futureschole.common.exception.InvalidStateTransitionException;
import com.study.futureschole.course.domain.Course;
import com.study.futureschole.course.repository.CourseRepository;
import com.study.futureschole.enrollment.domain.Enrollment;
import com.study.futureschole.enrollment.domain.EnrollmentStatus;
import com.study.futureschole.enrollment.repository.EnrollmentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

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
    void 정원이_가득_찬_강의에_신청하면_CapacityExceededException이_발생한다() {
        // given
        Long courseId = courseRepository.save(newOpenCourse(1)).getId();
        enrollmentService.create(courseId, 1L);

        // when & then
        assertThatThrownBy(() -> enrollmentService.create(courseId, 2L))
                .isInstanceOf(CapacityExceededException.class)
                .hasMessage("정원이 초과되었습니다");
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
        first.cancel();
        enrollmentRepository.save(first);

        // when
        Long secondEnrollmentId = enrollmentService.create(courseId, 1L);

        // then
        assertThat(secondEnrollmentId).isNotEqualTo(firstEnrollmentId);
        assertThat(enrollmentRepository.findById(secondEnrollmentId).orElseThrow().getStatus())
                .isEqualTo(EnrollmentStatus.PENDING);
    }
}
