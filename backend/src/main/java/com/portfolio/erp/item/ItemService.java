package com.portfolio.erp.item;

import com.portfolio.erp.common.ApiException;
import com.portfolio.erp.common.PageResponse;
import com.portfolio.erp.order.SalesOrderRepository;
import com.portfolio.erp.stock.StockMovementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
@RequiredArgsConstructor
public class ItemService {
    private final ItemRepository items;
    private final StockMovementRepository movements;
    private final SalesOrderRepository orders;

    @Transactional(readOnly = true)
    public PageResponse<ItemDto.Response> list(String keyword, Pageable pageable) {
        return PageResponse.of(items.findByCodeContainingIgnoreCaseOrNameContainingIgnoreCase(keyword, keyword, pageable)
                .map(ItemDto.Response::from));
    }

    @Transactional(readOnly = true)
    public ItemDto.Response get(Long id) {
        return ItemDto.Response.from(find(id));
    }

    public ItemDto.Response create(ItemDto.Request r) {
        if (items.existsByCode(r.code())) throw duplicateCode(r.code());
        return ItemDto.Response.from(items.save(new Item(r.code(), r.name(), r.unit(), r.unitPrice(), r.safetyStock())));
    }

    public ItemDto.Response update(Long id, ItemDto.Request r) {
        Item item = find(id);
        if (items.existsByCodeAndIdNot(r.code(), id)) throw duplicateCode(r.code());
        item.update(r.code(), r.name(), r.unit(), r.unitPrice(), r.safetyStock());
        return ItemDto.Response.from(item);
    }

    public void delete(Long id) {
        Item item = find(id);
        if (movements.existsByItemId(id) || orders.existsLineByItemId(id)) {
            throw ApiException.conflict("재고 또는 주문 이력이 있는 품목은 삭제할 수 없습니다.");
        }
        items.delete(item);
    }

    public Item find(Long id) {
        return items.findById(id).orElseThrow(() -> ApiException.notFound("품목"));
    }

    private static ApiException duplicateCode(String code) {
        return ApiException.conflict("이미 사용 중인 품목코드입니다: " + code);
    }
}
