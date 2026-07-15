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

### 초기 시드 데이터

`./gradlew bootRun`으로 앱을 띄우면 `src/main/resources/data.sql`이 스키마 생성 직후 자동 실행되어 아래 데이터가 미리 채워집니다. H2가 인메모리 DB라 앱을 껐다 켜면 매번 다시 시딩됩니다.

- 강사(CREATOR) 2명(id 1~2), 수강생(CLASSMATE) 15명(id 3~17)
- 강의(Course) 4개, 각각 다른 상태/정원 시나리오:

  | id | 상태 | 정원/현재인원 | 시나리오 |
  |---|---|---|---|
  | 1 | OPEN | 5 / 5 | 정원이 꽉 찬 강의 → 신청 시 `CAPACITY_EXCEEDED` |
  | 2 | OPEN | 5 / 0 | 정원이 남아있는 강의 → 신청 성공 |
  | 3 | DRAFT | 5 / 0 | 아직 오픈 전인 강의 → 신청 시 `INVALID_STATE_TRANSITION` |
  | 4 | CLOSED | 15 / 12 | 모집이 만료된 강의 → 신청 시 `INVALID_STATE_TRANSITION` |

- 강의1은 수강생(id 3~7) 5명이 이미 `CONFIRMED`로 수강 중인 상태로 시딩되어 있어(정원 5/5와 정합), 별도 신청 없이 바로 "이미 수강 중" 시나리오를 확인할 수 있습니다.
- `./gradlew test`로 테스트를 돌릴 때는 이 시드 데이터가 로드되지 않습니다(`src/test/resources/application.yml`의 `spring.sql.init.mode: never`) — 각 테스트는 given 단계에서 직접 데이터를 준비합니다.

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

### 취소한 수강 신청은 재신청 가능

요구사항에 명시되어 있지는 않지만, 신청을 취소(CANCELLED)한 수강자가 같은 강의에 다시 신청할 수 있어야 한다고 판단해 그렇게 구현했습니다. 취소는 "신청 의사 철회"일 뿐 "그 강의에 대한 신청 자격 영구 상실"로 볼 근거가 없고, 마음이 바뀌어 다시 듣고 싶어진 수강자를 막을 이유가 없다고 봤습니다. 그래서 동일 유저 중복 신청 방지 검사는 "CANCELLED가 아닌 신청이 이미 있는가"만 확인하도록 구현했고(아래 "동일 유저의 중복 신청 방지" 참고), CANCELLED 상태는 검사 대상에서 제외됩니다. `EnrollmentServiceTest`에 취소 후 재신청이 정상적으로 허용되는지 확인하는 테스트를 추가했습니다.

### 강의 시작일 = 종료일 허용

`startDate`와 `endDate`가 같은 값이어도 되는 것으로 해석했습니다(`CourseCreateRequest`에 둘의 대소 관계를 검증하는 제약을 걸지 않았습니다). 하루짜리 "당일치기" 강의가 있을 수 있다고 봐서, `endDate`가 `startDate`보다 반드시 이후여야 한다고 좁게 해석하지 않았습니다.

### 내 신청 목록 조회에는 CANCELLED도 포함

`GET /api/enrollments?userId=`(내 신청 목록)에서 상태로 필터링하지 않고 PENDING/CONFIRMED/CANCELLED를 전부 보여주는 것으로 해석했습니다. 요구사항에 "취소한 신청 건도 목록에 보여야 한다"는 언급은 없지만, 반대로 "취소 건은 숨겨야 한다"는 언급도 없습니다. 이 API는 "신청 목록"이 아니라 "신청 이력" 성격에 더 가깝다고 봤습니다 — `EnrollmentResponse`가 애초에 `status`와 `cancelledAt`을 노출하도록 설계돼 있는 것 자체가, 취소된 건도 상태 값으로 구분해서 보여주는 걸 전제한 것이라고 판단했습니다. 커머스/교육 플랫폼에서 마이페이지의 주문·수강 내역에 취소 건을 "취소됨" 상태로 함께 보여주는 것과 같은 관례입니다.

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

### 동일 유저의 중복 신청 방지 — 새 락 없이 원자적 UPDATE의 락을 재사용

