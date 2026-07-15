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

    /**
     * 원자적 조건부 감소. tryReserveSeat()와 대칭되는 취소 시 정원 반환용 쿼리.
     * AND 절은 currentCount가 0 밑으로 내려가는 것을 막는 방어적 가드다.
     *
     * 같은 강의를 여러 사람이 비슷한 시점에 취소하면 여러 트랜잭션이 동시에 같은 Course row의
     * currentCount를 감소시킬 수 있다. 엔티티를 읽어와 자바에서 감소시킨 뒤 저장하는 방식이었다면
     * 락 없이는 두 트랜잭션이 같은 값을 읽고 감소분 하나를 유실(lost update)할 수 있어,
     * tryReserveSeat()와 동일하게 원자적 UPDATE로 구현한다.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
        UPDATE Course c
        SET c.currentCount = c.currentCount - 1
        WHERE c.id = :courseId
        AND c.currentCount > 0
    """)
    int releaseSeat(@Param("courseId") Long courseId);
}
