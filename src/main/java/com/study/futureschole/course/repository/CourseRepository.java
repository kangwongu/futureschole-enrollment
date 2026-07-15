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
     * flushAutomatically로 이 벌크 UPDATE 전에 영속성 컨텍스트의 대기 중인 변경을 먼저 반영하고,
     * clearAutomatically로 UPDATE 이후 컨텍스트를 비워 벌크 업데이트 결과가 1차 캐시에 가려지지 않게 한다.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
        UPDATE Course c
        SET c.currentCount = c.currentCount + 1
        WHERE c.id = :courseId
        AND c.currentCount < c.capacity
    """)
    int tryReserveSeat(@Param("courseId") Long courseId);
}