한 유저가 같은 강의에 여러 번 신청하는 걸 막아야 했습니다(요구사항에 명시되어 있진 않지만, 상식적으로 막아야 하는 케이스). 다만 취소(CANCELLED) 후 재신청은 허용해야 하므로, "CANCELLED가 아닌 신청이 이미 있는지"를 검사해서 있으면 `DuplicateEnrollmentException`을 던지는 방식으로 구현했습니다.

이 검사도 동시에 같은 유저가 같은 강의에 두 번 요청을 보내는 상황(예: 더블클릭)에서 레이스가 생길 수 있습니다 — "중복 여부 확인" 자체는 일반 SELECT라 별도 락이 없으면 두 요청이 동시에 "중복 아님"을 보고 둘 다 통과할 수 있습니다. 이걸 막기 위해 비관적 락을 새로 도입할지 고민했지만, **`tryReserveSeat()`(정원 확보용 원자적 UPDATE)가 이미 해당 `Course` row에 걸어 두는 락을 그대로 재사용**하는 쪽을 택했습니다.

- `tryReserveSeat()`는 성공(정원 확보)/실패(정원 초과) 여부와 무관하게 항상 먼저 실행합니다. 이 course row의 자리를 실제로 확보하는(성공하는) 트랜잭션은 커밋할 때까지 락을 들고 있으므로, 동시에 들어온 다른 요청은 자기 차례의 `tryReserveSeat`를 마치기 위해서라도 그 커밋을 기다릴 수밖에 없습니다.
- 그래서 **중복 신청 검사를 `tryReserveSeat()` 호출 "다음", `affected == 0`(정원 초과) 판정보다 "먼저"** 두면 한 번의 검사로 두 가지가 동시에 해결됩니다.
  - 순차적인 일반 케이스: 정원이 꽉 찬 상태에서 이미 신청한 유저가 재신청해도, 중복 검사를 정원 판정보다 먼저 하기 때문에 `CapacityExceededException`이 아니라 정확한 사유인 `DuplicateEnrollmentException`이 나갑니다.
  - 동시 더블클릭: 뒤 트랜잭션은 `tryReserveSeat` 호출 자체가 앞 트랜잭션의 커밋을 기다린 뒤에야 끝나므로, 그다음 중복 검사는 앞 트랜잭션이 저장한 `Enrollment`를 정확히 보고 걸러냅니다.
- 중복으로 걸려 예외를 던지면, 그 직전 `tryReserveSeat()`가 늘려놓은 `currentCount`도 트랜잭션 롤백으로 같이 취소됩니다(정원 초과 예외와 동일한 메커니즘).
- 처음에는 "락 잡기 전 사전 체크 + 락 잡은 후 재확인" 이렇게 두 번 검사하는 방식으로 갔었는데, `tryReserveSeat`를 항상 먼저 실행해서 판정 순서만 바꾸면 두 문제(정확한 예외 사유, 동시성 안전)를 검사 한 번으로 모두 해결할 수 있다는 걸 뒤늦게 발견하고 하나로 정리했습니다.

새 락 메커니즘을 추가하는 대신 이미 정원 제어를 위해 걸려 있는 락을 재사용했다는 점에서, 코드 복잡도를 늘리지 않고 두 가지 동시성 문제(정원 초과·중복 신청)를 하나의 장치로 해결한 셈입니다. `EnrollmentConcurrencyTest`에 이 순서가 실제로 안전한지 검증하는 동시성 테스트를 추가했습니다(같은 유저가 30번 동시 신청 → 1건만 성공).

### 결제 확정 — 단순 동기 호출 (이벤트/비동기 구조에서 되돌림)

`POST /api/enrollments/{id}/confirm`(결제 확정, PENDING→CONFIRMED)을 구현하면서 한 차례 방향을 바꿨습니다. 처음엔 "결제 확정이 원인, 수강 확정이 결과"라는 인과관계를 코드 구조로 드러내려고, `PaymentService.confirmPayment()`가 `PaymentConfirmedEvent`를 발행하고 `@Async` + `@TransactionalEventListener(AFTER_COMMIT)` 리스너가 트랜잭션 커밋 이후 별도 스레드에서 `Enrollment.confirm()`을 호출하는 이벤트 기반(비동기) 구조로 구현했습니다. 실무에서 이 구독자 자리가 Kafka 같은 메시지 큐의 컨슈머가 될 거라고 가정하고, 그 비동기 경계를 인메모리 Spring 이벤트로 흉내 낸 것이었습니다.

