## 프로젝트 개요

퓨쳐스콜레 채용 과제 제출물입니다. 강의(Course) 등록·조회와 수강 신청(Enrollment)의 상태 전이(PENDING→CONFIRMED→CANCELLED), 그리고 동시에 여러 명이 마지막 자리를 신청하는 상황에서의 정원 초과 방지가 핵심 과제입니다.

## 기술 스택

- Java 21, Spring Boot 4.1.0, Gradle(Groovy DSL)
- Spring Data JPA + H2(인메모리)
- Lombok
- Spring Validation(`spring-boot-starter-validation`)
- API 문서: springdoc-openapi(Swagger UI)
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
  | 1 | OPEN | 5 / 5 | 정원이 꽉 찬 강의 → 신청 시 대기열(WAITLISTED)로 등록 |
  | 2 | OPEN | 5 / 0 | 정원이 남아있는 강의 → 신청 성공 |
  | 3 | DRAFT | 5 / 0 | 아직 오픈 전인 강의 → 신청 시 `INVALID_STATE_TRANSITION` |
  | 4 | CLOSED | 15 / 12 | 모집이 만료된 강의 → 신청 시 `INVALID_STATE_TRANSITION` |

- 이 5건의 `confirmed_at`은 `2026-07-10`으로 고정 시딩되어 있어, 결제 확정 후 7일 취소 기간 제한에 따라 그 이후 시점에 취소를 시도하면 `CANCELLATION_PERIOD_EXPIRED`가 발생할 수 있습니다.
- `./gradlew test`로 테스트를 돌릴 때는 이 시드 데이터가 로드되지 않습니다(`src/test/resources/application.yml`의 `spring.sql.init.mode: never`) — 각 테스트는 given 단계에서 직접 데이터를 준비합니다.

## API 목록 및 예시

전체 API의 상세 요청/응답 스펙은 Swagger UI(`http://localhost:8080/api-docs`, 앱 실행 중 접속 가능)에서 확인할 수 있습니다. 아래는 엔드포인트 목록입니다.

### Course (강의)

| Method | URI | 설명 |
|---|---|---|
| POST | `/api/classes` | 강의 등록 (크리에이터만 가능) |
| GET | `/api/classes?status=` | 강의 목록 조회 (status로 필터링, 생략 시 전체) |
| GET | `/api/classes/{id}` | 강의 상세 조회 |
| PUT | `/api/classes/{id}/status` | 강의 상태 변경 (예: DRAFT→OPEN, 강의 생성자 본인만) |
| GET | `/api/classes/{id}/enrollments?userId=&page=&size=&sort=` | 수강생 목록 조회 (강의 생성자 본인만, 페이지네이션) |

### Enrollment (수강 신청)

| Method | URI | 설명 |
|---|---|---|
| POST | `/api/enrollments` | 수강 신청 (정원 초과 시 대기열(WAITLISTED) 등록) |
| POST | `/api/enrollments/{id}/confirm` | 결제 확정 (PENDING→CONFIRMED) |
| POST | `/api/enrollments/{id}/cancel` | 수강 취소 (PENDING/CONFIRMED→CANCELLED, 취소로 자리가 나면 대기열 1순위 자동 승격, 강의가 OPEN일 때만) |
| GET | `/api/enrollments?userId=&status=&page=&size=&sort=` | 내 수강 신청 목록 조회 (기본은 CANCELLED 포함 전체 이력, status로 특정 상태만 필터링 가능) |

- 인증/인가는 간소화되어 있어 `userId`를 요청 파라미터 또는 바디로 직접 전달합니다(자세한 이유는 아래 "크리에이터/클래스메이트 구분 — 간소화된 인증" 참고).
- 모든 응답은 공통 포맷 `ApiResponse`(`success`/`code`/`message`/`data`)로 감싸져 있고, 실패 시 `code`(`ErrorCode`)·`message`로 원인을 구분합니다(HTTP 상태 코드를 세분화하지 않은 이유는 아래 "미구현/제약사항" 참고).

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

### Enrollment (수강 신청)

