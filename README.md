## 프로젝트 개요

퓨쳐스콜레 채용 코딩테스트 제출물로 구현한 강의 수강 신청 시스템 백엔드입니다. 강의(Course) 등록·조회와 수강 신청(Enrollment)의 상태 전이(PENDING→CONFIRMED→CANCELLED), 그리고 동시에 여러 명이 마지막 자리를 신청하는 상황에서의 정원 초과 방지가 핵심 과제입니다.

## 기술 스택

- Java 21, Spring Boot 4.1.0, Gradle(Groovy DSL)
- Spring Data JPA + H2(인메모리)
- Lombok
- Spring Validation(`spring-boot-starter-validation`)
- 테스트: JUnit5 + AssertJ (테스트 작성 컨벤션은 `.claude/rules/testing.md` 참고)

## 실행 방법

```bash
./gradlew bootRun
```

- 애플리케이션은 `8080` 포트(Spring Boot 기본값)로 뜹니다.
- H2 콘솔: 앱 실행 중 `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:mem:futureschole`, user: `sa`, password 없음)
- DB는 `ddl-auto: create-drop`으로 앱을 켤 때마다 스키마가 새로 생성되는 인메모리 DB라 별도 설치·마이그레이션이 필요 없습니다.

## API 목록 및 예시
## 데이터 모델 설명

### Course (강의)

| 필드 | 타입 | 설명 |
|---|---|---|
| id | Long | PK, IDENTITY |
| title | String | 강의명 |
| description | String | 설명 |
| price | BigDecimal | 가격 |
| capacity | int | 정원 |
| currentCount | int | 현재 신청 인원(PENDING+CONFIRMED 합산, 원자적 UPDATE 대상 컬럼) |
| startDate / endDate | LocalDate | 강의 시작일 / 종료일 |
| status | CourseStatus | `DRAFT → OPEN → CLOSED` |
| creatorId | Long | 강의를 만든 User의 id |

- 상태 전이는 `open()`(DRAFT→OPEN), `close()`(OPEN→CLOSED) 두 메서드로만 캡슐화되어 있고, `close()`는 강사 수동 호출과 배치 자동 호출(강의 시작일 도래)이 공유합니다. 정원 도달은 CLOSED 트리거가 아닙니다 — 자세한 이유는 아래 "설계 결정과 이유"의 CLOSED 관련 항목 참고.

### Enrollment (수강 신청)

| 필드 | 타입 | 설명 |
|---|---|---|
| id | Long | PK, IDENTITY (대기열 구현 시 신청 순번 기준) |
| courseId / userId | Long | 대상 Course / User의 id |
| status | EnrollmentStatus | `PENDING → CONFIRMED → CANCELLED` |
| appliedAt / confirmedAt / cancelledAt | LocalDateTime | 각 상태 전이 시점 |

- 상태 전이는 `confirm()`(PENDING→CONFIRMED), `cancel()`(PENDING/CONFIRMED→CANCELLED) 메서드로 캡슐화되어 있습니다.

### User

| 필드 | 타입 | 설명 |
|---|---|---|
| id | Long | PK, IDENTITY |
| name | String | 이름 |
| role | UserRole | `CREATOR`(강사) / `CLASSMATE`(수강생) |

## 요구사항 해석 및 가정

### 정원 카운트에 PENDING 포함

정원(capacity)을 계산할 때 결제 확정(CONFIRMED)뿐 아니라 결제 대기(PENDING) 상태도 포함해서 카운트하는 것으로 해석했습니다.

- **오버부킹 방지**: CONFIRMED만 카운트하면 PENDING 신청이 정원과 무관하게 무제한으로 쌓일 수 있고, 이후 다수가 한꺼번에 결제를 시도하면 실제 정원보다 훨씬 많은 인원이 확정을 노리는 상황이 생길 수 있다고 생각했습니다..
- **PENDING = 신청 의사 표시**: DB에 PENDING으로 적재된 시점에 이미 "신청"이라는 행위가 발생한 것이므로, 그 순간 자리를 확보해 주는 것이 자연스럽다고 판단했습니다.