이후 과제 스펙 원문을 다시 확인해 보니 **"결제 확정 처리(외부 결제 시스템 연동은 불필요 — 단순 상태 변경으로 대체)"** 라고 명시되어 있었습니다. 실제 PG 연동이 없는 이상 "다른 시스템의 응답을 기다린다"거나 "실패를 별도로 보정한다" 같은, 비동기가 필요해지는 지점 자체가 없습니다. `@Async`·이벤트 발행/구독·전용 스레드풀(`AsyncConfig`)은 스펙이 명시적으로 "불필요"라고 한 것을 만들어낸 과한 구현이었다고 판단해, **이벤트/비동기 구조를 걷어내고 `PaymentService.confirmPayment()`가 검증 후 같은 트랜잭션 안에서 `Enrollment.confirm()`을 직접 호출하는 동기 구조로 되돌렸습니다.**

- **`PaymentService.confirmPayment(enrollmentId, userId)`** — 결제 확정 요청의 진입점. 신청 건 존재 여부·본인 확인 후 `Enrollment.confirm()`을 직접 호출합니다(PENDING이 아니면 `Enrollment.confirm()` 자체가 `InvalidStateTransitionException`을 던집니다). 나중에 실제 PG를 붙이게 되면 이 메서드가 웹훅 핸들러가 되고, 그 안에서 PG 응답을 검증하는 로직만 추가하면 됩니다.
- **패키지 위치**: 처음엔 "실제 로직의 주인이 결제니까 payment 패키지로 분리"하는 방향으로 갔었는데, URI(`/api/enrollments/{id}/confirm`)는 여전히 Enrollment 리소스를 가리키고, 결제 금액·수단·PG 거래ID 같은 별도 상태를 갖는 `Payment` 엔티티 자체가 아직 없어서 "독립된 feature"로 분리하기엔 이르다고 판단해 `enrollment` 패키지 안(`enrollment.service.PaymentService`)에 둡니다. 컨트롤러도 처음엔 `PaymentController`로 따로 뒀다가, 같은 패키지 안에서 굳이 클래스를 나눌 이유가 없어 `EnrollmentController`에 `paymentConfirm()` 메서드로 합쳤습니다(엔드포인트 이름은 도메인 행위를 그대로 드러내도록 `confirm`이 아니라 `paymentConfirm`으로 지음). 나중에 실제 PG 연동으로 `Payment` 엔티티가 생기면 그때 `payment` 패키지와 별도 컨트롤러로 추출하면 됩니다.
- **되돌리며 같이 정리한 것**: `PaymentConfirmedEvent`, `EnrollmentPaymentConfirmedListener`, 전용 스레드풀(`common/config/AsyncConfig.java`)을 삭제했습니다. `PaymentServiceTest`도 비동기 반영을 기다리려고 쓰던 `Awaitility`(`build.gradle` 의존성 포함)를 걷어내고 다른 서비스 테스트와 동일하게 `@Transactional` 롤백 방식으로 재작성했습니다. 동기 호출이 되면서 `EnrollmentControllerTest`에서 비동기 제약 때문에 비워뒀던 "이미 확정된 건 재확정 → 400" 시나리오도 같은 트랜잭션 안에서 바로 검증할 수 있어 테스트를 추가했습니다.

별도의 `Payment` 엔티티/테이블은 아직 없습니다(저장할 결제 데이터 자체가 없음). 나중에 결제 수단·PG 거래ID·금액을 저장해야 하면 그때 `payment` 패키지를 새로 만들어 `Payment` 엔티티와 `PaymentRepository`를 두고 `PaymentService`가 그걸 채우도록 확장하면 됩니다 — `EnrollmentService`는 건드릴 필요가 없습니다.

### 수강 취소 — 강의 상태와 무관하게 항상 허용, `releaseSeat()`로 정원 반환

