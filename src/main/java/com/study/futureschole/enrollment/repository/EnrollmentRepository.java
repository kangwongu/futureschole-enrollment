package com.study.futureschole.enrollment.repository;

import com.study.futureschole.enrollment.domain.Enrollment;
import com.study.futureschole.enrollment.domain.EnrollmentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {

    // CANCELLED가 아니면 중복 신청으로 본다 (재신청은 취소 후에만 허용)
    boolean existsByCourseIdAndUserIdAndStatusNot(Long courseId, Long userId, EnrollmentStatus status);

    // 정렬 기본값(id DESC)은 컨트롤러의 @PageableDefault 참고 — appliedAt은 정렬 기준으로 부적합(§7.9와 동일한 이유)
    Page<Enrollment> findByUserId(Long userId, Pageable pageable);

    Page<Enrollment> findByCourseId(Long courseId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT e 
        FROM Enrollment e 
        WHERE e.id = :id 
        AND e.userId = :userId
    """)
    Optional<Enrollment> findByIdAndUserIdForUpdate(@Param("id") Long id, @Param("userId") Long userId);
}
