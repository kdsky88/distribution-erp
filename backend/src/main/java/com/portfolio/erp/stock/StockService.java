package com.portfolio.erp.stock;

import com.portfolio.erp.common.ApiException;
import com.portfolio.erp.common.PageResponse;
import com.portfolio.erp.item.Item;
import com.portfolio.erp.item.ItemRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
@RequiredArgsConstructor
public class StockService {
    private final StockMovementRepository movements;
    private final ItemRepository items;

    @Transactional(readOnly = true)
    public PageResponse<StockDto.Response> list(Long itemId, StockMovement.Type type, Pageable pageable) {
        return PageResponse.of(movements.search(itemId, type, pageable).map(StockDto.Response::from));
    }

    public StockDto.Response create(StockDto.Request r, String username) {
        return StockDto.Response.from(record(r.itemId(), r.type(), r.quantity(), r.note(), username));
    }

    /** 재고 이동 기록 + 품목 현재고 반영. 주문 출고에서도 사용(호출자 트랜잭션에 참여). */
    public StockMovement record(Long itemId, StockMovement.Type type, int quantity, String note, String username) {
        Item item = items.findForUpdate(itemId).orElseThrow(() -> ApiException.notFound("품목"));
        int delta = switch (type) {
            case IN -> quantity;
            case OUT -> -quantity;
            case ADJUST -> quantity;
        };
        if (type != StockMovement.Type.ADJUST && quantity <= 0) {
            throw ApiException.badRequest("quantity: IN/OUT 수량은 1 이상이어야 합니다.");
        }
        if (type == StockMovement.Type.ADJUST && quantity == 0) {
            throw ApiException.badRequest("quantity: ADJUST 수량은 0일 수 없습니다.");
        }
        if (item.getCurrentStock() + delta < 0) {
            throw ApiException.insufficientStock("재고가 부족합니다. (%s: 현재 %d, 요청 %d)"
                    .formatted(item.getName(), item.getCurrentStock(), Math.abs(delta)));
        }
        item.changeStock(delta);
        return movements.save(new StockMovement(item, type, quantity, note, username));
    }
}
