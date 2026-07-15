package com.study.futureschole.enrollment.repository;

import com.study.futureschole.enrollment.domain.Enrollment;
import com.study.futureschole.enrollment.domain.EnrollmentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {

    // CANCELLED가 아니면 중복 신청으로 본다 (재신청은 취소 후에만 허용)
    boolean existsByCourseIdAndUserIdAndStatusNot(Long courseId, Long userId, EnrollmentStatus status);

    // appliedAt은 동시 신청 시 값이 같아지거나 역전될 수 있어 정렬 기준으로 부적합(§7.9와 동일한 이유) — id(IDENTITY)로 최신순 정렬
    List<Enrollment> findByUserIdOrderByIdDesc(Long userId);

    List<Enrollment> findByCourseIdOrderByIdDesc(Long courseId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT e 
        FROM Enrollment e 
        WHERE e.id = :id 
        AND e.userId = :userId
    """)
    Optional<Enrollment> findByIdAndUserIdForUpdate(@Param("id") Long id, @Param("userId") Long userId);
}