| 필드 | 타입 | 설명 |
|---|---|---|
| id | Long | PK, IDENTITY (대기열 순번 기준) |
| courseId / userId | Long | 대상 Course / User의 id |
| status | EnrollmentStatus | `PENDING → CONFIRMED → CANCELLED`, 정원 초과 시 `WAITLISTED`로 등록되었다가 강의가 OPEN인 동안 자리가 나면 `PENDING`으로 승격(CLOSED 이후엔 승격하지 않음 — 이유는 아래 "설계 결정과 이유" 참고) |
| appliedAt / confirmedAt / cancelledAt | LocalDateTime | 각 상태 전이 시점 |


### User

| 필드 | 타입 | 설명 |
|---|---|---|
| id | Long | PK, IDENTITY |
| name | String | 이름 |
| role | UserRole | `CREATOR`(강사) / `CLASSMATE`(수강생) |

## 요구사항 해석 및 가정

**Enrollment 관련 해석**

- 정원 카운트: PENDING+CONFIRMED 합산
- PENDING 취소: 기간 제한 없음. CONFIRMED(결제 완료)에만 7일 제한 적용.
- 재신청: CANCELLED 이후 재신청 허용. 취소는 신청 자격 영구 상실이 아니라는 판단. 중복 방지 검사는 "CANCELLED가 아닌 신청 존재 여부"만 확인.
- 신청 목록 조회(GET /api/enrollments?userId=&status=): 기본은 CANCELLED 포함 전체 이력 반환. "신청 목록"이 아닌 "신청 이력" 성격으로 해석해, 결제 대기·취소 이력도 유용한 정보로 보고 기본값은 유지. 특정 상태만 보고 싶으면 status 파라미터로 선택적 필터링 가능.
- 결제 확정(confirmPayment): 강의가 OPEN 상태일 때만 허용. 신청 이후 강의가 CLOSED로 마감됐을 수 있어 확정 시점에 강의 상태를 다시 검증.
- 정원 초과 시 대기열로 이동 처리(선택 구현 항목): 수강 신청 시 정원이 이미 찼으면 예외로 거부하지 않고 WAITLISTED(대기열)로 등록. 대기 순서는 id(먼저 신청한 순) 기준 선착순이고, 취소로 자리가 나면 대기 1순위가 자동으로 PENDING 승격됨.
- 수강 취소자 발생 시, 대기열에서 승격: 취소 자체는 허용하지만, 이후 대기열 승격은 강의가 OPEN일 때만 실행. 강의 CLOSED 이후엔 수강 확정을 위해선 강의 OPEN 상태를 요구하므로, 승격까지 허용하면 영원히 결제할 수 없는 PENDING만 남기 때문.

**Course 관련 해석**

- 시작일=종료일 허용: 당일치기 강의 가능성 고려, 별도 검증 제약 없음.
- 강의 당일 등록은 안된다고 가정
- 강의 등록: 크리에이터만 가능. creatorId로 role=CREATOR 검증. 이후 API들은 creatorId 일치만으로 CREATOR 권한을 확인.
- 강의 상태 변경(PUT /status): 강의 생성자 본인만 가능
- 강의 시작일 도래 -> 강의 상태 CLOSED 변경: 강의 시작일이 되면 더이상 모집하지 않는다고 가정

**인증/권한 관련 해석**

- 간소화된 인증: 별도 로그인/토큰 없이 userId를 파라미터/바디로 전달. User.role(CREATOR/CLASSMATE)로 구분. data.sql 로 강의 4개/수강신청 5개/크리에이터 2명/클래스메이트 15명 준비.

## 설계 결정과 이유

**수강 신청 PENDING 상태 자동 만료 배치**

- Why: PENDING을 정원에 포함하면, 방치된 PENDING이 자리를 계속 점유해 실제 결제 의사가 있는 신청자를 막을 위험이 있다고 판단.
- What: PENDING에 유효기한을 두고 배치로 기한 초과 건을 자동 CANCELLED 처리.
- 상태: 필요성만 확정, 미구현.

**강의 CLOSED 상태 전환 조건**

