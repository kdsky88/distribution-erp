package com.portfolio.erp.stock;

import com.portfolio.erp.common.PageResponse;
import com.portfolio.erp.stock.dto.LedgerEntry;
import com.portfolio.erp.stock.dto.StockRow;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class StockController {
    private final StockService service;

    @GetMapping("/stocks")
    public PageResponse<StockRow> stocks(@RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) Long warehouseId,
                                         @RequestParam(defaultValue = "false") boolean lowStockOnly,
                                         @ParameterObject @PageableDefault Pageable pageable) {
        return service.search(keyword, warehouseId, lowStockOnly, pageable);
    }

    @GetMapping("/stock-ledger")
    public PageResponse<LedgerEntry> ledger(
            @RequestParam(required = false) Long itemId, @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) LedgerType type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @ParameterObject @PageableDefault(sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.ledger(itemId, warehouseId, type, from, to, pageable);
    }
}
