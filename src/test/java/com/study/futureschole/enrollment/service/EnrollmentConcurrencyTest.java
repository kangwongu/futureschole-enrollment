package com.study.futureschole.enrollment.service;

import com.study.futureschole.common.exception.DuplicateEnrollmentException;
import com.study.futureschole.common.exception.InvalidStateTransitionException;
import com.study.futureschole.course.domain.Course;
import com.study.futureschole.course.repository.CourseRepository;
import com.study.futureschole.enrollment.domain.Enrollment;
import com.study.futureschole.enrollment.domain.EnrollmentStatus;
import com.study.futureschole.enrollment.repository.EnrollmentRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 스레드별 변경이 실제로 커밋돼야 검증이 의미 있으므로 이 클래스에는 @Transactional을 걸지 않는다
 * (걸면 스레드별 변경이 서로 안 보이고 테스트 종료 후 롤백되어 정원 초과 검증이 무의미해진다).
 * 대신 각 테스트가 만든 데이터는 @AfterEach에서 직접 정리한다.
 */
@SpringBootTest
class EnrollmentConcurrencyTest {

    @Autowired
    private EnrollmentService enrollmentService;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @AfterEach
    void tearDown() {
        enrollmentRepository.deleteAll();
        courseRepository.deleteAll();
    }

    private Long saveOpenCourse(int capacity) {
        Course course = Course.create("스프링 동시성 입문", "설명", BigDecimal.valueOf(10_000), capacity,
                LocalDate.now(), LocalDate.now().plusDays(30), 1L);
        course.open();
        return courseRepository.save(course).getId();
    }