### PENDING 취소는 기간 제한 없음

요구사항에는 "확정(CONFIRMED) 후 취소 가능, 기간 제한 있음(예: 결제 후 7일)"만 명시되어 있고, 결제 전(PENDING) 상태의 취소는 언급이 없습니다. 
PENDING은 아직 결제하지 않은 상태이므로 기간 제한 개념 자체가 맞지 않는다고 판단해, **PENDING은 기간 제한 없이 언제든 취소 가능**하도록 해석했습니다. 
CONFIRMED에만 기간 제한이 적용됩니다.

### 강의 시작일 = 종료일 허용

`startDate`와 `endDate`가 같은 값이어도 되는 것으로 해석했습니다(`CourseCreateRequest`에 둘의 대소 관계를 검증하는 제약을 걸지 않았습니다). 하루짜리 "당일치기" 강의가 있을 수 있다고 봐서, `endDate`가 `startDate`보다 반드시 이후여야 한다고 좁게 해석하지 않았습니다.

### 크리에이터/클래스메이트 구분 — 간소화된 인증

요구사항에 "인증/인가는 간략히 처리해도 무방(userId를 헤더나 파라미터로 전달하는 방식도 허용)"이라고 명시되어 있어, 별도 로그인/토큰 발급 체계 없이 User에 `role`(크리에이터/클래스메이트) 필드를 두고 userId를 헤더 또는 파라미터로 전달받는 방식으로 사용자를 식별합니다. 
동작 확인을 위해 초기 시드 데이터로 크리에이터 2명, 클래스메이트 3명을 DB에 미리 넣어둡니다.

## 설계 결정과 이유

### PENDING 방치 대응 — 자동 만료 배치

정원에 PENDING을 포함시키는 해석(위 항목)을 따르면, 결제도 취소도 하지 않고 PENDING 상태로 자리를 방치하는 경우 그 자리가 계속 묶여서 실제로 결제할 의사가 있는 다른 신청자가 자리를 못 잡을 수 있다는 리스크가 생깁니다. 
이를 보완하기 위해 PENDING에 유효기한을 두고, 배치 잡을 주기적으로 돌려 기한이 지난 PENDING을 자동으로 CANCELLED 처리해 자리를 반납시키는 방식을 검토했습니다.

### CLOSED는 두 가지 경우에만 발생 — 강사 수동 마감 또는 강의 시작일 도래

처음에는 "정원이 차면 자동으로 CLOSED, 취소로 자리가 나면 정원 때문에 자동 CLOSED된 경우만 자동으로 재오픈"하는 방식으로 설계했습니다. 이를 위해 상태 전이 메서드를 `closeByCapacity()`(정원 도달로 자동 마감)와 `closeManually()`(강사가 직접 마감)로 나누고, `reopen()`은 정원 때문에 닫힌 경우에만 허용했습니다.

하지만 이 설계에는 문제가 있었습니다.

- 강사가 스스로 `closeManually()`로 닫은 강의는 강사가 다시 열고 싶어도 `reopen()`이 막혀 있어 재오픈이 아예 불가능했습니다. "자동 재오픈을 막아야 하는 경우"와 "강사가 명시적으로 재오픈을 요청하는 경우"를 구분하지 않고 하나의 규칙으로 처리한 게 원인이었습니다.
- 정원이 차서 강의가 자동으로 CLOSED되면, 그 시점부터는 신청 자체가 막혀 대기열(WAITLISTED)에 넣을 신청조차 받을 수 없게 됩니다. "정원 도달 시 자동 CLOSED"와 "대기열" 두 결정이 동시에 성립할 수 없는 모순이었습니다.

