package com.study.futureschole.course.repository;

import com.study.futureschole.course.domain.Course;
import com.study.futureschole.course.domain.CourseStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CourseRepository extends JpaRepository<Course, Long> {

    List<Course> findByStatus(CourseStatus status);

    /**
     * 원자적 조건부 증가.
     * 반환값 = affected rows. 0이면 정원 초과 → 호출부에서 예외를 던져야 롤백된다.
     *
     * AND 절이 정원을 초과하는 것을 막는다.
     */
    @Modifying(clearAutomatically = true)
    @Query("""
        UPDATE Course c
        SET c.currentCount = c.currentCount + 1
        WHERE c.id = :courseId
        AND c.currentCount < c.capacity
    """)
    int tryReserveSeat(@Param("courseId") Long courseId);
}
