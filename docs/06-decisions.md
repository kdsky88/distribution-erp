# 06. 기술 결정 기록 (ADR)

각 결정은 **결정 / 검토한 대안 / 이유 / 감수하는 것** 순서. 면접에서 "왜 그렇게 했나요?"에 대한 답이 여기 있어야 한다.

## 요약
| # | 주제 | 결정 |
|---|---|---|
| 01 | 저장소 구조 | 모노레포 (`backend/`, `frontend/`, `docs/`, `docker-compose.yml`) |
| 02 | 백엔드 구조 | 도메인별 패키지 + 레이어드 (controller/service/repository) |
| 03 | 재고 동시성 | 재고 행 비관적 락(`SELECT … FOR UPDATE`), 품목ID 순 잠금 + DB CHECK |
| 04 | 주문서 동시성 | 수정은 낙관적 락(`@Version`), 상태 변경·입출고는 주문 행 비관적 락 |
| 05 | 재고 변경 경로 | `StockService` 단일 진입점이 재고+수불 이력을 함께 기록 |
| 06 | 트랜잭션 | 서비스 메서드 단위 `@Transactional`, OSIV 끔 |
| 07 | 문서 채번 | `document_sequences` UPSERT, 업무와 같은 트랜잭션 |
| 08 | 인증·인가 | Stateless JWT + BCrypt, `@PreAuthorize` 역할 검사 |
| 09 | 감사 로그 | 서비스에서 명시적 기록 (AOP/Envers 안 씀) |
| 10 | 예외 처리 | `BusinessException(ErrorCode)` + `@RestControllerAdvice` 한 곳 |
| 11 | DB·마이그레이션 | PostgreSQL 16 + Flyway, `ddl-auto=validate` |
| 12 | 조회 쿼리 | Spring Data JPA + Specification, 집계는 JPQL/네이티브 |
| 13 | 테스트 | Testcontainers PostgreSQL 통합 테스트 중심 + 동시성 테스트 |
| 14 | 프론트 | Vite + React + TS + AntD + TanStack Query, 전역 상태 라이브러리 없음 |
| 15 | 실행 환경 | Docker Compose (postgres, backend, frontend-nginx) |
| 16 | 시드 데이터 | 서비스 계층을 통해 생성 (불변식 유지) |
| 17 | 시간대 | `Asia/Seoul`, DB는 `TIMESTAMPTZ` |
| 18 | 하지 않는 것 | 리프레시 토큰, Redis, MSA, 이벤트 소싱 등 |
| 19 | 재고 예약 (v2) | 예약 테이블 없이 미출고 잔량으로 계산, 품목 행 잠금으로 동시 확정 직렬화 |
| 20 | 반품 (v2) | 원 전표 기준 반품 + 원 라인 반품 누계 카운터, 주문 상태는 불변 |
| 21 | E2E 테스트 (v2) | Playwright, compose 전체 스택 대상, 자기 데이터만 검증 |

---

## ADR-01 저장소 구조: 모노레포
- **결정:** 한 저장소에 `backend/`, `frontend/`, `docs/`, 루트 `docker-compose.yml`.
- **대안:** 백엔드/프론트 저장소 분리.
- **이유:** API 계약(docs)·백엔드·프론트 변경이 한 커밋/PR에 같이 보인다. 포트폴리오 리뷰어가 한 곳에서 전부 본다. `docker compose up` 하나로 실행.
- **감수:** 배포 파이프라인을 나눌 일이 생기면 경로 필터가 필요.

## ADR-02 백엔드 구조: 도메인별 패키지 + 레이어드
```
com.portfolio.erp
  common/      (error, audit, security, sequence, BaseEntity)
  auth/  user/  item/  partner/  warehouse/
  stock/       (stocks, ledger, transfer, adjustment)
  purchase/    (order, receipt)
  sales/       (order, shipment)
  dashboard/
```
각 도메인 안에 `XxxController`, `XxxService`, `XxxRepository`, 엔티티, `dto/`.
- **대안:** 헥사고날(포트/어댑터), 계층별 패키지(`controller/`, `service/` 최상위).
- **이유:** 19개 테이블 규모에서 헥사고날은 인터페이스·매퍼만 늘린다. 도메인별로 묶으면 "구매 코드는 `purchase/`에 다 있다"가 성립.
- **규칙:** 구현체 하나짜리 인터페이스 금지. 엔티티를 API 응답으로 직접 내보내지 않고 DTO(record) 사용. 도메인 간 호출은 서비스 → 서비스 (예: `ShipmentService` → `StockService`).

