package com.portfolio.erp.stock;

/** 재고 변동 1건. quantity는 부호 있음(+증가/−감소). */
public record StockChange(Long itemId, Long warehouseId, int quantity, LedgerType type) {
    record Key(Long itemId, Long warehouseId) implements Comparable<Key> {
        @Override
        public int compareTo(Key o) {
            int c = itemId.compareTo(o.itemId);
            return c != 0 ? c : warehouseId.compareTo(o.warehouseId);
        }
    }

    Key key() {
        return new Key(itemId, warehouseId);
    }
}
