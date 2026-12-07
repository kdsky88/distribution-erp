package com.portfolio.erp.stock;

import com.portfolio.erp.common.PageResponse;
import com.portfolio.erp.common.Specs;
import com.portfolio.erp.common.error.BusinessException;
import com.portfolio.erp.common.error.ErrorCode;
import com.portfolio.erp.common.security.CurrentUser;
import com.portfolio.erp.item.Item;
import com.portfolio.erp.item.ItemRepository;
import com.portfolio.erp.stock.dto.LedgerEntry;
import com.portfolio.erp.stock.dto.StockRow;
import com.portfolio.erp.user.User;
import com.portfolio.erp.user.UserRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * ADR-05: 재고를 바꾸는 유일한 진입점. 재고 행 변경과 수불 이력 기록을 항상 함께 한다
 * → 불변식 "현재 재고 = Σ 이력"이 코드 구조로 보장된다.
 */
@Service
@RequiredArgsConstructor
public class StockService {
    private final StockRepository stocks;
    private final StockLedgerRepository ledger;
    private final ItemRepository items;
    private final UserRepository users;
    private final EntityManager em;

    /**
     * 변동을 적용하고 이력을 남긴다. 호출자 트랜잭션에 참여(MANDATORY).
     * 잠금 순서: 호출자가 주문 행을 먼저 잠근 뒤 이 메서드가 재고 행을 (품목ID, 창고ID) 순으로 잠근다 (ADR-04).
     * 한 건이라도 재고가 부족하면 INSUFFICIENT_STOCK → 호출자 트랜잭션 전체 롤백.
     * ponytail: ADR-05 초안 시그니처의 LedgerType을 StockChange로 옮겼다 — 이동(OUT+IN)을 한 번의 잠금 쿼리로 처리하려고.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<StockLedger> apply(List<StockChange> changes, RefType refType, Long refId) {
        changes.stream().filter(c -> c.quantity() > 0).map(StockChange::key).distinct().sorted()
                .forEach(k -> stocks.ensureRow(k.itemId(), k.warehouseId()));
        Map<StockChange.Key, Stock> locked = lock(changes.stream().map(StockChange::key).toList());
        User actor = users.getReferenceById(CurrentUser.get().id());

        List<StockLedger> entries = new ArrayList<>();
        for (StockChange c : changes) {
            if (c.quantity() == 0) throw BusinessException.invalid("재고 변동 수량은 0일 수 없습니다.");
            Stock stock = locked.get(c.key());
            int current = stock == null ? 0 : stock.getQuantity();
            if (current + c.quantity() < 0) {
                Item item = items.findById(c.itemId()).orElseThrow(() -> BusinessException.notFound("품목"));
                throw new BusinessException(ErrorCode.INSUFFICIENT_STOCK,
                        "재고가 부족합니다: %s (현재 %d, 요청 %d)".formatted(item.getName(), current, -c.quantity()));
            }
            stock.change(c.quantity());
            entries.add(ledger.save(new StockLedger(stock, c.type(), c.quantity(), refType, refId, actor)));
        }
        return entries;
    }

    /** 재고 조정용: 행을 보장·잠근 뒤 현재 수량을 읽는다 (조회와 반영 사이 변동 방지). */
    @Transactional(propagation = Propagation.MANDATORY)
    public Map<Long, Integer> lockQuantities(Long warehouseId, Collection<Long> itemIds) {
        List<StockChange.Key> keys = itemIds.stream().map(id -> new StockChange.Key(id, warehouseId)).sorted().toList();
        keys.forEach(k -> stocks.ensureRow(k.itemId(), k.warehouseId()));
        Map<StockChange.Key, Stock> locked = lock(keys);
        return keys.stream().collect(Collectors.toMap(StockChange.Key::itemId, k -> locked.get(k).getQuantity()));
    }

    private Map<StockChange.Key, Stock> lock(Collection<StockChange.Key> keys) {
        Set<Long> itemIds = keys.stream().map(StockChange.Key::itemId).collect(Collectors.toSet());
        Set<Long> warehouseIds = keys.stream().map(StockChange.Key::warehouseId).collect(Collectors.toSet());
        return stocks.lockAll(itemIds, warehouseIds).stream().collect(Collectors.toMap(
                s -> new StockChange.Key(s.getItem().getId(), s.getWarehouse().getId()), Function.identity()));
    }

    @Transactional(readOnly = true)
    public Map<Long, Integer> totalsByItem(Collection<Long> itemIds) {
        if (itemIds.isEmpty()) return Map.of();
        return stocks.sumByItem(itemIds).stream()
                .collect(Collectors.toMap(r -> (Long) r[0], r -> ((Number) r[1]).intValue()));
    }

    /** 품목별 예약수량 (ADR-19: 저장하지 않고 매번 계산). */
    @Transactional(readOnly = true)
    public Map<Long, Integer> reservedByItem(Collection<Long> itemIds) {
        if (itemIds.isEmpty()) return Map.of();
        return stocks.reservedByItem(itemIds).stream()
                .collect(Collectors.toMap(r -> ((Number) r[0]).longValue(), r -> ((Number) r[1]).intValue()));
    }

