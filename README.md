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
- **판매** — 수주서 작성 → 확정 → **부분출고**(창고 재고 확인) → 완료 / 잔량 마감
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
재고 10개에 "3개 출고" 요청 10개가 동시에 들어와도 정확히 3건만 성공한다.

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
| 대조 실험: 재고 락 제거 | 10건 모두 성공 → 테스트 실패 (락이 실제로 막고 있음을 확인) |

검토한 대안(조건부 UPDATE, 낙관적 락, Redis 분산 락)과 선택 이유: [ADR-03](docs/06-decisions.md#adr-03-재고-동시성-비관적-락)

### 2. 재고는 이력의 합계와 항상 일치한다
- 재고를 바꾸는 코드는 `StockService` **한 곳뿐**이고, 재고와 수불 이력을 같은 트랜잭션에서 함께 기록한다.
- 모든 통합 테스트가 끝날 때마다 SQL로 불변식을 검증한다: `현재 재고 = Σ 이력`, `재고 ≥ 0`, `0 ≤ 처리완료 ≤ 주문수량`.

### 3. 문서 번호는 동시에 만들어도 겹치지 않는다
`PO-20261207-0001` 형식의 번호를 `COUNT(*)+1`이 아니라 한 문장 UPSERT로 채번한다. 업무와 같은 트랜잭션이라 롤백되면 번호도 롤백되어 결번이 없다.

```sql
INSERT INTO document_sequences (doc_type, seq_date, last_seq) VALUES (:type, :date, 1)
ON CONFLICT (doc_type, seq_date) DO UPDATE SET last_seq = document_sequences.last_seq + 1
RETURNING last_seq;
```

### 4. 실제 DB로 테스트한다 — 184개
H2가 아니라 **Testcontainers PostgreSQL**. `FOR UPDATE`, `ON CONFLICT`, CHECK 제약이 운영 DB와 똑같이 동작해야 동시성 테스트가 의미 있기 때문.

| 테스트 | 수 |
|---|---|
| 인수 시나리오 (요구사항 문서의 업무 흐름 5개) | 5 |
| 상태 전이 (허용 / 409) | 17 |
| 권한 매트릭스 (엔드포인트 37개 × 역할 4개, 403/401) | 149 |
| 동시성 | 3 |
| API 계약 (에러 코드, 검증, 응답 형식) | 10 |

```sh
cd backend && ./gradlew test   # Docker 필요
```

### 5. 그 밖의 결정
- **DB가 지키는 규칙:** Flyway로 CHECK·UNIQUE를 DDL에 명시, `ddl-auto=validate`로 엔티티와 스키마 불일치 시 기동 실패
- **감사 로그:** AOP·Envers 대신 서비스에서 명시적으로 기록 — "확정", "마감" 같은 업무 의미를 남기기 위해
- **권한:** 컨트롤러마다 `@PreAuthorize`, API 명세의 권한 열과 1:1 대응
- **시드 데이터:** SQL이 아니라 서비스 메서드를 호출해 생성 — 시드도 불변식을 지킨다

전체 18개 결정과 각각의 대안·트레이드오프: [06-decisions.md](docs/06-decisions.md)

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
| [06 기술 결정](docs/06-decisions.md) | ADR 18개 (결정 / 대안 / 이유 / 트레이드오프) |

## 개발 환경에서 실행

터미널 3개에서 각각 (루트 기준):

```sh
docker compose up -d postgres                                              # DB만
cd backend && ./gradlew bootRun --args='--spring.profiles.active=local'    # :8080
cd frontend && npm ci && npm run dev                                       # http://localhost:5173
```

## 범위에서 제외한 것
회계·세금계산서, 결제, 로트/유효기간, 반품, 수주 확정 시 재고 예약, 원가 계산, 모바일 화면.
각각 왜 뺐고 언제 넣을지는 [요구사항](docs/01-requirements.md#2-범위)과 [ADR-18](docs/06-decisions.md#adr-18-이번-범위에서-하지-않는-것)에 정리했다.

## 개발 방식
설계(01~06)는 팀장 역할의 Claude 세션과 함께 확정했고, 구현은 Orca로 띄운 두 에이전트에 나눠 맡겼다 — 백엔드는 Claude, 프론트엔드는 Codex. 두 에이전트는 API 명세(04)만 공유하고, 명세 변경은 팀장 승인을 거치게 했다.
