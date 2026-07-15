# 테스트 작성 가이드

## 1. given-when-then

테스트 본문을 `// given` / `// when` / `// then` 주석으로 구간을 나눈다. 상태 변화가 없는 단순 생성 검증처럼 given과 when이 사실상 같은 줄인 경우 `// given & when`으로 합쳐도 된다.

```java
@Test
void PENDING_상태에서_수강을_취소하면_CANCELLED로_전환되고_cancelledAt이_채워진다() {
    // given
    Enrollment enrollment = Enrollment.create(1L, 1L);
    LocalDateTime before = LocalDateTime.now();

    // when
    enrollment.cancel();

    // then
    LocalDateTime after = LocalDateTime.now();
    assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.CANCELLED);
    assertThat(enrollment.getCancelledAt()).isBetween(before, after);
}
```

## 2. AssertJ만 쓴다

JUnit5 기본 `assertEquals`/`assertTrue` 대신 `org.assertj.core.api.Assertions`의 `assertThat`/`assertThatThrownBy`를 쓴다.

- 값 검증: `assertThat(x).isEqualTo(y)`
- 예외 검증: `assertThatThrownBy(course::open).isInstanceOf(InvalidStateTransitionException.class).hasMessage("DRAFT 상태에서만 OPEN으로 전환할 수 있습니다")`
- 시간 값 검증: 호출 전후로 `LocalDateTime.now()`를 찍어 `isBetween(before, after)`로 확인 (inclusive라는 점 주의)

## 3. 테스트 메서드명은 도메인 언어로 쓴 시나리오 문장

메서드명 자체가 하나의 명세가 되도록, **상태/이벤트/결과를 도메인 용어 그대로** 나열한 한글 문장으로 짓는다. 패턴: `[사전 상태]에서_[행동]하면_[결과 상태]로_전환되고_[부수효과]`

- 좋은 예: `PENDING_상태에서_수강을_취소하면_CANCELLED로_전환되고_cancelledAt이_채워진다`
- 좋은 예: `DRAFT가_아닌_상태에서_open을_호출하면_예외가_발생한다`
- 지양: `testCancel()`, `cancel_shouldWork()` 같이 구현 동작만 가리키고 어떤 상태·규칙을 검증하는지 이름만으로 알 수 없는 메서드명

같은 이유로 given 데이터도 `Course.create("스프링 입문", "설명", ...)`처럼 실제로 있을 법한 강의명을 쓰지, `"test"`, `"foo"` 같은 무의미한 문자열을 쓰지 않는다.

## 4. given은 정적 팩토리로만 준비한다

엔티티에 setter가 없으므로(`common` 컨벤션), given 단계는 항상 `Course.create(...)`, `Enrollment.create(...)` 같은 정적 팩토리 메서드로 객체를 만들고, 상태를 특정 시점으로 옮기고 싶으면 `course.open()`처럼 도메인 메서드를 실제로 호출해서 만든다. 리플렉션이나 필드 직접 접근으로 상태를 조작하지 않는다.

```java
private Course newDraftCourse() {
    return Course.create("스프링 입문", "설명", BigDecimal.valueOf(10_000), 30,
            LocalDate.now(), LocalDate.now().plusDays(30), 1L);
}
```

반복해서 쓰는 given 준비는 위처럼 `private` 헬퍼로 뽑아도 된다.

## 5. 한 테스트는 한 가지 규칙만 검증한다

`CourseTest`처럼 "정상 전이 1개 + 그 전이가 막히는 경우 1개"를 각각 별도 `@Test`로 쪼갠다 (`open()` 성공 케이스와 `open()`이 막히는 케이스를 한 테스트에 같이 넣지 않음).

## 6. 실행

- 전체: `./gradlew test`
- 단일 클래스: `./gradlew test --tests "com.study.futureschole.패키지.클래스명"`
- 단일 메서드: `./gradlew test --tests "com.study.futureschole.패키지.클래스명.메서드명"`

## 7. 레이어별 테스트 전략

