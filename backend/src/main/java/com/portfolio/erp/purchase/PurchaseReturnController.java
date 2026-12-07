package com.portfolio.erp.purchase;

import com.portfolio.erp.common.PageResponse;
import com.portfolio.erp.purchase.dto.PurchaseReturnResponse;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/** 등록은 POST /api/goods-receipts/{id}/returns (GoodsReceiptController). */
@RestController
@RequestMapping("/api/purchase-returns")
@RequiredArgsConstructor
public class PurchaseReturnController {
    private final PurchaseReturnService service;

    @GetMapping
    public PageResponse<PurchaseReturnResponse> search(
            @RequestParam(required = false) String keyword, @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @ParameterObject @PageableDefault(sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.search(keyword, supplierId, warehouseId, from, to, pageable);
    }

    @GetMapping("/{id}")
    public PurchaseReturnResponse get(@PathVariable Long id) {
        return service.get(id);
    }
}