## ADR-03 재고 동시성: 비관적 락
**문제:** 재고 10개에 "8개 출고" 두 요청이 동시에 오면 둘 다 "10 ≥ 8" 검증을 통과해 −6이 될 수 있다.

| 대안 | 장점 | 단점 |
|---|---|---|
| **비관적 락** `SELECT … FOR UPDATE` | 잠근 뒤 읽은 값이 확정값 → `balance_after` 정확히 기록, 여러 라인 검증 후 일괄 반영 쉬움 | 같은 재고 행 경합 시 대기 |
| 조건부 UPDATE `SET qty=qty-? WHERE qty>=?` | 락 대기 짧음, 단순 | 영향 행 0일 때 원인 구분 필요, `balance_after` 위해 재조회, 다중 라인 부분 실패 처리 복잡 |
| 낙관적 락 `@Version` | 락 없음 | 경합 시 재시도 로직 필요, 인기 품목에서 실패 폭증 |
| 분산 락(Redis) | 다중 DB 확장 | 단일 DB에 불필요한 인프라 |

- **결정:** 비관적 락. JPA `@Lock(PESSIMISTIC_WRITE)` 조회 메서드로 `(item_id, warehouse_id)` 행들을 **품목ID 오름차순으로 한 쿼리에서** 잠근다(`ORDER BY item_id FOR UPDATE`) → 교착 방지.
- **재고 행이 없을 때:** 입고·이동 도착처럼 증가 방향은 `INSERT … ON CONFLICT DO NOTHING`으로 행을 먼저 보장한 뒤 잠근다. 감소 방향에서 행이 없으면 재고 0 → INSUFFICIENT_STOCK.
- **최후 방어선:** `CHECK (quantity >= 0)`. 로직 버그가 있어도 음수 재고는 커밋되지 않는다.
- **락 타임아웃:** `jakarta.persistence.lock.timeout` 3초, 초과 시 500이 아니라 `CONCURRENT_MODIFICATION`(409)으로 응답.
- **증명:** 동시성 테스트 — 재고 10, 스레드 10개가 각 3개씩 동시 출고 → 성공 3건, 실패 7건, 최종 재고 1, 이력 합계 일치.
- **감수:** 단일 품목에 초당 수백 건 출고가 몰리면 직렬화 병목. 그 규모면 재고 예약 테이블·큐 기반으로 전환 (범위 밖).

## ADR-04 주문서 동시성
| 상황 | 방식 | 이유 |
|---|---|---|
| DRAFT 수정 (사람이 폼 편집) | `@Version` 낙관적 락 → 409 CONCURRENT_MODIFICATION | 편집은 수 분 걸림, 그동안 락을 잡을 수 없음. 충돌은 드묾 |
| 확정/취소/마감, 입고·출고 처리 | 주문 행 `PESSIMISTIC_WRITE` 후 상태·잔량 검증 | 같은 발주에 입고 두 건이 동시에 오면 잔량 초과 가능 → 직렬화 필요 |

- **잠금 순서 규칙(교착 방지):** 항상 `주문 행 → 재고 행(품목ID순)`. 이동은 `재고 행(품목ID, 창고ID 순)`만.
- 2차 방어선: `CHECK (received_quantity BETWEEN 0 AND quantity)`.

## ADR-05 재고 변경 단일 진입점
- **결정:** 재고를 바꾸는 코드는 `StockService` 한 곳뿐. 입고·출고·이동·조정 서비스는 이것만 호출한다.
  ```java
  // 잠긴 재고 행들에 변동을 적용하고 수불 이력을 남긴다
  void apply(List<StockChange> changes, LedgerType type, RefType refType, Long refId, User actor)
  ```
- **이유:** 불변식 "현재 재고 = Σ 이력"이 코드 구조로 보장된다. `stocks.quantity`를 직접 바꾸는 setter는 엔티티에서 막는다(패키지 전용 메서드).
- **대안:** 재고 테이블 없이 이력 합계로 매번 계산 → 조회 비용 증가, 락 대상이 없어 동시성 제어 불가.