그래서 **정원 도달로는 CLOSED가 자동 전환되지 않는 것**으로 정리했습니다. 정원이 차도 강의 상태는 계속 OPEN을 유지하고, 정원을 초과한 신청은 대기열(WAITLISTED)로 받습니다. `tryReserveSeat()`의 `WHERE currentCount < capacity` 조건이 이미 "정원 찬 뒤엔 새 확정 좌석을 안 준다"는 걸 자동으로 보장하기 때문에, 신청을 막기 위해 굳이 CLOSED로 전환할 필요가 없습니다.

대신 **CLOSED가 되는 경우를 딱 두 가지로 정했습니다.**

1. **강사가 직접 닫을 때(수동)** — 정원과 무관하게 강사가 마감 의사를 밝힌 경우
2. **강의 시작일(`startDate`)이 도래했을 때(배치로 자동)** — `OPEN: 모집 중(신청 가능)`이라는 상태 정의상, 강의가 이미 시작됐는데 계속 OPEN(모집 중)으로 남아 있으면 상태 라벨이 실제와 맞지 않습니다. 이미 계획한 "PENDING 자동 만료 배치"와 같은 방식으로, 배치 잡이 `OPEN`이면서 `startDate`가 지난 강의를 찾아 `close()`를 호출합니다.

이 두 경우는 정원 초과와 다릅니다 — 강의가 이미 시작됐거나 강사가 마감 의사를 밝혔다면 "기다렸다가 들어갈" 여지 자체가 없으므로, 대기열까지 포함해 신청을 완전히 막는 게 맞습니다. 이에 따라 `closeByCapacity()`/`reopen()`/CLOSED 사유 구분은 모두 제거하고, `Course`는 `open()`(DRAFT→OPEN)과 `close()`(OPEN→CLOSED, 강사 수동 호출과 배치의 자동 호출이 공유) 두 메서드만 갖도록 단순화했습니다.

### 정원 확보 동시성 제어 — 비관적 락 대신 원자적 UPDATE

동시에 여러 명이 마지막 자리를 신청하는 상황에서 정원을 초과하지 않도록, 두 방식을 검토했습니다.

- **비관적 락(`PESSIMISTIC_WRITE`)**: `SELECT ... FOR UPDATE`로 `Course` row를 먼저 잠근 뒤, 애플리케이션에서 정원을 확인하고 `currentCount`를 증가시킵니다.
- **원자적 UPDATE**: `UPDATE course SET current_count = current_count + 1 WHERE id = :id AND current_count < capacity`처럼 조건 확인과 증가를 SQL 한 문장으로 묶습니다. affected row가 0이면 정원 초과로 판단합니다.

**원자적 UPDATE를 선택**했습니다. 두 방식 모두 결국 같은 row에 락을 걸어 순차 처리된다는 점은 같지만, **락을 얼마나 오래 붙들고 있는지**가 다릅니다.

- 비관적 락은 `SELECT ... FOR UPDATE`로 트랜잭션 초반에 락을 잡고, 그 뒤 애플리케이션 코드(정원 체크 분기)와 `Enrollment` 저장까지 끝나야 커밋되면서 락이 풀립니다. 즉 "락 획득 ~ 커밋" 구간에 DB 왕복과 비즈니스 로직 실행 시간이 그대로 끼어 있습니다.
- 원자적 UPDATE는 "정원 체크 + 증가"가 DB 안에서 한 문장으로 끝나, 애플리케이션이 값을 읽어와 판단하고 다시 쓰는 왕복이 없습니다. 락이 걸리는 구간이 그 UPDATE 한 문장(+ 뒤이은 `Enrollment` 저장부터 커밋까지)으로 최소화됩니다.

인기 강의처럼 같은 row에 요청이 몰리는 상황일수록, 대기 중인 스레드들이 얼마나 빨리 자기 차례를 받는지는 앞사람이 락을 쥔 채로 애플리케이션 로직까지 실행하느냐에 좌우되므로, 락 점유 구간이 짧은 원자적 UPDATE 쪽이 처리량 면에서 유리하다고 판단했습니다. 낙관적 락(`@Version`)은 처음부터 배제했는데, 인기 강의는 충돌이 빈번해 재시도 비용이 누적되기 쉬운 시나리오라 이 과제의 "동시에 마지막 자리를 신청" 상황과 맞지 않다고 봤습니다.