`POST /api/enrollments/{id}/cancel`(PENDING/CONFIRMED→CANCELLED)은 결제 확정과 비슷한 흐름을 따르되, 본인 확인 방식은 다릅니다 — `EnrollmentService.cancel(enrollmentId, userId)`가 `EnrollmentRepository.findByIdAndUserIdForUpdate(id, userId)`로 신청 건을 조회(id와 userId를 함께 조건에 걸어 본인 확인까지 한 쿼리로 끝냄, 없으면 `EntityNotFoundException`) → `Enrollment.cancel()`(도메인 메서드가 PENDING/CONFIRMED가 아니면 `InvalidStateTransitionException`) 순으로 처리합니다. `findByIdAndUserIdForUpdate`가 비관적 락을 쓰는 이유는 아래 "동시 이중 취소 방지" 절 참고. 결제 확정 로직이 `PaymentService`로 분리된 것과 달리, 취소는 결제와 무관한 순수 Enrollment 상태 전이라 `EnrollmentService`(신청 생성과 같은 클래스)에 둡니다.

- **강의 상태(`Course.status`)와 무관하게 항상 취소 허용**: 강의가 CLOSED되어 신규 신청이 막힌 뒤라도 이미 신청한 사람은 취소할 수 있어야 한다고 판단해, `cancel()`에는 강의 상태 체크를 넣지 않았습니다. 신청(`create()`)이 `OPEN` 상태만 허용하는 것과는 의도적으로 비대칭입니다.
- **`CourseRepository.releaseSeat()`**: `tryReserveSeat()`와 대칭되는 원자적 UPDATE(`currentCount - 1`, `WHERE currentCount > 0`)로 정원을 반환합니다. 같은 벌크 UPDATE라 아래 "벌크 UPDATE와 영속성 컨텍스트" 절과 동일한 이유로 `flushAutomatically`/`clearAutomatically`를 그대로 적용했습니다. 원자적 UPDATE를 쓴 이유도 `tryReserveSeat()`와 같습니다 — 같은 강의를 여러 사람이 비슷한 시점에 취소하면 여러 트랜잭션이 동시에 같은 `Course` row의 `currentCount`를 감소시킬 수 있는데, 엔티티를 읽어와 자바에서 감소시킨 뒤 저장하는 방식(read-modify-write)은 락 없이는 두 트랜잭션이 같은 값을 읽고 감소분 하나를 유실(lost update)할 수 있습니다. `currentCount`를 증가·감소 모두 애플리케이션 레이어의 read-modify-write 없이 원자적 UPDATE로만 건드리는 규칙을 유지합니다.
- 대기열(WAITLISTED)이 아직 없는 현재 구현에서는 취소로 자리가 나도 자동으로 승격시킬 대상이 없어, `releaseSeat()` 호출 자체가 취소 처리의 끝입니다.

### 동시 이중 취소 방지 — 비관적 락

`EnrollmentConcurrencyTest`에 "같은 신청 건을 동시에 여러 번 취소"하는 테스트(더블클릭 시나리오)를 추가했다가 실제로 실패하는 걸 발견했습니다. `Enrollment.cancel()`은 `status != PENDING && status != CONFIRMED`면 예외를 던지지만, 이 체크는 그 인스턴스가 들고 있는 스냅샷 기준이라 아래처럼 동시에 두 트랜잭션이 각자 조회하면 뚫립니다.

```
스레드 A: SELECT enrollment (status=PENDING) ─┐  둘 다 아직 서로의 커밋을
스레드 B: SELECT enrollment (status=PENDING) ─┘  못 본 상태(READ_COMMITTED)
스레드 A: enrollment.cancel() → 체크 통과 → status=CANCELLED (메모리상)
스레드 B: enrollment.cancel() → 체크 통과 → status=CANCELLED (메모리상, A의 변경을 모름)
스레드 A, B 둘 다 commit 성공
```

`EnrollmentRepository.findByIdAndUserIdForUpdate(id, userId)`에 `@Lock(PESSIMISTIC_WRITE)`를 걸어 해결했습니다. 이 락을 도입할지 고민한 이유와 그럼에도 도입한 이유는 다음과 같습니다.