## ADR-06 트랜잭션 경계
- 서비스 public 메서드 = 업무 1건 = 트랜잭션 1개. 컨트롤러·리포지토리에는 `@Transactional` 두지 않는다.
- 조회 서비스는 `@Transactional(readOnly = true)`.
- `spring.jpa.open-in-view=false`: 지연 로딩이 컨트롤러/직렬화 단계에서 터지지 않게, 필요한 연관은 서비스에서 fetch join으로 명시 로딩 → N+1을 코드에서 보이게.
- 감사 로그·채번·재고 변경 모두 같은 트랜잭션 → 업무가 롤백되면 전부 롤백.

## ADR-07 문서 채번
- **결정:** 03-erd의 `INSERT … ON CONFLICT DO UPDATE … RETURNING` 네이티브 쿼리, 업무 트랜잭션 안에서 실행.
- **대안:** `COUNT(*)+1`(동시 요청 시 중복), DB 시퀀스(일자별 리셋 불가), UUID(사람이 못 읽음).
- **효과:** 롤백 시 번호도 롤백 → 번호 결번 없음.
- **감수:** 같은 문서 종류·같은 날의 생성이 채번 행에서 직렬화된다(커밋까지 행 락 유지). ERP 문서 생성 빈도에서는 문제없음. 병목이 되면 별도 트랜잭션 채번(결번 허용)으로 전환.

## ADR-08 인증·인가
- **결정:** Spring Security, stateless JWT(HS256, jjwt, 만료 8시간), BCrypt. 토큰 claim에 `sub=userId`, `role`. 비밀키는 환경변수 `JWT_SECRET`.
- 인가: URL 규칙은 "`/api/auth/login` 외 인증 필요"만, 역할 검사는 컨트롤러 메서드 `@PreAuthorize("hasAnyRole('ADMIN','PURCHASE')")` — 04 계약의 권한 열과 1:1 대응해 리뷰하기 쉽게.
- 매 요청 사용자 `active` 확인은 하지 않는다(토큰 만료까지 유효). 비활성화 즉시 차단이 필요하면 토큰 블랙리스트 추가.
- 프론트는 토큰을 `localStorage`에 보관. **감수:** XSS 시 탈취 가능. httpOnly 쿠키는 CSRF 대응이 추가로 필요해 포트폴리오 범위에서 제외 — 면접 시 트레이드오프로 설명.
- 401/403도 04 계약의 에러 JSON 형식으로 (`AuthenticationEntryPoint`, `AccessDeniedHandler`).

## ADR-09 감사 로그: 명시적 기록
- **결정:** 서비스 메서드에서 `auditService.record(action, targetType, targetId, detail)` 직접 호출.
- **대안:**
  - AOP 어노테이션: 호출 위치가 숨겨지고, "무엇이 바뀌었나" detail을 만들려면 결국 메서드 내부 정보가 필요.
  - Hibernate Envers: 행 단위 변경 이력은 남지만 "확정", "마감" 같은 **업무 의미**가 없고 테이블이 2배.
- **이유:** 감사 로그는 업무 행위 기록이지 DB 변경 기록이 아니다.
- 로그인 실패는 업무 트랜잭션이 없으므로 `REQUIRES_NEW`로 별도 커밋.

## ADR-10 예외 처리
- `ErrorCode` enum(04 계약의 code·status·기본 메시지) + `BusinessException(ErrorCode, message?)` 하나.
- `@RestControllerAdvice`에서 `BusinessException`, `MethodArgumentNotValidException`(→ fieldErrors), `ObjectOptimisticLockingFailureException`·`PessimisticLockingFailureException`(→ CONCURRENT_MODIFICATION), `DataIntegrityViolationException`(→ DUPLICATE 또는 VALIDATION_ERROR), 나머지(→ INTERNAL_ERROR, 로그에 스택) 처리.
- 예외 클래스를 종류별로 만들지 않는다 — 구분은 ErrorCode로 충분.

## ADR-11 DB·마이그레이션
- PostgreSQL 16. Flyway `V1__init.sql`에 03-erd 전체 DDL(제약 포함). 이후 변경은 `V2__…`로만.
- `spring.jpa.hibernate.ddl-auto=validate`: 엔티티와 스키마가 어긋나면 기동 실패 → 드리프트 조기 발견.
- **이유:** CHECK·UNIQUE·부분 제약을 DDL로 명시해야 "DB가 최후 방어선"이 성립한다. Hibernate 자동 생성은 이를 표현하지 못한다.
- enum은 `VARCHAR + CHECK` (PostgreSQL enum 타입은 값 추가 시 마이그레이션이 번거로움).

