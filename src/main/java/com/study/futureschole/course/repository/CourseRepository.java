package com.study.futureschole.course.repository;

import com.study.futureschole.course.domain.Course;
import com.study.futureschole.course.domain.CourseStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CourseRepository extends JpaRepository<Course, Long> {

    List<Course> findByStatus(CourseStatus status);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
        UPDATE Course c
        SET c.currentCount = c.currentCount + 1
        WHERE c.id = :courseId
        AND c.currentCount < c.capacity
    """)
    int tryReserveSeat(@Param("courseId") Long courseId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Course c WHERE c.id = :courseId")
    Optional<Course> findByIdForUpdate(@Param("courseId") Long courseId);
}