- CLOSED는 ① 강사 수동 마감 ② 강의 시작일 도래(배치) 두 경우로만 한정.
- 상태: ① 강사 수동 마감은 구현 완료(`PUT /api/classes/{id}/status`, 본인 강의만 가능). ② 배치 (강의 시작일 도래 -> 마감) 미구현.

**동시성 제어**

| 시나리오 | 채택 방식 | 이유 |
|---|---|---|
| 정원 초과 신청 거부 | 원자적 UPDATE | 락 점유 구간 최소화로 처리량 확보. 비관적 락은 애플리케이션 로직까지 락 안에 포함돼 지연 증가, 낙관적 락은 인기 강의 충돌 시 재시도 비용 누적 |
| 이중 취소 방지 | 비관적 락(`findByIdAndUserIdForUpdate`) | 락 대상이 신청 건 1개(본인만 경합)라 성능 영향 미미. `currentCount`는 공유 자원이라 락 없이는 수강 인원 차감이 중복 반영될 위험 |
| 수강 취소 -> 대기열에서 승격 | 비관적 락(Course + 대기 1순위 row) | Course 정원 반영과 대기자 승격을 한 트랜잭션에서 순서대로 정확히 처리해야 하는 다단계 로직 — 락으로 순서를 보장해 정합성 확보(트레이드오프: 동시 처리량 저하) |

세 시나리오가 갈리는 기준은 **"조건부 갱신 하나로 끝나는 로직이냐"**입니다.

- '정원 초과 신청 거부':  `WHERE currentCount < capacity`라는 조건 하나로 확인과 반영이 동시에 끝나는 단일 컬럼 갱신이라, 그 판단 자체를 DB에 맡기는 원자적 UPDATE로 표현할 수 있습니다. 인기 강의는 동시 요청이 대량으로 몰릴 수 있어 동시 처리 성능 확보가 중요하다고 판단해, 비관적 락 대신 원자적 DB 업데이트 방식을 사용했습니다.
- '이중 취소 방지': 로직 자체는 단순하지만(상태 확인 후 전이), 경합 대상이 사용자 본인의 신청 건 1개뿐이라 락을 걸어도 다른 사용자에게 영향이 없다고 생각했고, 수강 인원 차감 시에 취소가 중복으로 반영될 수 있어 비관적 락 방식을 사용했습니다.
- '수강 취소 -> 대기열에서 승격': "Course의 정원을 갱신할지"와 "어느 대기열을 승격할지"를 함께 판단해야 하는, 서로 다른 두 엔티티에 걸친 로직입니다. 이런 로직은 조건절 하나로 표현되는 단일 UPDATE 문에 담을 수 없어서, 원자적 UPDATE 대신 비관적 락으로 락 구간 안에서 조회·판단·갱신을 순서대로 안전하게 처리하도록 했습니다.

즉 원자적 UPDATE는 "단일 컬럼에 대한 단일 조건부 갱신"으로 표현 가능한 경우에만 쓸 수 있고, 여러 엔티티에 걸친 판단이 필요해지는 순간부터는 비관적 락으로 전환한다는 게 이 프로젝트가 따른 기준입니다.

**강의 CLOSED 이후 발생한 수강 취소에 대해서는 대기열에서 승격시키지 않음**

- Why: 강의 CLOSED 이후 취소가 발생하면 대기자가 PENDING으로 승격되더라도 영원히 결제를 확정할 수 없는 상태로 남고, 그 좌석은 승격된 사람도 다른 누구도 쓸 수 없이 그대로 낭비되기 때문에 강의 CLOSED 이후에 발생한 수강 취소에 대해서는 대기열에서 승격시키지 않아야 한다고 판단
- What: `releaseSeatAndPromoteWaitlist()`에서 대기 1순위를 조회하기 전에 `course.isOpen()`을 먼저 확인하고, CLOSED(또는 DRAFT)면 대기자가 있어도 승격시키지 않고 `decreaseCurrentCount()`만 호출해 수강 정원만 차감하도록 구현.

**결제 확정 처리**

스펙에 '외부 결제 시스템 연동 불필요 - 단순 상태 변경으로 대체'가 명시
확정 처리는 강의 상태가 OPEN일 때만 허용(신청 이후 강사가 마감했을 수 있음) - CLOSED 된 강의에 결제르 못하도록