## ADR-12 조회 쿼리
- 단건·연관 로딩: Spring Data JPA + `@EntityGraph`/fetch join.
- 목록 동적 필터: Spring Data **Specification** (기본 제공, 추가 의존성·코드 생성 없음).
- 대시보드·재고 현황 집계: JPQL 또는 네이티브 쿼리 + DTO projection.
- **대안:** QueryDSL — 타입 안전하지만 annotation processor·Q클래스 생성으로 빌드가 복잡해지고, 이 규모의 필터에는 Specification으로 충분. 쿼리가 복잡해지면 도입 검토.

## ADR-13 테스트 전략
| 층 | 도구 | 범위 |
|---|---|---|
| 통합 테스트 (주력) | `@SpringBootTest` + Testcontainers PostgreSQL(싱글톤 컨테이너) + MockMvc | 01의 인수 시나리오 5개, 상태 전이 표 전체, 권한(역할별 403), 에러 코드 |
| 동시성 테스트 | `ExecutorService` + `CountDownLatch` | ADR-03 출고 경합, 같은 발주 동시 입고, 채번 중복 없음 |
| 불변식 검증 | 테스트 헬퍼 `assertStockInvariants()` | 각 업무 테스트 끝에 "재고 = Σ 이력, 재고 ≥ 0" SQL 검증 |
| 단위 테스트 | JUnit5 | 상태 전이 판단 등 순수 로직만 |
| 프론트 | `tsc` + ESLint + `vite build` | 필수. 주요 흐름 E2E(Playwright)는 확장 후보 |

- **H2 대신 Testcontainers인 이유:** `FOR UPDATE`, `ON CONFLICT`, CHECK 동작이 운영 DB와 같아야 동시성·제약 테스트가 의미 있다.
- 테스트 간 격리: 각 테스트 후 테이블 TRUNCATE (트랜잭션 롤백 방식은 멀티스레드 동시성 테스트와 맞지 않음).

## ADR-14 프론트엔드
- Vite + React 18 + TypeScript(strict) + React Router + TanStack Query + axios + Ant Design + recharts + dayjs(antd 기본).
- 서버 상태는 TanStack Query, 인증 상태만 Context. Redux/Zustand 없음 — 이 앱의 상태는 거의 전부 서버 상태.
- 목록 필터는 URL 쿼리스트링(`useSearchParams`)이 단일 출처.
- API 타입은 04 계약을 손으로 옮긴 `types.ts` 하나. OpenAPI 코드 생성은 계약이 안정되면 검토.

## ADR-15 실행 환경
| 서비스 | 이미지/빌드 | 포트 |
|---|---|---|
| postgres | `postgres:16-alpine`, 볼륨 영속화 | 5432 |
| backend | `backend/Dockerfile` (멀티스테이지: gradle 빌드 → JRE 17) | 8080 |
| frontend | `frontend/Dockerfile` (멀티스테이지: node 빌드 → nginx, `/api` 프록시) | 80 → 호스트 3000 |

- Spring 프로파일: `local`(로컬 실행 + compose의 postgres만), `docker`(compose 전체), `test`(Testcontainers).
- 개발 중: `docker compose up postgres` + `./gradlew bootRun` + `npm run dev`. 데모: `docker compose up --build`.
- CI: GitHub Actions(`.github/workflows/ci.yml`) — push·PR마다 백엔드 `./gradlew test`(Testcontainers), 프론트 `npm run lint`·`npm run build`.

## ADR-16 시드 데이터
- **결정:** `local`, `docker` 프로파일의 `ApplicationRunner`가 **서비스 메서드를 호출해** 생성 (발주 생성→확정→입고…). DB가 비어 있을 때만 실행.
- **대안:** Flyway SQL 시드 — 재고·이력·전표를 SQL로 맞춰 넣으면 불변식이 깨지기 쉽고, "최근 6개월" 같은 상대 날짜 표현이 어렵다.
- 과거 날짜 문서는 업무일자(orderDate 등)만 과거로 지정. `created_at`은 실제 생성 시각.