- **락이 막는 문제는 "따닥 이슈" 정도로 작아 보입니다**: 이 락이 잠그는 건 `id`+`userId`로 특정된 신청 건 딱 1개뿐이라, 같은 row를 동시에 두드릴 수 있는 사람은 사실상 "그 신청을 한 본인"뿐입니다. 실수로 취소 버튼을 두 번 누르는 정도가 최대치라 정원 확보(`tryReserveSeat`)처럼 여러 사용자가 같은 강의 row에 몰리는 상황과는 성격이 다릅니다.
- **동시 처리 성능에 미치는 영향도 거의 없습니다**: 락 대상이 사용자 1명의 신청 건 1개로 한정되므로, 락을 오래 들고 있어도 다른 사용자의 신청·취소·결제 확정에는 전혀 영향을 주지 않습니다. `tryReserveSeat`에서 비관적 락을 배제했던 이유(인기 강의에 수백 명이 몰려 락 대기가 누적된다)가 여기엔 애초에 적용되지 않습니다.
- **그럼에도 도입한 이유는 `currentCount`가 여러 사용자가 공유하는 값이기 때문입니다**: `Enrollment` row 자체의 경합은 사소하지만, 이 경합이 `releaseSeat()` 호출 횟수로 그대로 번집니다. 락 없이 두 요청이 동시에 통과하면 `enrollment.cancel()`도 두 번, `courseRepository.releaseSeat()`도 두 번 호출됩니다. `releaseSeat()`는 원자적 UPDATE라 그 자체는 안전하지만, "이 취소 건에 대해 한 번만 호출돼야 한다"를 보장하는 장치가 없으면 실제로 취소된 사람은 1명인데 `currentCount`(공용 자원)는 2 줄어들어 존재하지 않는 빈자리가 생깁니다. `Course` 쪽만 아무리 원자적으로 만들어도 "이 특정 취소가 이미 처리됐는지"는 `Course`가 알 방법이 없어서, 결국 `Enrollment` 쪽에도 동시성 제어가 필요합니다.
- **낙관적 락(`@Version`)도 검토했습니다**: 경합 빈도만 보면 낮아서 낙관적 락도 기술적으로 나쁘지 않은 선택입니다. 다만 (1) `Enrollment`에 동시성 제어만을 위한 `@Version` 필드를 새로 추가해야 하고, (2) 락이 깨졌을 때 나오는 `ObjectOptimisticLockingFailureException`(프레임워크 예외)을 잡아 `InvalidStateTransitionException`으로 번역하는 코드가 필요하며, (3) 무엇보다 낙관적 락에서 진 쪽은 원래 "최신 상태를 다시 읽어 재시도"하는 게 정석인데, 취소는 재시도할 이유가 없는 동작(이미 취소됐으면 그대로 실패 응답하면 끝)이라 낙관적 락의 재시도 모델과 잘 안 맞습니다. 비관적 락은 대기 후 최신 상태를 한 번에 정확히 판정해서 `enrollment.cancel()`이 그대로 올바른 예외를 던지므로, 위 세 가지 추가 비용 없이 해결됩니다.

### 벌크 UPDATE와 영속성 컨텍스트 — `flushAutomatically`/`clearAutomatically`

`tryReserveSeat()`는 JPQL 벌크 UPDATE라서 실행돼도 영속성 컨텍스트(1차 캐시)에 자동 반영되지 않습니다. 구현 중 실제로 두 가지 문제를 테스트로 발견하고 고쳤습니다.

1. **벌크 UPDATE 이후 캐시가 낡은 값을 돌려주는 문제**: 같은 트랜잭션에서 `tryReserveSeat()` 실행 후 `courseRepository.findById()`로 다시 조회하면, DB에는 반영됐지만 1차 캐시에 남아 있는 이전 엔티티(예: `currentCount=0`)를 그대로 돌려줬습니다. → `@Modifying(clearAutomatically = true)`로 벌크 UPDATE 후 컨텍스트를 비우도록 고쳤습니다.
2. **`clearAutomatically`만 켰을 때 대기 중인 변경이 유실되는 문제**: `clearAutomatically = true`는 컨텍스트를 비우기만 할 뿐 먼저 flush하지 않습니다. 그래서 벌크 UPDATE 직전에 다른 엔티티(예: 취소 처리로 상태가 바뀐 `Enrollment`)에 아직 DB에 반영되지 않은 변경이 있으면, 그 변경이 flush 없이 통째로 버려집니다(재신청 테스트에서 취소 처리가 유실되는 것으로 실제로 재현됐습니다). → `flushAutomatically = true`를 같이 켜서 벌크 UPDATE 전에 대기 중인 변경을 먼저 DB에 반영하도록 고쳤습니다.

