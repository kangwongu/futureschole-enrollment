# 테스트 작성 가이드

현재까지 작성된 `CourseTest`/`EnrollmentTest`/`UserTest`에서 실제로 쓰고 있는 스타일을 정리한 것. 새 테스트를 쓸 때 이 컨벤션을 따른다.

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
