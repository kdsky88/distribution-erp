# 유통 ERP

[![CI](https://github.com/kdsky88/distribution-erp/actions/workflows/ci.yml/badge.svg)](https://github.com/kdsky88/distribution-erp/actions/workflows/ci.yml)

중소 도매 유통사를 위한 ERP. **발주 → 입고 → 창고별 재고 → 수주 → 출고**를 하나의 시스템으로 관리하고,
동시에 여러 요청이 몰려도 재고 숫자를 믿을 수 있게 만드는 데 집중했다.

`Spring Boot 3.5` · `Java 17` · `PostgreSQL 16` · `Flyway` · `React 18` · `TypeScript` · `Ant Design` · `TanStack Query` · `Docker Compose`

| 대시보드 | 발주 상세 (부분입고) |
|---|---|
| ![대시보드](docs/images/dashboard.png) | ![발주 상세](docs/images/purchase-order-detail.png) |
| **출고 처리 (창고 재고 확인)** | **재고 현황 (창고별)** |
| ![출고 모달](docs/images/shipment-modal.png) | ![재고 현황](docs/images/stocks.png) |

## 빠른 실행

```sh
docker compose up --build
```

| | 주소 |
|---|---|
| 화면 | http://localhost:3000 |
| Swagger UI | http://localhost:8080/swagger-ui.html |

데모 계정 (로그인 화면에서 클릭하면 자동 입력):

| 계정 | 비밀번호 | 역할 | 할 수 있는 일 |
|---|---|---|---|
| admin | admin1234 | 관리자 | 전체 + 사용자·기준정보·감사 로그 |
| purchase | purchase1234 | 구매 | 발주 작성·확정·마감 |
| sales | sales1234 | 영업 | 수주 작성·확정·마감 |
| warehouse | warehouse1234 | 창고 | 입고·출고, 창고 이동, 재고 조정 |

> 5432 포트가 이미 사용 중이면 `POSTGRES_PORT=5433 docker compose up --build`

## 주요 기능

- **기준정보** — 품목·거래처·창고. 거래 이력이 있으면 삭제 대신 비활성화
- **구매** — 발주서 작성 → 확정 → **부분입고** → 완료 / 잔량 마감
- **판매** — 수주서 작성 → 확정(**가용재고 예약**) → **부분출고**(창고 재고 확인) → 완료 / 잔량 마감
- **반품** — 출고 전표 기준 판매 반품, 입고 전표 기준 구매 반품 (전표 수량 이내, 예약 재고 보호)
- **재고** — 창고별 재고, 창고 간 이동, 실사 기반 재고 조정, 모든 변동의 수불 이력
- **시스템** — 역할 4종 권한, 감사 로그(누가·언제·무엇을), 대시보드(월별 매입/매출, 안전재고 미달)

```mermaid
stateDiagram-v2
    direction LR
    [*] --> DRAFT
    DRAFT --> CONFIRMED: 확정
    DRAFT --> CANCELLED: 취소
    CONFIRMED --> CANCELLED: 취소(처리 0건)
    CONFIRMED --> PARTIAL: 일부 입고/출고
    CONFIRMED --> COMPLETED: 전량
    PARTIAL --> COMPLETED: 잔량 처리
    PARTIAL --> CLOSED: 잔량 마감
```

## 기술적으로 집중한 것

### 1. 동시 출고에도 재고가 음수가 되지 않는다
재고 10개에 "3개 출고" 요청 10개가 동시에 들어와도 정확히 3건만 성공한다. 수주 확정 시 예약, 반품도 같은 원칙.

- 재고 행을 **비관적 락**(`SELECT … FOR UPDATE`)으로 잠근 뒤 검증·차감. 잠금은 항상 `(품목ID, 창고ID)` 오름차순 한 쿼리로 걸어 교착을 막는다.
- 잠금 순서 규칙: `주문 행 → 재고 행`. 같은 발주에 입고 두 건이 동시에 와도 잔량을 넘지 않는다.
- DB `CHECK (quantity >= 0)`이 최후 방어선 — 애플리케이션 로직이 뚫려도 음수 재고는 커밋되지 않는다.

```java
@Lock(LockModeType.PESSIMISTIC_WRITE)
@Query("""
        select s from Stock s
        where s.item.id in :itemIds and s.warehouse.id in :warehouseIds
        order by s.item.id, s.warehouse.id""")
List<Stock> lockAll(Collection<Long> itemIds, Collection<Long> warehouseIds);
```

| 동시성 테스트 | 결과 |
|---|---|
| 재고 10, 10스레드 × 3개 동시 출고 | 성공 3 / 재고부족 7 / 최종 재고 1 |
| 발주 10개, 5스레드 × 4개 동시 입고 | 성공 2 / 거부 3 / 입고 8 (초과 입고 없음) |
| 발주서 20건 동시 생성 | 문서번호 중복 0, 결번 0 |
| 재고 10, 수량 3 수주 5건 동시 확정 (재고 예약) | 성공 3 / 가용부족 2 / 가용 1 |
| 출고 10개 전표에 4개씩 5건 동시 반품 | 성공 2 / 거부 3 / 반품 누계 8 |
| 대조 실험: 재고 락·품목 락 제거 | 각각 10건 성공·가용 −5 → 테스트 실패 (락이 실제로 막고 있음을 확인) |

검토한 대안(조건부 UPDATE, 낙관적 락, Redis 분산 락)과 선택 이유: [ADR-03](docs/06-decisions.md#adr-03-재고-동시성-비관적-락)

### 2. 재고 예약은 저장하지 않고 계산한다
`가용재고 = 전체 재고 − 확정 수주의 미출고 잔량`. 예약 테이블 없이 수주 라인에서 매번 집계하므로 출고·취소·마감 때 예약을 해제하는 코드가 없고, 예약이 실제와 어긋날 수 없다. 계산값이라 잠글 행이 없어서 품목마다 하나뿐인 **품목 행**을 잠가 동시 확정을 직렬화한다. → [ADR-19](docs/06-decisions.md#adr-19-재고-예약-저장하지-않고-계산)

### 3. 재고는 이력의 합계와 항상 일치한다
- 재고를 바꾸는 코드는 `StockService` **한 곳뿐**이고, 재고와 수불 이력을 같은 트랜잭션에서 함께 기록한다.
- 모든 통합 테스트가 끝날 때마다 SQL로 불변식을 검증한다: `현재 재고 = Σ 이력`, `재고 ≥ 0`, `0 ≤ 처리완료 ≤ 주문수량`.

### 4. 문서 번호는 동시에 만들어도 겹치지 않는다
`PO-20261207-0001` 형식의 번호를 `COUNT(*)+1`이 아니라 한 문장 UPSERT로 채번한다. 업무와 같은 트랜잭션이라 롤백되면 번호도 롤백되어 결번이 없다.

```sql
INSERT INTO document_sequences (doc_type, seq_date, last_seq) VALUES (:type, :date, 1)
ON CONFLICT (doc_type, seq_date) DO UPDATE SET last_seq = document_sequences.last_seq + 1
RETURNING last_seq;
```

### 5. 실제 DB로 테스트한다 — 통합 222개 + E2E 4개
H2가 아니라 **Testcontainers PostgreSQL**. `FOR UPDATE`, `ON CONFLICT`, CHECK 제약이 운영 DB와 똑같이 동작해야 동시성 테스트가 의미 있기 때문.

| 테스트 | 수 |
|---|---|
| 인수 시나리오 (요구사항 문서의 업무 흐름 5개) | 5 |
| 상태 전이 (허용 / 409) | 17 |
| 반품·재고 예약 | 12 |
| 권한 매트릭스 (엔드포인트 43개 × 역할 4개, 403/401/200) | 173 |
| 동시성 | 5 |
| API 계약 (에러 코드, 검증, 응답 형식) | 10 |

**E2E (Playwright)** — `docker compose`로 띄운 실제 스택에서 브라우저로 4개 흐름을 검증: 역할별 메뉴·403, 발주→부분입고, 가용재고 부족 확정 거부→출고, 판매 반품. 테스트가 직접 만든 데이터로만 검증해서 같은 DB에 반복 실행해도 통과한다.

```sh
cd backend && ./gradlew test                 # Docker 필요
docker compose up -d --build && cd frontend && npm run e2e
```

CI(GitHub Actions)가 push마다 백엔드 테스트, 프론트 lint·build, E2E를 병렬로 실행한다.

### 6. 그 밖의 결정
- **DB가 지키는 규칙:** Flyway로 CHECK·UNIQUE를 DDL에 명시, `ddl-auto=validate`로 엔티티와 스키마 불일치 시 기동 실패
- **감사 로그:** AOP·Envers 대신 서비스에서 명시적으로 기록 — "확정", "마감" 같은 업무 의미를 남기기 위해
- **권한:** 컨트롤러마다 `@PreAuthorize`, API 명세의 권한 열과 1:1 대응
- **시드 데이터:** SQL이 아니라 서비스 메서드를 호출해 생성 — 시드도 불변식을 지킨다

전체 21개 결정과 각각의 대안·트레이드오프: [06-decisions.md](docs/06-decisions.md)

## 트러블슈팅

### 1. 권한 테스트 149개가 통과했는데 출고 목록 API가 없었다
- **문제:** v2 작업 중 출고 목록 API가 계약과 다른 경로(`/api/goods-shipments`)에 매핑된 것을 발견했다. v1의 출고 내역 화면은 사실상 동작하지 않고 있었는데, 권한 테스트 149개는 모두 초록불이었다.
- **원인:** 권한 테스트의 단언이 "허용된 역할이면 **403이 아니어야 한다**"였다. 경로가 틀려 404가 나와도 403이 아니므로 통과. 테스트가 권한은 검증했지만 엔드포인트가 존재하는지는 검증하지 않았다.
- **해결:** 경로를 계약대로 고치고, 허용된 역할의 조회 요청은 **200이어야 한다**는 단언을 추가했다. 화면 단위 흐름은 Playwright E2E로 따로 검증하도록 했다.
  ```java
  assertThat(code).isNotIn(401, 403, 500);
  // 존재하지 않는 id가 아닌 조회는 200이어야 한다 — 경로 오타(404)를 권한 통과로 오인하지 않게
  if (e.method() == HttpMethod.GET && !e.url().contains("/99")) assertThat(code).isEqualTo(200);
  ```
- **배운 점:** "X가 아니다"라는 부정형 단언은 생각보다 많은 실패를 통과시킨다. 테스트가 무엇을 증명하지 **않는지**도 따져봐야 한다.

### 2. PostgreSQL에서 락 대기 시간 설정이 무시됐다
- **문제:** 재고 행 잠금(`FOR UPDATE`)이 오래 걸리면 3초 후 실패시키려고 `jakarta.persistence.lock.timeout: 3000`을 설정했지만, PostgreSQL에서는 적용되지 않아 잠금을 무한정 기다릴 수 있었다.
- **원인:** Hibernate의 PostgreSQL 방언은 이 힌트를 SQL로 옮기지 않는다. PostgreSQL의 `FOR UPDATE` 문법에는 대기 시간 옵션이 없고(`NOWAIT`, `SKIP LOCKED`만 있음), 대기 제한은 세션 변수 `lock_timeout`이 담당한다.
- **해결:** 커넥션 풀이 연결을 만들 때 세션 변수를 걸도록 했다. 시간이 넘으면 나오는 예외를 409 `CONCURRENT_MODIFICATION`으로 변환해, 사용자에게는 500 대신 "잠시 후 다시 시도" 성격의 응답을 준다.
  ```yaml
  spring.datasource.hikari.connection-init-sql: SET lock_timeout = '3s'
  ```
- **배운 점:** JPA 표준 설정이라도 DB마다 실제로 적용되는지 확인해야 한다. 이런 차이 때문에 테스트를 H2가 아닌 실제 PostgreSQL(Testcontainers)로 돌린다.

### 3. 동시성 테스트가 "다른 이유로" 통과할 수 있었다
- **문제:** 출고 경합 테스트가 통과해도, 그게 재고 락 덕분인지 확신할 수 없었다. 출고 전표를 만들 때 문서 번호 채번 행(`document_sequences`)도 잠기기 때문에, 같은 날짜의 출고들은 **채번 단계에서 이미 한 줄로 세워진다**. 재고 락이 없어도 테스트가 통과할 수 있는 구조였다.
- **해결:**
  1. 스레드마다 업무일자를 다르게 줘서 채번 행이 서로 겹치지 않게 했다. 이제 직렬화를 만드는 건 재고·주문 행 잠금뿐이다.
  2. **대조 실험:** 재고 락을 일부러 빼고 돌리면 10건이 모두 성공해 테스트가 실패하는 것을 확인했다(v2의 품목 락도 같은 방식으로 확인 — 빼면 가용재고 −5). 확인 후 원복.
- **배운 점:** 동시성 테스트는 "통과"보다 "보호 장치를 빼면 실패하는가"가 중요하다. 테스트가 검증하려는 메커니즘 말고 다른 직렬화 지점이 있는지 찾아야 한다.

### 4. 재고 예약을 넣자 기존 동시성 테스트가 깨졌다
- **문제:** v2에서 "가용재고보다 많이 확정할 수 없다"는 규칙이 생기자, v1의 출고 경합 테스트가 출고 단계까지 가지도 못하고 **확정 단계에서** 실패했다. 이 테스트는 재고보다 많은 수주를 확정해 두고 출고에서 경합시키는 구조였다.
- **해결:** 테스트의 의도(같은 창고 재고를 두고 출고가 경합)를 유지하면서 데이터만 바꿨다. 전체 재고는 충분하게(다른 창고에 재고를 추가) 해서 확정은 통과시키고, 출고 창고의 재고만 부족하게 만들어 같은 경합을 재현했다. 기대값은 그대로다.
- **배운 점:** 규칙이 바뀌어 테스트가 깨질 때, 기대값을 새 결과에 맞춰 고치면 테스트가 지키던 것을 잃는다. 테스트가 **무엇을 증명하려던 것인지**부터 확인하고, 그 의도가 새 규칙에서도 성립하도록 데이터를 다시 짜야 한다.

### 5. 품목 잠금이 외래키 검사와 교착될 수 있는지 SQL로 확인했다
- **의심:** 코드 리뷰 중 잠금 순서가 서로 반대인 두 흐름을 발견했다.
  - 구매 반품: `품목 행 잠금 → 재고 행 잠금`
  - 창고 이동·조정: `재고 행 잠금 → 이력·라인 INSERT`. 이때 PostgreSQL은 `items`를 참조하는 외래키를 검사하려고 품목 행에 `FOR KEY SHARE` 잠금을 건다.

  품목 행 잠금이 `FOR UPDATE`라면 `FOR KEY SHARE`와 충돌한다. 그러면 구매 반품은 재고 행을, 이동은 품목 행을 서로 기다리는 **교착**이 생긴다.
- **확인:** Hibernate 6의 PostgreSQL SQL 생성 코드를 보면 `PESSIMISTIC_WRITE`를 `FOR NO KEY UPDATE`로 바꾸는 부분이 있었다. 추측으로 끝내지 않고 테스트 SQL 로그로 실제 쿼리를 확인했다. 품목·재고 잠금과 주문 잠금 3종이 모두 `... for no key update`로 나갔다. `FOR NO KEY UPDATE`는 키 컬럼을 바꾸지 않는다는 선언이라 외래키 검사(`FOR KEY SHARE`)와 충돌하지 않는다 → 교착 없음.
- **조치:** 코드는 그대로 두고, 잠금 메서드에 "왜 교착이 없는지"를 주석으로 남겼다. 나중에 누가 네이티브 `FOR UPDATE`로 바꾸면 교착이 생길 수 있다는 걸 알 수 있게 하려는 것.
- **배운 점:** 잠금 순서 규칙(ADR-04)은 애플리케이션이 명시적으로 거는 잠금만 다룬다. DB가 **암묵적으로 거는 잠금**(외래키 검사)까지 포함해서 따져봐야 하고, ORM이 실제로 어떤 SQL을 만드는지는 로그로 확인해야 한다.

### 6. 로컬에서는 통과하는 E2E가 CI에서만 실패했다
- **문제:** 발주 등록 E2E에서 두 번째 라인의 품목을 고르는 단계가 CI에서만 실패했다. 로컬에서는 매번 통과했다.
  ```
  strict mode violation: locator('.ant-select-dropdown:not(.ant-select-dropdown-hidden)')
    .getByText('E2E-… · E2E 품목 …') resolved to 2 elements
  ```
- **원인:** 테스트가 "지금 화면에 보이는 드롭다운"에서 옵션을 찾았다. 첫 번째 라인의 드롭다운이 닫히는 애니메이션 중이라 아직 숨김 처리되지 않았고, 두 번째 라인 드롭다운과 함께 **보이는 드롭다운이 2개**가 됐다. 로컬은 빨라서 애니메이션이 끝난 뒤에 찾았고, CI는 느려서 그 사이에 찾았다.
- **해결:** "보이는 것 중에서"가 아니라 "방금 연 그 Select의 드롭다운"을 정확히 지정했다. Select 입력의 `aria-controls`가 가리키는 listbox ID로 드롭다운을 찾는다. 고정 시간 대기(`waitForTimeout`)는 쓰지 않았다.
  ```ts
  const listId = await combo.getAttribute('aria-controls')
  const dropdown = page.locator('.ant-select-dropdown').filter({
    has: page.locator(`[id=${JSON.stringify(listId)}]`),
  })
  await dropdown.locator('.ant-select-item-option').getByText(option, { exact: true }).click()
  ```
  드롭다운 두 개가 남아 있는 상황을 재현해 기존 선택자는 2개, 새 선택자는 1개를 찾는 것을 확인했다. 전체 E2E를 5회 반복해 20/20 통과, 브라우저 하나로 느리게 돌려도 20/20 통과.
- **배운 점:** "화면에 보이는 것"은 타이밍에 따라 달라진다. E2E 선택자는 상태(보임/숨김)가 아니라 **관계**(이 입력이 연 목록)로 대상을 지정해야 환경 속도와 무관하게 안정적이다. 불안정한 테스트는 반복 실행(`--repeat-each`)으로 검증한다.

## 아키텍처

```mermaid
flowchart LR
    B[브라우저] -->|:3000| N[nginx<br/>React 정적 파일]
    N -->|/api 프록시| S[Spring Boot :8080<br/>JWT · @PreAuthorize]
    S -->|JPA · Flyway| P[(PostgreSQL 16)]
```

```
backend/src/main/java/com/portfolio/erp/
  common/     에러 처리, 보안, 감사 로그, 문서 채번
  auth/ user/ item/ partner/ warehouse/
  stock/      재고, 수불 이력, 창고 이동, 재고 조정
  purchase/   발주, 입고
  sales/      수주, 출고
  dashboard/
frontend/src/
  api/        axios 클라이언트, API 타입(명세와 동일)
  auth/       로그인 상태, 역할별 접근 제어
  pages/      화면
```

도메인별 패키지 + 레이어드(controller / service / repository). 테이블 19개 규모에서 헥사고날은 인터페이스만 늘린다고 판단했다.

## 설계 문서

코드보다 설계를 먼저 확정하고 구현했다.

| 문서 | 내용 |
|---|---|
| [01 요구사항](docs/01-requirements.md) | 범위, 역할·권한 매트릭스, 기능·비기능 요구사항, 인수 시나리오 |
| [02 업무 프로세스](docs/02-process.md) | 상태도, 입고·출고·이동 처리 순서, 재고 불변식 |
| [03 ERD](docs/03-erd.md) | 테이블 19개, 제약 조건, 채번 방식 |
| [04 API 명세](docs/04-api-contract.md) | 엔드포인트·권한·에러 코드·타입 정의 |
| [05 화면 설계](docs/05-screens.md) | 화면 19개, 와이어프레임, 공통 UI 규칙 |
| [06 기술 결정](docs/06-decisions.md) | ADR 21개 (결정 / 대안 / 이유 / 트레이드오프) |
| [07 v2 확장](docs/07-v2-returns-reservation.md) | 반품·재고 예약·E2E 설계 (v1 위의 변경분) |

## 개발 환경에서 실행

터미널 3개에서 각각 (루트 기준):

```sh
docker compose up -d postgres                                              # DB만
cd backend && ./gradlew bootRun --args='--spring.profiles.active=local'    # :8080
cd frontend && npm ci && npm run dev                                       # http://localhost:5173
```

## 범위에서 제외한 것
회계·세금계산서, 결제, 로트/유효기간, 원가 계산, 모바일 화면.
각각 왜 뺐고 언제 넣을지는 [요구사항](docs/01-requirements.md#2-범위)과 [ADR-18](docs/06-decisions.md#adr-18-이번-범위에서-하지-않는-것)에 정리했다.

## 개발 방식
설계(01~06)는 팀장 역할의 Claude 세션과 함께 확정했고, 구현은 Orca로 띄운 두 에이전트에 나눠 맡겼다 — 백엔드는 Claude, 프론트엔드는 Codex. 두 에이전트는 API 명세(04)만 공유하고, 명세 변경은 팀장 승인을 거치게 했다.