### 내 신청 목록 조회 — URI에서는 `/me`를 빼고, 메서드명엔 `my`를 남긴 이유

`GET /api/enrollments/{id}/...`류와 짝을 맞춰 처음엔 `GET /api/enrollments/me?userId=`로 구현했습니다. 그런데 `/me`라는 이름은 보통 서버가 인증 토큰·세션에서 이미 호출자의 신원을 알고 있어서, 클라이언트가 자기 id를 따로 넘기지 않아도 되는 경우에 쓰는 관례입니다(예: GitHub API의 `/user`). 이 프로젝트는 그런 인증 메커니즘이 없어서 `userId`를 그냥 파라미터로 받는데, 그러면 서버는 그 값이 실제 호출자 본인인지 검증할 방법이 없습니다. 즉 `/me?userId=3`이든 `/enrollments?userId=3`이든 동작은 완전히 동일해서, "me"라는 이름이 실제로는 아무것도 보장해 주지 않는 상태였습니다 — 이름이 주는 기대(신원 보장)와 실제 동작이 어긋나는 셈입니다.

그래서 URI에서는 `/me`를 빼고 `GET /api/enrollments?userId=`로, `CourseController.readList`의 `?status=` 필터 패턴과 통일했습니다. 반면 서비스/컨트롤러 메서드명(`readMyList`)에는 `my`를 그대로 남겼습니다 — 이 둘은 성격이 다른 문제라고 판단했기 때문입니다.

- **URI는 클라이언트와 맺는 공개 계약**이라, `/me`라는 이름을 쓰면 "서버가 신원을 보장한다"는 기대를 클라이언트에게 심어줍니다. 이 프로젝트는 그 보장이 없으니 이름을 그렇게 쓰면 안 됩니다.
- **메서드명은 내부 구현 의도를 드러내는 도메인 언어**일 뿐이라 그런 공개 계약이 없습니다. 이 API가 실제로 하려는 일은 여전히 "호출자 자신의 신청 목록을 조회한다"는 것이고(`docs/plan.md`·`docs/todo.md`에서도 계속 "내 신청 목록"으로 부름), 그 의도 자체는 `/me` 문제와 별개로 맞는 표현입니다. `readList(status)`처럼 `Course`와 이름을 맞추는 것보다, `Enrollment` 목록 조회가 본질적으로 "한 사용자에게 종속된 개인 데이터 조회"라는 의미를 드러내는 `readMyList`가 더 정확하다고 판단했습니다.

**정렬 순서**: 최근에 신청한 건이 먼저 보이는 게 자연스럽다고 판단해, `EnrollmentRepository.findByUserIdOrderByIdDesc()`로 `id` 내림차순 정렬을 적용했습니다. `appliedAt`(타임스탬프) 대신 `id`를 기준으로 삼은 이유는 대기열 순번(§7.9)을 설계할 때와 동일합니다 — 동시에 신청이 몰리면 `appliedAt` 값이 같아지거나 순서가 역전될 수 있는 반면, `id`는 `GenerationType.IDENTITY`라 INSERT 순서를 그대로 신뢰할 수 있습니다.

## 테스트 실행 방법
## 미구현 / 제약사항

