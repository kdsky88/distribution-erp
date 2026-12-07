# 02. 업무 프로세스

요구사항(01)의 기능이 실제로 어떤 순서와 규칙으로 흘러가는지 정의한다. 다이어그램은 Mermaid(GitHub에서 렌더링).

## 1. 전체 흐름

```mermaid
flowchart LR
    subgraph 구매
        PO[발주서 작성] --> POC[발주 확정] --> GR[입고 처리]
    end
    subgraph 판매
        SO[수주서 작성] --> SOC[수주 확정] --> SH[출고 처리]
    end
    subgraph 재고
        STK[(창고별 재고)]
        LEDGER[(수불 이력)]
        TR[창고 간 이동]
        ADJ[재고 조정]
    end
    GR -- "+수량" --> STK
    SH -- "-수량" --> STK
    TR -- "-출발 / +도착" --> STK
    ADJ -- "±수량" --> STK
    STK -. "모든 변동 기록" .-> LEDGER
```

**핵심 원칙:** 재고(`창고별 재고`)는 오직 4가지 경로(입고·출고·이동·조정)로만 바뀌고, 매번 수불 이력을 남긴다. 화면이나 API에서 재고 수량을 직접 수정하는 경로는 없다.

## 2. 전표 구조
부분입고/부분출고를 지원하기 위해 **주문서와 처리 전표를 분리**한다.

| 주문서 (무엇을 얼마나 사고팔기로 했나) | 처리 전표 (실제로 언제 어디로 얼마나 움직였나) |
|---|---|
| 발주서 (PO) + 발주 라인 | 입고 전표 (GR) + 입고 라인 — 발주 1건에 여러 건 |
| 수주서 (SO) + 수주 라인 | 출고 전표 (SH) + 출고 라인 — 수주 1건에 여러 건 |

- 주문 라인은 `주문수량`과 `처리완료수량`(입고/출고된 누계)을 가진다. `잔량 = 주문수량 - 처리완료수량`.
- 처리 전표는 한 번 생성되면 수정·삭제하지 않는다(실물 이동의 기록). 잘못 처리했으면 재고 조정으로 바로잡는다.

### 문서 번호 규칙
| 문서 | 형식 | 예 |
|---|---|---|
| 발주서 | `PO-yyyyMMdd-####` | PO-20261207-0001 |
| 입고 전표 | `GR-yyyyMMdd-####` | GR-20261207-0001 |
| 수주서 | `SO-yyyyMMdd-####` | SO-20261207-0001 |
| 출고 전표 | `SH-yyyyMMdd-####` | SH-20261207-0001 |
| 창고 이동 | `TR-yyyyMMdd-####` | TR-20261207-0001 |
| 재고 조정 | `AJ-yyyyMMdd-####` | AJ-20261207-0001 |

일련번호는 문서 종류·일자별로 1부터 증가.

## 3. 발주(PO) 상태

```mermaid
stateDiagram-v2
    [*] --> DRAFT: 발주서 작성
    DRAFT --> DRAFT: 수정
    DRAFT --> CONFIRMED: 확정
    DRAFT --> CANCELLED: 취소
    CONFIRMED --> CANCELLED: 취소 (입고 0건일 때만)
    CONFIRMED --> PARTIAL: 일부 입고
    CONFIRMED --> COMPLETED: 전량 입고
    PARTIAL --> PARTIAL: 추가 입고 (잔량 남음)
    PARTIAL --> COMPLETED: 잔량 전부 입고
    PARTIAL --> CLOSED: 잔량 마감
    COMPLETED --> [*]
    CLOSED --> [*]
    CANCELLED --> [*]
```

| 규칙 | 내용 |
|---|---|
| 수정 | DRAFT에서만 헤더·라인 수정 가능 |
| 취소 | DRAFT, 또는 입고 이력이 없는 CONFIRMED만 |
| 잔량 마감(CLOSED) | 공급사가 남은 수량을 못 보내는 경우. PARTIAL에서만, 이후 입고 불가 |
| 그 외 전이 | 409 CONFLICT |

## 4. 수주(SO) 상태
발주와 같은 상태 기계를 쓴다 (입고 → 출고로 대응).

```mermaid
stateDiagram-v2
    [*] --> DRAFT: 수주서 작성
    DRAFT --> CONFIRMED: 확정
    DRAFT --> CANCELLED: 취소
    CONFIRMED --> CANCELLED: 취소 (출고 0건일 때만)
    CONFIRMED --> PARTIAL: 일부 출고
    CONFIRMED --> COMPLETED: 전량 출고
    PARTIAL --> PARTIAL: 추가 출고
    PARTIAL --> COMPLETED: 잔량 전부 출고
    PARTIAL --> CLOSED: 잔량 마감
```