## 테스트 실행 방법
## 미구현 / 제약사항

- http 응답값 부분: 성공은 `200`(조회/상태 변경)·`201`(생성) 정도로만 구분하고, 실패는 `404`(Not Found)·`409`(Conflict)·`403`(Forbidden)처럼 케이스별로 정교하게 나누지 않고 **`400`(요청 오류)과 `500`(서버 오류) 두 갈래로만 구분**하기로 했습니다. 이 과제의 채점 포인트는 동시성 제어·상태 전이 검증의 정확성이지 HTTP 상태 코드를 교과서적으로 얼마나 세밀하게 나누느냐가 아니라고 판단했고, 실패 원인은 상태 코드가 아니라 공통 응답(`ApiResponse`)의 `code`(`ErrorCode` enum)·`message`로 충분히 구분되기 때문입니다. 그래서 `EntityNotFoundException`(엔티티 없음)·`InvalidStateTransitionException`(잘못된 상태 전이)도 `404`/`409`가 아닌 `400`으로 응답하고, 예상하지 못한 서버 예외만 `500`으로 분리했습니다(`GlobalExceptionHandler`) — 여기서 더 빡세게(케이스별로) 잡고 가지는 않기로 함
- 예외 클래스 설계: `EntityNotFoundException`, `InvalidStateTransitionException`, `InvalidCoursePeriodException` 등을 상속 등으로 공통 부모를 뽑아 묶지 않고, 케이스마다 별도 클래스로 만들어 씁니다. 공통화하면 클래스 수는 줄겠지만 이 과제에서 우선순위가 높은 지점이 아니라고 판단해 깊게 고민하지 않고 케이스별로 늘리는 쪽을 택했습니다.
- PENDING 자동 만료 배치: 기한이 지난 PENDING 신청을 자동으로 취소 처리하는 배치 잡입니다. 
필요성은 확인했으나 구체 구현 방식·기한 값은 아직 미확정입니다
- 강의 시작일 도래 시 자동 CLOSED 배치: `OPEN`이면서 `startDate`가 지난 강의를 찾아 `close()`를 호출하는 배치 잡입니다. 필요성과 방식은 확정했으나 아직 구현 전입니다

## AI 활용 범위

이 프로젝트는 Claude Code(AI 코딩 어시스턴트)와의 대화를 통해 요구사항의 모호한 지점을 함께 짚어보고 설계 방향을 잡는 방식으로 진행했습니다.

- **AI가 한 것**: 요구사항에 명시되지 않은 지점(정원 카운트 기준, PENDING 취소, CLOSED 자동 전환/재전환 등)을 찾아 쟁점과 선택지·트레이드오프를 정리해 제시했습니다. 이후 실제 구현 단계에서는 코드 초안 작성, 리팩터링, 테스트 코드 작성을 보조하는 역할로 활용할 예정입니다.
- **직접 판단하고 검증한 것**: 표로 제시된 선택지 중 실제 채택 여부는 모두 본인이 직접 검토하고 결정했습니다(예: PENDING을 정원에 포함시키는 이유가 "오버부킹 방지"와 "PENDING 자체가 신청 의사"라는 근거를 직접 확인 후 확정, CLOSED 재전환 로직에서 "강사 의도 반영"이 빠져 있던 점을 직접 지적해 사유 구분 방식으로 보완 등). 구현된 코드는 커밋 전 직접 읽고 동작을 검증합니다.
- AI가 제시한 초안을 그대로 채택하지 않고, 빠진 시나리오(예: 취소로 자리가 남는 경우, PENDING 방치 문제)를 직접 질문하며 설계를 보완해 나갔습니다.