- http 응답값 부분: 성공은 `200`(조회/상태 변경)·`201`(생성) 정도로만 구분하고, 실패는 `404`(Not Found)·`409`(Conflict)·`403`(Forbidden)처럼 케이스별로 정교하게 나누지 않고 **`400`(요청 오류)과 `500`(서버 오류) 두 갈래로만 구분**하기로 했습니다. 이 과제의 채점 포인트는 동시성 제어·상태 전이 검증의 정확성이지 HTTP 상태 코드를 교과서적으로 얼마나 세밀하게 나누느냐가 아니라고 판단했고, 실패 원인은 상태 코드가 아니라 공통 응답(`ApiResponse`)의 `code`(`ErrorCode` enum)·`message`로 충분히 구분되기 때문입니다. 그래서 `EntityNotFoundException`(엔티티 없음)·`InvalidStateTransitionException`(잘못된 상태 전이)도 `404`/`409`가 아닌 `400`으로 응답하고, 예상하지 못한 서버 예외만 `500`으로 분리했습니다(`GlobalExceptionHandler`) — 여기서 더 빡세게(케이스별로) 잡고 가지는 않기로 함
- 예외 클래스 설계: `EntityNotFoundException`, `InvalidStateTransitionException`, `InvalidCoursePeriodException` 등을 상속 등으로 공통 부모를 뽑아 묶지 않고, 케이스마다 별도 클래스로 만들어 씁니다. 공통화하면 클래스 수는 줄겠지만 이 과제에서 우선순위가 높은 지점이 아니라고 판단해 깊게 고민하지 않고 케이스별로 늘리는 쪽을 택했습니다.
- PENDING 자동 만료 배치: 기한이 지난 PENDING 신청을 자동으로 취소 처리하는 배치 잡입니다. 
필요성은 확인했으나 구체 구현 방식·기한 값은 아직 미확정입니다
- 강의 시작일 도래 시 자동 CLOSED 배치: `OPEN`이면서 `startDate`가 지난 강의를 찾아 `close()`를 호출하는 배치 잡입니다. 필요성과 방식은 확정했으나 아직 구현 전입니다
- `Enrollment` 테이블 인덱스: `id`(PK) 외에 별도 인덱스가 없어 `courseId`/`userId`가 낀 조회는 전부 풀스캔입니다. `findByUserIdOrderByIdDesc`(내 신청 목록) 하나만 보면 `(userId, id)` 인덱스가 도움이 되지만, 이 테이블에서 실제로 가장 자주(신청마다, 그것도 동시성 경합 구간 안에서) 도는 건 `existsByCourseIdAndUserIdAndStatusNot`(중복 신청 체크, `courseId`+`userId` 조건)입니다. 지금 막 추가한 조회 API 하나만 보고 인덱스를 넣으면 정작 더 뜨거운 경로는 그대로 두고 모든 INSERT/UPDATE(`tryReserveSeat`/`releaseSeat`가 도는 경로 포함)에 쓰기 비용만 붙이는 셈이라 넣지 않았습니다. H2 인메모리·소규모 데이터셋인 이 과제 규모에서는 실질적 성능 문제도 없습니다. 인덱스를 넣는다면 이 테이블에 걸리는 쿼리 패턴 전체(`courseId`+`userId`, `id`+`userId`, `userId`+정렬)를 한 번에 검토해서 설계해야 할 대상으로 보고 지금은 범위 밖으로 남겨둡니다

## AI 활용 범위

이 프로젝트는 Claude Code(AI 코딩 어시스턴트)와의 대화를 통해 요구사항의 모호한 지점을 함께 짚어보고 설계 방향을 잡는 방식으로 진행했습니다.

- **AI가 한 것**: 요구사항에 명시되지 않은 지점(정원 카운트 기준, PENDING 취소, CLOSED 자동 전환/재전환 등)을 찾아 쟁점과 선택지·트레이드오프를 정리해 제시했습니다. 이후 실제 구현 단계에서는 코드 초안 작성, 리팩터링, 테스트 코드 작성을 보조하는 역할로 활용할 예정입니다.
- **직접 판단하고 검증한 것**: 표로 제시된 선택지 중 실제 채택 여부는 모두 본인이 직접 검토하고 결정했습니다(예: PENDING을 정원에 포함시키는 이유가 "오버부킹 방지"와 "PENDING 자체가 신청 의사"라는 근거를 직접 확인 후 확정, CLOSED 재전환 로직에서 "강사 의도 반영"이 빠져 있던 점을 직접 지적해 사유 구분 방식으로 보완 등). 구현된 코드는 커밋 전 직접 읽고 동작을 검증합니다.
- AI가 제시한 초안을 그대로 채택하지 않고, 빠진 시나리오(예: 취소로 자리가 남는 경우, PENDING 방치 문제)를 직접 질문하며 설계를 보완해 나갔습니다.