> ~~확정 시점에 재고를 예약하지 않는다.~~ **v2에서 변경:** 확정 시 가용재고를 검사해 예약한다 → [07 §2.3](07-v2-returns-reservation.md#23-수주-확정-변경)

## 5. 입고 처리

```mermaid
sequenceDiagram
    actor W as 창고담당
    participant API as 입고 API
    participant DB as DB (단일 트랜잭션)
    W->>API: 입고 요청 (발주ID, 창고, 라인별 수량)
    API->>DB: 발주 조회 + 행 잠금
    alt 상태가 CONFIRMED/PARTIAL 아님
        API-->>W: 409 CONFLICT
    else 입고수량 > 라인 잔량 또는 ≤ 0
        API-->>W: 400 VALIDATION_ERROR
    else 정상
        API->>DB: 입고 전표 + 라인 생성
        API->>DB: 창고별 재고 += 수량 (없으면 행 생성)
        API->>DB: 수불 이력 기록 (유형 RECEIPT)
        API->>DB: 발주 라인 처리완료수량 += 수량
        API->>DB: 발주 상태 갱신 (PARTIAL / COMPLETED)
        API->>DB: 감사 로그
        API-->>W: 201 입고 전표
    end
```

- 과입고(잔량 초과) 불허.
- 라인 일부만 입고해도 된다(수량 0인 라인은 요청에서 생략).

## 6. 출고 처리 (동시성 포인트)

```mermaid
sequenceDiagram
    actor W as 창고담당
    participant API as 출고 API
    participant DB as DB (단일 트랜잭션)
    W->>API: 출고 요청 (수주ID, 창고, 라인별 수량)
    API->>DB: 수주 조회 + 행 잠금
    alt 상태/수량 검증 실패
        API-->>W: 409 / 400
    else
        API->>DB: 해당 창고·품목 재고 행 잠금 (품목ID 순서로)
        alt 재고 < 출고수량 (한 라인이라도)
            API-->>W: 400 INSUFFICIENT_STOCK (전체 롤백)
        else
            API->>DB: 출고 전표 + 라인 생성
            API->>DB: 창고별 재고 -= 수량
            API->>DB: 수불 이력 (유형 SHIPMENT)
            API->>DB: 수주 라인 처리완료수량, 상태 갱신
            API->>DB: 감사 로그
            API-->>W: 201 출고 전표
        end
    end
```

- **동시성:** 같은 재고를 두 요청이 동시에 차감하면 재고 행 잠금으로 직렬화되어, 늦게 온 요청은 갱신된 수량으로 다시 검증된다. 잠금은 항상 품목ID 오름차순으로 걸어 교착(deadlock)을 피한다. 구체적 방식(비관적 락 vs 조건부 UPDATE)은 06-decisions에서 결정.
- **원자성:** 한 라인이라도 재고가 부족하면 출고 전체가 실패한다(일부 라인만 출고하려면 요청에서 그 라인만 보낸다).

## 7. 창고 간 이동

```mermaid
sequenceDiagram
    actor W as 창고담당
    participant API as 이동 API
    participant DB as DB (단일 트랜잭션)
    W->>API: 이동 요청 (출발창고, 도착창고, 품목·수량 목록)
    API->>DB: 출발·도착 재고 행 잠금 (품목ID, 창고ID 순서)
    alt 출발 = 도착 또는 출발 재고 부족
        API-->>W: 400
    else
        API->>DB: 이동 전표 생성
        API->>DB: 출발 재고 -= 수량, 도착 재고 += 수량
        API->>DB: 수불 이력 2건 (TRANSFER_OUT, TRANSFER_IN)
        API-->>W: 201
    end
```

이동 전후 품목의 전 창고 합계 재고는 변하지 않는다.

## 8. 재고 조정
- 창고·품목별로 **실사 수량**을 입력하면 `차이 = 실사 - 현재`를 계산해 반영 (사유 필수).
- 차이가 0이면 거부. 결과 재고는 음수 불가(실사 수량 ≥ 0).
- 수불 이력 유형 ADJUSTMENT, 수량은 ± 차이.

## 9. 수불 이력과 불변식
| 유형 | 부호 | 원천 문서 |
|---|---|---|
| RECEIPT | + | 입고 전표 |
| SHIPMENT | − | 출고 전표 |
| TRANSFER_OUT | − | 이동 전표 |
| TRANSFER_IN | + | 이동 전표 |
| ADJUSTMENT | ± | 조정 전표 |

각 이력은 `품목, 창고, 증감수량, 변동 후 재고, 원천문서 유형·ID, 처리자, 시각`을 가진다.

**불변식 (테스트로 검증):**
1. 모든 품목·창고에 대해 `현재 재고 = Σ 수불 이력 증감수량`
2. 어떤 시점에도 `현재 재고 ≥ 0`
3. 모든 주문 라인에 대해 `0 ≤ 처리완료수량 ≤ 주문수량`

## 10. 감사 로그
| 기록 대상 | 행위 |
|---|---|
| 기준정보(품목·거래처·창고), 사용자 | CREATE, UPDATE, DEACTIVATE |
| 발주·수주 | CREATE, UPDATE, CONFIRM, CANCEL, CLOSE |
| 입고·출고·이동·조정 전표 | CREATE |
| 인증 | LOGIN_SUCCESS, LOGIN_FAILURE |

항목: `처리자, 시각, 행위, 대상 유형, 대상 ID, 요약(변경 전/후 핵심 필드 JSON)`, 업무 트랜잭션과 같은 트랜잭션에서 기록(업무가 롤백되면 로그도 롤백). 단, 로그인 실패는 별도 기록.

## 11. 역할별 처리 주체 요약
| 단계 | 처리 역할 |
|---|---|
| 발주 작성·확정·취소·마감 | PURCHASE, ADMIN |
| 입고 | WAREHOUSE, ADMIN |
| 수주 작성·확정·취소·마감 | SALES, ADMIN |
| 출고 | WAREHOUSE, ADMIN |
| 이동·조정 | WAREHOUSE, ADMIN |
