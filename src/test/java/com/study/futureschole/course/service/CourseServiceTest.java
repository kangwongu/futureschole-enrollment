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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class CourseServiceTest {

    @Autowired
    private CourseService courseService;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private UserRepository userRepository;

    private Course newDraftCourse() {
        return Course.create("스프링 입문", "설명", BigDecimal.valueOf(10_000), 30,
                LocalDate.now(), LocalDate.now().plusDays(30), 1L);
    }

    @Test
    void 강의_등록을_요청하면_저장하고_생성된_id를_반환한다() {
        // given
        Long creatorId = userRepository.save(User.create("김강사", UserRole.CREATOR)).getId();
        CourseCreateRequest request = new CourseCreateRequest("스프링 입문", "설명",
                BigDecimal.valueOf(10_000), 30, LocalDate.now(), LocalDate.now().plusDays(30), creatorId);

        // when
        Long id = courseService.create(request);

        // then
        assertThat(courseRepository.findById(id)).isPresent();
    }

    @Test
    void CREATOR가_아닌_유저가_강의_등록을_요청하면_AccessDeniedException이_발생한다() {
        // given
        Long classmateId = userRepository.save(User.create("이수강", UserRole.CLASSMATE)).getId();
        CourseCreateRequest request = new CourseCreateRequest("스프링 입문", "설명",
                BigDecimal.valueOf(10_000), 30, LocalDate.now(), LocalDate.now().plusDays(30), classmateId);

        // when & then
        assertThatThrownBy(() -> courseService.create(request))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("CREATOR 권한을 가진 유저만 강의를 등록할 수 있습니다");
    }

    @Test
    void 존재하지_않는_유저_id로_강의_등록을_요청하면_EntityNotFoundException이_발생한다() {
        // given
        CourseCreateRequest request = new CourseCreateRequest("스프링 입문", "설명",
                BigDecimal.valueOf(10_000), 30, LocalDate.now(), LocalDate.now().plusDays(30), 999L);

        // when & then
        assertThatThrownBy(() -> courseService.create(request))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("유저를 찾을 수 없습니다: 999");
    }

    @Test
    void status가_없으면_전체_강의_목록을_조회한다() {
        // given
        courseRepository.save(newDraftCourse());
        courseRepository.save(newDraftCourse());

        // when
        List<CourseResponse> result = courseService.readList(null);

        // then
        assertThat(result).hasSize(2);
    }

    @Test
    void status가_있으면_해당_상태의_강의만_조회한다() {
        // given
        Course openCourse = newDraftCourse();
        openCourse.open();
        courseRepository.save(openCourse);
        courseRepository.save(newDraftCourse());

        // when
        List<CourseResponse> result = courseService.readList(CourseStatus.OPEN);

        // then
        assertThat(result).hasSize(1);
        assertThat(result.get(0).status()).isEqualTo(CourseStatus.OPEN);
    }

    @Test
    void 존재하는_강의_id로_조회하면_강의_정보를_반환한다() {
        // given
        Course saved = courseRepository.save(newDraftCourse());

        // when
        CourseResponse response = courseService.readDetail(saved.getId());

        // then
        assertThat(response.title()).isEqualTo("스프링 입문");
    }

    @Test
    void 존재하지_않는_강의_id로_조회하면_EntityNotFoundException이_발생한다() {
        // when & then
        assertThatThrownBy(() -> courseService.readDetail(999L))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("강의를 찾을 수 없습니다: 999");
    }

    @Test
    void DRAFT_상태의_강의를_OPEN으로_전이하면_강의_상태가_OPEN으로_바뀐다() {
        // given
        Course saved = courseRepository.save(newDraftCourse());

        // when
        courseService.updateStatus(saved.getId(), CourseStatus.OPEN, 1L);

        // then
        assertThat(courseRepository.findById(saved.getId()).orElseThrow().getStatus())
                .isEqualTo(CourseStatus.OPEN);
    }

    @Test
    void OPEN_상태의_강의를_다시_OPEN으로_전이하면_예외가_발생한다() {
        // given
        Course openCourse = newDraftCourse();
        openCourse.open();
        Course saved = courseRepository.save(openCourse);

        // when & then
        assertThatThrownBy(() -> courseService.updateStatus(saved.getId(), CourseStatus.OPEN, 1L))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessage("DRAFT 상태에서만 OPEN으로 전환할 수 있습니다");
    }

    @Test
    void DRAFT로_전이를_요청하면_예외가_발생한다() {
        // given
        Course saved = courseRepository.save(newDraftCourse());

        // when & then
        assertThatThrownBy(() -> courseService.updateStatus(saved.getId(), CourseStatus.DRAFT, 1L))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessage("DRAFT로 전환할 수 없습니다");
    }

    @Test
    void 존재하지_않는_강의_id로_상태_전이를_요청하면_EntityNotFoundException이_발생한다() {
        // when & then
        assertThatThrownBy(() -> courseService.updateStatus(999L, CourseStatus.OPEN, 1L))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("강의를 찾을 수 없습니다: 999");
    }

    @Test
    void 강의_생성자가_아닌_유저가_상태_변경을_요청하면_AccessDeniedException이_발생한다() {
        // given
        Course saved = courseRepository.save(newDraftCourse());

        // when & then
        assertThatThrownBy(() -> courseService.updateStatus(saved.getId(), CourseStatus.OPEN, 2L))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("본인이 등록한 강의만 상태를 변경할 수 있습니다");
    }
}