| 레이어 | 도구 | 이유 |
|---|---|---|
| 도메인(엔티티 상태 전이) | 순수 단위테스트 (`CourseTest`, `EnrollmentTest`, `UserTest`) | 1~6번 컨벤션 그대로 |
| 서비스(비즈니스 로직) | `@SpringBootTest` + 실제 H2 (`CourseServiceTest`) | Mockito로 리포지토리를 mock하면 `findByStatus` 같은 파생 쿼리가 실제로 맞게 동작하는지 검증이 안 되고, `IDENTITY` 전략이라 id setter가 없는 엔티티에 mock으로 id를 채워 흉내내기도 마땅치 않다. H2 기동 비용이 낮고(앱 전체 기동도 ~3초) 같은 테스트 실행 안에서 `CourseControllerTest`와 컨텍스트가 캐시·재사용되므로, 실제 DB까지 태워서 검증하는 쪽을 택한다. |
| 컨트롤러(HTTP 응답 코드, DTO 검증 경계값) | `@SpringBootTest` + `@AutoConfigureMockMvc` (`CourseControllerTest`) | 실제 HTTP 요청/응답으로 검증. **DTO를 `jakarta.validation.Validator`로 따로 단위테스트하지 않는다** — 실무에서 안 쓰는 방식이라 지양, 반드시 컨트롤러를 통해 검증 |

## 8. 서비스 통합테스트(`@SpringBootTest`) 작성법

- `@Autowired`로 실제 서비스와 리포지토리를 주입받는다(mock 없음). `@Transactional`을 클래스에 걸어 테스트마다 롤백한다.
- given 단계에서 필요한 엔티티는 `courseRepository.save(...)`로 실제 저장한다.
- then 단계에서 부작용(상태 변화 등)은 서비스 리턴값이 아니라 **리포지토리로 다시 조회해서** 확인한다 — 실제 DB에 반영됐는지까지 보는 게 목적이라, 메모리에 들고 있던 객체 참조를 재사용하지 않는다.

```java
@SpringBootTest
@Transactional
class CourseServiceTest {

    @Autowired
    private CourseService courseService;

    @Autowired
    private CourseRepository courseRepository;

    @Test
    void 강의_등록을_요청하면_저장하고_생성된_id를_반환한다() {
        // given
        CourseCreateRequest request = new CourseCreateRequest(...);

        // when
        Long id = courseService.create(request);

        // then
        assertThat(courseRepository.findById(id)).isPresent();
    }

    @Test
    void DRAFT_상태의_강의를_OPEN으로_전이하면_강의_상태가_OPEN으로_바뀐다() {
        // given
        Course saved = courseRepository.save(newDraftCourse());

        // when
        courseService.updateStatus(saved.getId(), CourseStatus.OPEN);

        // then
        assertThat(courseRepository.findById(saved.getId()).orElseThrow().getStatus())
                .isEqualTo(CourseStatus.OPEN);
    }
}
```

## 9. 컨트롤러 경계값 테스트(MockMvc) 작성법

- `@SpringBootTest` + `@AutoConfigureMockMvc` + `@Transactional`(테스트마다 롤백)로 실제 H2까지 태운다.
- `@Valid`가 걸린 DTO 필드마다 **무효/유효 경계를 쌍으로** 검증한다 — null/0/음수처럼 막혀야 하는 값과, 그 바로 위의 최소 유효값(`capacity=1`, `price=0.01` 등)을 같이 테스트해서 "막혀야 할 지점"과 "통과해야 할 지점"을 모두 확인한다.
- 제약이 없는 필드(`description` 등)도 null이어도 통과한다는 걸 한 번은 명시적으로 검증한다.
- 응답 바디를 깊게 파싱하지 않고 `status().isBadRequest()`/`isCreated()`/`isNoContent()` 등 상태 코드 위주로 확인한다.

```java
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CourseControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void capacity가_0이면_강의_등록_요청이_400을_반환한다() throws Exception {
        // given
        CourseCreateRequest request = newRequest(BigDecimal.valueOf(10_000), 0);

        // when & then
        mockMvc.perform(post("/api/classes")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }
}
```

## 10. Jackson 3 주의사항 (Spring Boot 4.1.0)

Spring Boot 4.1.0은 HTTP 메시지 컨버터로 Jackson 3(`tools.jackson.*`)을 쓴다. 테스트에서 `ObjectMapper`를 `@Autowired`로 주입받을 때 `com.fasterxml.jackson.databind.ObjectMapper`를 import하면 해당 타입의 빈이 없어서 `NoSuchBeanDefinitionException`이 난다. 반드시 `tools.jackson.databind.ObjectMapper`를 import해야 한다.
