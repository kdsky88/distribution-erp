package com.portfolio.erp.item;

import com.portfolio.erp.common.PageResponse;
import com.portfolio.erp.common.Specs;
import com.portfolio.erp.common.audit.AuditAction;
import com.portfolio.erp.common.audit.AuditService;
import com.portfolio.erp.common.audit.AuditTarget;
import com.portfolio.erp.common.error.BusinessException;
import com.portfolio.erp.common.error.ErrorCode;
import com.portfolio.erp.item.dto.ItemRequest;
import com.portfolio.erp.item.dto.ItemResponse;
import com.portfolio.erp.stock.StockService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ItemService {
    private final ItemRepository items;
    private final StockService stockService;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public PageResponse<ItemResponse> search(String keyword, Boolean active, Pageable pageable) {
        Specification<Item> spec = Specification.allOf(Specs.keyword(keyword, "code", "name"), Specs.eq("active", active));
        Page<Item> page = items.findAll(spec, pageable);
        List<Long> ids = page.map(Item::getId).getContent();
        Map<Long, Integer> totals = stockService.totalsByItem(ids);
        Map<Long, Integer> reserved = stockService.reservedByItem(ids);
        return PageResponse.of(page.map(i -> ItemResponse.of(i, totals.getOrDefault(i.getId(), 0),
                reserved.getOrDefault(i.getId(), 0))));
    }

    @Transactional(readOnly = true)
    public ItemResponse get(Long id) {
        return toResponse(find(id));
    }

    @Transactional
    public ItemResponse create(ItemRequest r) {
        if (items.existsByCode(r.code().trim())) {
            throw new BusinessException(ErrorCode.DUPLICATE, "이미 사용 중인 품목코드입니다: " + r.code());
        }
        Item item = items.save(new Item(r));
        ItemResponse res = ItemResponse.of(item, 0, 0);
        auditService.record(AuditAction.CREATE, AuditTarget.ITEM, item.getId(), Map.of("after", res));
        return res;
    }

    @Transactional
    public ItemResponse update(Long id, ItemRequest r) {
        Item item = find(id);
        ItemResponse before = toResponse(item);
        item.update(r);
        ItemResponse after = toResponse(item);
        auditService.record(before.active() && !after.active() ? AuditAction.DEACTIVATE : AuditAction.UPDATE,
                AuditTarget.ITEM, id, Map.of("before", before, "after", after));
        return after;
    }

    public Item find(Long id) {
        return items.findById(id).orElseThrow(() -> BusinessException.notFound("품목"));
    }

    /** 신규 문서용: 존재 + active 검증, id → Item. 비활성은 400. */
    public Map<Long, Item> findActive(Collection<Long> ids) {
        Map<Long, Item> found = items.findAllById(ids).stream().collect(Collectors.toMap(Item::getId, Function.identity()));
        for (Long id : ids) {
            Item item = found.get(id);
            if (item == null) throw BusinessException.notFound("품목(id=" + id + ")");
            if (!item.isActive()) throw BusinessException.invalid("비활성 품목은 선택할 수 없습니다: " + item.getName());
        }
        return found;
    }

    private ItemResponse toResponse(Item item) {
        List<Long> id = List.of(item.getId());
        return ItemResponse.of(item, stockService.totalsByItem(id).getOrDefault(item.getId(), 0),
                stockService.reservedByItem(id).getOrDefault(item.getId(), 0));
    }
}