**API 설계**

- 내 신청 목록 URI: `/api/enrollments/me` 대신 `GET /api/enrollments?userId=` 채택 — 인증 메커니즘이 없어 userId를 그냥 파라미터로 받으므로, "신원 보장"이라는 `/me`의 기대와 실제 동작이 어긋나 `/me`를 빼고 강의 목록 조회(`?status=`)와 같은 패턴으로 통일.
- 페이지네이션: 기본 size=10, 기본 정렬 id DESC. <br>offset 기반, 스크롤 x — 사용자 친숙성(인프런 참고) + cursor 기반으로 구현 x
- 내 신청 목록 status 필터: 기본은 전체 반환(이력 성격 유지), 선택적 status 파라미터로 특정 상태만 조회 가능하도록 확장. 강의 목록 조회(Course)의 기존 status 필터 패턴과 동일하게 구현.


## 테스트 실행 방법

### 자동화된 테스트

```bash
# 전체 테스트
./gradlew test

# 단일 클래스
./gradlew test --tests "com.study.futureschole.패키지.클래스명"

# 단일 메서드
./gradlew test --tests "com.study.futureschole.패키지.클래스명.메서드명"
```

**테스트 구성**

- 도메인(엔티티 상태 전이): 순수 단위 테스트(CourseTest, EnrollmentTest, UserTest)
- 서비스/컨트롤러: @SpringBootTest + 실제 H2 (mock 없이 리포지토리·DB 동작까지 검증)
- 동시성: EnrollmentConcurrencyTest — 다중 스레드로 신청/취소 동시 실행, 정원 초과·중복 신청·이중 취소 방지 검증

**데이터 준비**

- 테스트 실행 시 data.sql 데이터 미로드(spring.sql.init.mode: never)
- 각 테스트는 given 단계에서 필요한 데이터를 직접 준비

### 서버 구동 후 Swagger로 직접 테스트

`./gradlew bootRun`으로 서버를 띄운 뒤 Swagger UI(`http://localhost:8080/api-docs`)에 접속하면 API를 직접 호출해볼 수 있습니다. 위 "초기 시드 데이터"에서 미리 채워둔 강의 4개(정원 꽉 참/여유 있음/DRAFT/CLOSED 시나리오)와 사용자 데이터를 그대로 활용하면, 별도 데이터 세팅 없이도 정원 초과 시 대기열 등록이나 상태별 신청 거부 같은 시나리오를 바로 확인할 수 있습니다.

## 미구현 / 제약사항

**의도적으로 단순화한 설계**

- HTTP 응답 코드: 성공은 200/201, 실패는 400/500 두 갈래로만 구분(404/409/403 등 세분화 안 함). 실패 원인은 ApiResponse의 code(ErrorCode)/message로 구분.
- 예외 클래스: 범용성 고려없이 케이스별 개별 클래스로 관리.
- 아키텍쳐: 3-layer 아키텍쳐로 간단화
- 수강 상태 PENDING 자동 만료 배치: 미결제 수강 신청자가 오랫동안 자리를 점유하지 않도록 하기 위한 목적
- 강의 시작일 도래 시 자동 CLOSED 배치: 강의가 시작되면 
- 테이블 인덱스: 특별히 지정하지 않음. (외래키, 조건절/정렬에 주로 사용되는 컬럼등)
- 대기 순번(waitlistPosition) API 응답 노출
- 수강 취소: 결제 확정 후 7일 이내에는 취소가 가능하지만, 사용자가 강의를 모두 수강한 뒤 취소하는 경우는 고려하지 않음

## AI 활용 범위

이 프로젝트는 요구사항 분석부터 구현까지 Claude Code(AI 코딩 어시스턴트)와 협업해서 진행했습니다.

- **AI**: 명시되지 않은 쟁점의 선택지·트레이드오프 정리, 코드 초안·리팩터링·테스트 작성 보조
- **직접 판단**: AI 제안을 그대로 채택하지 않고 매번 검토해 채택·반려·수정, 커밋 전 직접 검증
- **협업 방식**: 빠진 시나리오를 직접 질문하며 설계를 함께 보완