## ADR-17 시간대
- JVM·DB 세션 `Asia/Seoul`, 시각 컬럼은 `TIMESTAMPTZ`(Java `OffsetDateTime`/`Instant`), 업무일자는 `DATE`(`LocalDate`).
- "이번 달", "최근 6개월" 계산은 서울 기준.

## ADR-18 이번 범위에서 하지 않는 것
| 항목 | 이유 | 도입 시점 |
|---|---|---|
| 리프레시 토큰 | 8시간 토큰으로 충분 | 실사용자 운영 시 |
| Redis 캐시 | 병목 없음 | 측정된 조회 병목이 생기면 |
| MSA / 메시지 큐 | 단일 팀·단일 DB 규모 | 팀·도메인이 분리될 때 |
| 이벤트 소싱 | 수불 이력이 이미 감사 가능한 재고 변동 기록 | — |
| ~~재고 예약(할당)~~ | v2에서 도입 → ADR-19 | |
| 원가 계산 | 01 결정 | 회계 모듈과 함께 |
| 다국어 / 모바일 | 범위 밖 | — |

---

# v2 추가 결정 (상세 설계: [07](07-v2-returns-reservation.md))

## ADR-19 재고 예약: 저장하지 않고 계산
- **결정:** `예약수량 = Σ(수량 − 출고수량)` (CONFIRMED·PARTIAL 수주 라인)을 매번 집계한다. 예약 테이블·컬럼 없음.
- **대안:**
  - 예약 테이블(수주 라인별 예약 행): 출고·취소·마감마다 예약 행을 갱신해야 하고, 한 군데라도 빠지면 예약이 영구히 남는다.
  - `items.reserved_quantity` 카운터: 빠르지만 같은 이유로 어긋날 수 있고, 어긋났을 때 바로잡을 기준이 없다.
- **이유:** 진실의 원천이 수주 라인 하나라서 예약이 실제와 어긋날 수 없다. 해제 로직이 필요 없다(취소·마감·출고하면 계산 결과가 저절로 바뀐다).
- **동시성:** 계산값이라 잠글 행이 없으므로, 품목마다 정확히 하나 있는 **품목 행**을 `FOR UPDATE`로 잠가 같은 품목의 확정·구매반품을 직렬화한다. 잠금 순서: `주문/원 전표 → 품목 → 재고`.
- **감수:** 확정마다 SUM 집계 1회. `sales_order_lines(item_id)` 인덱스로 충분하다. 확정이 초당 수백 건이 되면 카운터 컬럼 + 정합성 배치 검증으로 전환.

## ADR-20 반품: 원 전표 기준 + 반품 누계 카운터
- **결정:** 반품은 반드시 원 출고·입고 전표를 가리키고, 원 라인에 `returned_quantity` 누계를 둔다. 반품 시 원 전표 행을 잠근다.
- **대안:**
  - 원 전표 없이 품목·수량만 받는 반품: 출고한 적 없는 수량까지 반품되는 걸 막을 수 없다.
  - 누계 없이 매번 반품 라인 합계 계산: 가능하지만 동시 반품 검증을 위해 어차피 원 전표를 잠가야 하므로, 카운터 + DB CHECK(`returned_quantity ≤ quantity`)가 더 단순하고 DB가 2차 방어선이 된다.
- **주문 상태 불변:** 반품으로 수주를 PARTIAL로 되돌리면 "재출고해야 하는지"가 모호해진다. 반품은 납품 이후의 별도 거래로 본다.
- **대시보드:** 매출·매입은 반품을 뺀 순액. 반품 금액은 원 주문 라인 단가로 계산.

## ADR-21 E2E 테스트: Playwright + compose 전체 스택
- **결정:** `docker compose up --build`로 띄운 실제 스택(nginx → Spring → PostgreSQL)에 Playwright(chromium)로 핵심 흐름 4개를 돌린다. CI에서도 같은 방식.
- **대안:** Cypress(기능 비슷, 멀티 탭·병렬 실행에서 Playwright가 유리), API 모킹 후 프론트만 테스트(연동 버그를 못 잡음).
- **데이터 원칙:** 시드 수량에 의존하지 않고 테스트가 직접 만든 발주·수주로만 검증 → 같은 DB에 반복 실행해도 통과, DB 초기화 단계 불필요.
- **감수:** 실행 시간(이미지 빌드 포함 수 분). 백엔드 로직은 통합 테스트가 담당하고 E2E는 화면 흐름 4개로 제한.