    /**
     * 07 RS-03/RS-05: 품목 행을 품목ID 순으로 잠근 뒤 가용재고(전 창고 합계 − 예약) ≥ 필요수량 인지 검사.
     * 같은 품목의 수주 확정·구매 반품이 이 잠금으로 직렬화된다. 잠금 순서: 주문/원 전표 → 품목 → 재고 (07 §2.4).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireAvailable(Map<Long, Integer> requiredByItem) {
        List<Item> locked = items.lockAll(new TreeSet<>(requiredByItem.keySet()));
        Map<Long, Integer> totals = totalsByItem(requiredByItem.keySet());
        Map<Long, Integer> reserved = reservedByItem(requiredByItem.keySet());
        List<String> shortages = new ArrayList<>();
        for (Item item : locked) {
            int available = totals.getOrDefault(item.getId(), 0) - reserved.getOrDefault(item.getId(), 0);
            int required = requiredByItem.get(item.getId());
            if (required > available) shortages.add("%s(필요 %d, 가용 %d)".formatted(item.getName(), required, available));
        }
        if (!shortages.isEmpty()) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_STOCK, "가용재고가 부족합니다: " + String.join(", ", shortages));
        }
    }

    /** 품목별 재고 + 창고별 분포. warehouseId: 그 창고에 행이 있는 품목만. lowStockOnly: 활성 품목 중 합계 < 안전재고. */
    @Transactional(readOnly = true)
    public PageResponse<StockRow> search(String keyword, Long warehouseId, boolean lowStockOnly, Pageable pageable) {
        String pattern = "%" + (keyword == null ? "" : keyword.trim().toLowerCase()) + "%";
        List<Long> ids = stocks.findStockItemIds(pattern, warehouseId, lowStockOnly, pageable.getPageSize(), pageable.getOffset());
        long total = stocks.countStockItems(pattern, warehouseId, lowStockOnly);
        return PageResponse.of(new PageImpl<>(rows(ids), pageable, total));
    }

    private List<StockRow> rows(List<Long> itemIds) {
        if (itemIds.isEmpty()) return List.of();
        Map<Long, Item> itemMap = items.findAllById(itemIds).stream().collect(Collectors.toMap(Item::getId, Function.identity()));
        Map<Long, List<Stock>> byItem = stocks.findWithWarehouseByItemIds(itemIds).stream()
                .collect(Collectors.groupingBy(s -> s.getItem().getId()));
        Map<Long, Integer> reserved = reservedByItem(itemIds);
        return itemIds.stream().map(id -> {
            Item i = itemMap.get(id);
            List<StockRow.ByWarehouse> dist = byItem.getOrDefault(id, List.of()).stream()
                    .map(s -> new StockRow.ByWarehouse(s.getWarehouse().getId(), s.getWarehouse().getName(), s.getQuantity()))
                    .toList();
            int totalQty = dist.stream().mapToInt(StockRow.ByWarehouse::quantity).sum();
            int reservedQty = reserved.getOrDefault(id, 0);
            return new StockRow(id, i.getCode(), i.getName(), i.getUnit(), i.getSafetyStock(), totalQty, reservedQty,
                    totalQty - reservedQty, dist);
        }).toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<LedgerEntry> ledger(Long itemId, Long warehouseId, LedgerType type, LocalDate from, LocalDate to,
                                            Pageable pageable) {
        Specification<StockLedger> spec = Specification.allOf(Specs.eq("item.id", itemId),
                Specs.eq("warehouse.id", warehouseId), Specs.eq("type", type), Specs.createdBetween(from, to));
        Page<StockLedger> page = ledger.findAll(spec, pageable);
        Map<RefType, Map<Long, String>> refNos = refNos(page.getContent());
        return PageResponse.of(page.map(l -> new LedgerEntry(l.getId(), l.getItem().getId(), l.getItem().getName(),
                l.getWarehouse().getId(), l.getWarehouse().getName(), l.getType(), l.getQuantityChange(),
                l.getBalanceAfter(), l.getRefType(), l.getRefId(),
                refNos.getOrDefault(l.getRefType(), Map.of()).get(l.getRefId()),
                l.getCreatedBy().getUsername(), l.getCreatedAt())));
    }

    /** 다형 참조(ref_type/ref_id)의 전표 번호를 종류별 1쿼리로 조회. 테이블·컬럼명은 RefType 고정값. */
    private Map<RefType, Map<Long, String>> refNos(List<StockLedger> entries) {
        Map<RefType, Set<Long>> idsByType = entries.stream().collect(Collectors.groupingBy(StockLedger::getRefType,
                Collectors.mapping(StockLedger::getRefId, Collectors.toSet())));
        Map<RefType, Map<Long, String>> result = new EnumMap<>(RefType.class);
        idsByType.forEach((type, ids) -> {
            @SuppressWarnings("unchecked")
            List<Object[]> rows = em.createNativeQuery(
                            "SELECT id, " + type.getNoColumn() + " FROM " + type.getTable() + " WHERE id IN (:ids)")
                    .setParameter("ids", ids).getResultList();
            result.put(type, rows.stream().collect(Collectors.toMap(r -> ((Number) r[0]).longValue(), r -> (String) r[1])));
        });
        return result;
    }
}