    @Test
    void 정원이_20명인_강의에_200명이_동시에_신청하면_전원_성공하고_20명은_PENDING_180명은_WAITLISTED로_저장된다() throws InterruptedException {
        // given
        Long courseId = saveOpenCourse(20);

        int requestCount = 200;
        ExecutorService executorService = Executors.newFixedThreadPool(10); // 스레드 풀 10개로 동시 처리 가정
        CountDownLatch startLatch = new CountDownLatch(1);            // 모든 스레드를 한 번에 출발시키기 위한 래치
        CountDownLatch doneLatch = new CountDownLatch(requestCount);  // 200건이 전부 끝날 때까지 대기하기 위한 래치
        AtomicInteger successCount = new AtomicInteger();

        // when
        for (long userId = 1; userId <= requestCount; userId++) {
            long applicantId = userId;
            executorService.submit(() -> {
                try {
                    startLatch.await();  // 모든 스레드가 동시에 create()를 호출하도록
                    enrollmentService.create(courseId, applicantId);
                    successCount.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }
        startLatch.countDown();  // 탕! 200개 요청 동시 출발
        doneLatch.await();
        executorService.shutdown();

        // then
        assertThat(successCount.get()).isEqualTo(requestCount);
        assertThat(courseRepository.findById(courseId).orElseThrow().getCurrentCount()).isEqualTo(20);
        List<Enrollment> enrollments = enrollmentRepository.findAll();
        assertThat(enrollments).hasSize(requestCount);
        assertThat(enrollments.stream().filter(e -> e.getStatus() == EnrollmentStatus.PENDING).count()).isEqualTo(20);
        assertThat(enrollments.stream().filter(e -> e.getStatus() == EnrollmentStatus.WAITLISTED).count()).isEqualTo(180);
    }

    @Test
    void 정원과_동일한_인원이_동시에_신청하면_전원_성공하고_정원을_넘기지_않는다() throws InterruptedException {
        // given
        Long courseId = saveOpenCourse(20);

        int requestCount = 20;  // 정원과 정확히 같은 인원만 동시에 신청
        ExecutorService executorService = Executors.newFixedThreadPool(10);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(requestCount);
        AtomicInteger successCount = new AtomicInteger();

        // when
        for (long userId = 1; userId <= requestCount; userId++) {
            long applicantId = userId;
            executorService.submit(() -> {
                try {
                    startLatch.await();
                    enrollmentService.create(courseId, applicantId);
                    successCount.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }
        startLatch.countDown();
        doneLatch.await();
        executorService.shutdown();

        // then
        assertThat(successCount.get()).isEqualTo(requestCount);
        assertThat(courseRepository.findById(courseId).orElseThrow().getCurrentCount()).isEqualTo(20);
        assertThat(enrollmentRepository.findAll()).hasSize(20);
    }

    @Test
    void 같은_유저가_같은_강의에_동시에_여러_번_신청해도_1건만_성공하고_나머지는_중복_신청으로_실패한다() throws InterruptedException {
        // given
        // 짧은 시간에 동시에 클릭 된 경우
        Long courseId = saveOpenCourse(50);
        Long applicantId = 1L;

        int requestCount = 30;
        ExecutorService executorService = Executors.newFixedThreadPool(10);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(requestCount);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger duplicateCount = new AtomicInteger();

        // when
        for (int i = 0; i < requestCount; i++) {
            executorService.submit(() -> {
                try {
                    startLatch.await();
                    enrollmentService.create(courseId, applicantId);
                    successCount.incrementAndGet();
                } catch (DuplicateEnrollmentException e) {
                    duplicateCount.incrementAndGet();  // 중복 신청은 이 시나리오에서 정상적으로 예상된 결과
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }
        startLatch.countDown();
        doneLatch.await();
        executorService.shutdown();

        // then
        assertThat(successCount.get()).isEqualTo(1);
        assertThat(duplicateCount.get()).isEqualTo(requestCount - 1);
        // 중복으로 걸린 요청들은 tryReserveSeat로 늘려놨던 currentCount도 롤백돼야 하므로 1이어야 한다
        assertThat(courseRepository.findById(courseId).orElseThrow().getCurrentCount()).isEqualTo(1);
        assertThat(enrollmentRepository.findAll()).hasSize(1);
    }

    @Test
    void 정원이_20명인_강의에_20명이_신청한_뒤_전원이_동시에_취소하면_전부_성공하고_currentCount가_0으로_돌아온다() throws InterruptedException {
        // given
        Long courseId = saveOpenCourse(20);
        int requestCount = 20;
        List<Long> enrollmentIds = new ArrayList<>();
        for (long userId = 1; userId <= requestCount; userId++) {
            enrollmentIds.add(enrollmentService.create(courseId, userId));
        }

        ExecutorService executorService = Executors.newFixedThreadPool(10);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(requestCount);
        AtomicInteger successCount = new AtomicInteger();

        // when
        for (int i = 0; i < requestCount; i++) {
            long enrollmentId = enrollmentIds.get(i);
            long userId = i + 1;
            executorService.submit(() -> {
                try {
                    startLatch.await();
                    enrollmentService.cancel(enrollmentId, userId);
                    successCount.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }
        startLatch.countDown();
        doneLatch.await();
        executorService.shutdown();

        // then
        // releaseSeat()가 원자적 UPDATE가 아니라 엔티티를 읽어와 자바에서 감소시키는 방식이었다면,
        // 동시에 취소가 몰릴 때 일부 감소분이 유실(lost update)돼 currentCount가 0보다 커질 수 있다.
        assertThat(successCount.get()).isEqualTo(requestCount);
        assertThat(courseRepository.findById(courseId).orElseThrow().getCurrentCount()).isEqualTo(0);
    }

    @Test
    void 같은_신청_건을_동시에_여러_번_취소해도_1건만_성공하고_currentCount는_한_번만_감소한다() throws InterruptedException {
        // given
        // 짧은 시간에 취소 버튼이 동시에 여러 번 클릭된 경우
        Long courseId = saveOpenCourse(10);
        Long enrollmentId = enrollmentService.create(courseId, 1L);

        int requestCount = 30;
        ExecutorService executorService = Executors.newFixedThreadPool(10);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(requestCount);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger invalidStateCount = new AtomicInteger();

        // when
        for (int i = 0; i < requestCount; i++) {
            executorService.submit(() -> {
                try {
                    startLatch.await();
                    enrollmentService.cancel(enrollmentId, 1L);
                    successCount.incrementAndGet();
                } catch (InvalidStateTransitionException e) {
                    invalidStateCount.incrementAndGet();  // 이미 취소된 건 재취소는 이 시나리오에서 정상적으로 예상된 결과
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }
        startLatch.countDown();
        doneLatch.await();
        executorService.shutdown();

        // then
        assertThat(successCount.get()).isEqualTo(1);
        assertThat(invalidStateCount.get()).isEqualTo(requestCount - 1);
        assertThat(courseRepository.findById(courseId).orElseThrow().getCurrentCount()).isEqualTo(0);
    }

    @Test
    void 정원이_20명인_강의에서_PENDING_20명이_동시에_취소하면_대기자_상위_20명만_중복_없이_승격된다() throws InterruptedException {
        // given
        Long courseId = saveOpenCourse(20);
        int pendingCount = 20;
        int waitlistedCount = 30;

        List<Long> pendingEnrollmentIds = new ArrayList<>();
        for (long userId = 1; userId <= pendingCount; userId++) {
            pendingEnrollmentIds.add(enrollmentService.create(courseId, userId));
        }
        // 정원이 이미 찬 뒤라 여기서부터는 전부 대기열로 들어간다
        List<Long> waitlistedEnrollmentIds = new ArrayList<>();
        for (long userId = pendingCount + 1; userId <= pendingCount + waitlistedCount; userId++) {
            waitlistedEnrollmentIds.add(enrollmentService.create(courseId, userId));
        }

        ExecutorService executorService = Executors.newFixedThreadPool(10);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(pendingCount);
        AtomicInteger successCount = new AtomicInteger();

        // when
        // PENDING 20명이 동시에 취소
        for (int i = 0; i < pendingCount; i++) {
            long enrollmentId = pendingEnrollmentIds.get(i);
            long userId = i + 1;
            executorService.submit(() -> {
                try {
                    startLatch.await();
                    enrollmentService.cancel(enrollmentId, userId);
                    successCount.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }
        startLatch.countDown();
        doneLatch.await();
        executorService.shutdown();

        // then
        assertThat(successCount.get()).isEqualTo(pendingCount);
        assertThat(courseRepository.findById(courseId).orElseThrow().getCurrentCount()).isEqualTo(pendingCount);

        // 대기열에서 승격한 인원들
        List<Long> expectedPromotedIds = waitlistedEnrollmentIds.subList(0, pendingCount);
        // 대기열에 남아있는 인원들
        List<Long> expectedStillWaitingIds = waitlistedEnrollmentIds.subList(pendingCount, waitlistedCount);

        long promotedCount = enrollmentRepository.findAllById(expectedPromotedIds).stream()
                .filter(e -> e.getStatus() == EnrollmentStatus.PENDING)
                .count();
        assertThat(promotedCount).isEqualTo(pendingCount);

        long stillWaitlistedCount = enrollmentRepository.findAllById(expectedStillWaitingIds).stream()
                .filter(e -> e.getStatus() == EnrollmentStatus.WAITLISTED)
                .count();
        assertThat(stillWaitlistedCount).isEqualTo(waitlistedCount - pendingCount);

        // 전체 기준으로도 정확히 pendingCount 명만 PENDING인지 확인해 중복 승격 여부를 재차 검증한다
        long totalPendingAfter = enrollmentRepository.findAll().stream()
                .filter(e -> e.getStatus() == EnrollmentStatus.PENDING)
                .count();
        assertThat(totalPendingAfter).isEqualTo(pendingCount);
    }
}
