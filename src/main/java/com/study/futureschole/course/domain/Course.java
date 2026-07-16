package com.study.futureschole.course.domain;

import com.study.futureschole.common.exception.InvalidCoursePeriodException;
import com.study.futureschole.common.exception.InvalidStateTransitionException;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Getter
@NoArgsConstructor
public class Course {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String title;
    private String description;
    private BigDecimal price;
    private int capacity;
    private int currentCount;
    private LocalDate startDate;
    private LocalDate endDate;

    @Enumerated(EnumType.STRING)
    private CourseStatus status;

    private Long creatorId;

    public static Course create(String title, String description, BigDecimal price, int capacity,
                                 LocalDate startDate, LocalDate endDate, Long creatorId) {
        if (startDate.isBefore(LocalDate.now())) {
            throw new InvalidCoursePeriodException("시작일은 과거일 수 없습니다");
        }
        if (endDate.isBefore(startDate)) {
            throw new InvalidCoursePeriodException("종료일은 시작일보다 빠를 수 없습니다");
        }

        Course course = new Course();
        course.title = title;
        course.description = description;
        course.price = price;
        course.capacity = capacity;
        course.currentCount = 0;
        course.startDate = startDate;
        course.endDate = endDate;
        course.creatorId = creatorId;
        course.status = CourseStatus.DRAFT;
        return course;
    }

    public void open() {
        if (status != CourseStatus.DRAFT) {
            throw new InvalidStateTransitionException("DRAFT 상태에서만 OPEN으로 전환할 수 있습니다");
        }
        this.status = CourseStatus.OPEN;
    }

    // CLOSED는 강사가 직접 닫거나(수동), 강의 시작일이 도래했을 때(배치)만 발생한다.
    // 정원이 차도 자동으로 닫히지 않는다 — 정원 초과분은 대기열(WAITLISTED)로 받고, CLOSED 되면 신청을 받지 않도록 구현
    public void close() {
        if (status != CourseStatus.OPEN) {
            throw new InvalidStateTransitionException("OPEN 상태에서만 마감할 수 있습니다");
        }
        this.status = CourseStatus.CLOSED;
    }

    public void increaseCurrentCount() {
        this.currentCount++;
    }

    public void decreaseCurrentCount() {
        this.currentCount--;
    }

    public boolean isOwnedBy(Long userId) {
        return creatorId.equals(userId);
    }

    public boolean isOpen() {
        return status == CourseStatus.OPEN;
    }
}
