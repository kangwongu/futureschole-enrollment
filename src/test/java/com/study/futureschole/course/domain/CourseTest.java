package com.study.futureschole.course.domain;

import com.study.futureschole.common.exception.InvalidStateTransitionException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CourseTest {

    private Course newDraftCourse() {
        return Course.create("스프링 입문", "설명", BigDecimal.valueOf(10_000), 30,
                LocalDate.now(), LocalDate.now().plusDays(30), 1L);
    }

    @Test
    void 강의를_생성하면_DRAFT_상태이고_수강자는_0이다() {
        // given & when
        Course course = newDraftCourse();

        // then
        assertThat(course.getStatus()).isEqualTo(CourseStatus.DRAFT);
        assertThat(course.getCurrentCount()).isEqualTo(0);
    }

    @Test
    void DRAFT_상태에서_open을_호출하면_강의_상태가_OPEN으로_전환된다() {
        // given
        Course course = newDraftCourse();

        // when
        course.open();

        // then
        assertThat(course.getStatus()).isEqualTo(CourseStatus.OPEN);
    }

    @Test
    void DRAFT가_아닌_상태에서_open을_호출하면_예외가_발생한다() {
        // given
        Course course = newDraftCourse();
        course.open();

        // when & then
        assertThatThrownBy(course::open)
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessage("DRAFT 상태에서만 OPEN으로 전환할 수 있습니다");
    }

    @Test
    void OPEN_상태에서_close를_호출하면_강의_상태가_CLOSED로_전환된다() {
        // given
        Course course = newDraftCourse();
        course.open();

        // when
        course.close();

        // then
        assertThat(course.getStatus()).isEqualTo(CourseStatus.CLOSED);
    }

    @Test
    void OPEN이_아닌_상태에서_close를_호출하면_예외가_발생한다() {
        // given
        Course course = newDraftCourse();

        // when & then
        assertThatThrownBy(course::close)
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessage("OPEN 상태에서만 마감할 수 있습니다");
    }
}
