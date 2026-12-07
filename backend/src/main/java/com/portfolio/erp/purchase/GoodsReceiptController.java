package com.portfolio.erp.purchase;

import com.portfolio.erp.common.PageResponse;
import com.portfolio.erp.purchase.dto.GoodsReceiptResponse;
import com.portfolio.erp.purchase.dto.PurchaseReturnRequest;
import com.portfolio.erp.purchase.dto.PurchaseReturnResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/goods-receipts")
@RequiredArgsConstructor
public class GoodsReceiptController {
    private final GoodsReceiptService service;
    private final PurchaseReturnService purchaseReturnService;

    @GetMapping
    public PageResponse<GoodsReceiptResponse> search(
            @RequestParam(required = false) Long purchaseOrderId, @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @ParameterObject @PageableDefault(sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.search(purchaseOrderId, warehouseId, from, to, pageable);
    }

    @GetMapping("/{id}")
    public GoodsReceiptResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    /** 07 §5.1: 반품 등록 (A, W). */
    @PostMapping("/{id}/returns")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE')")
    public PurchaseReturnResponse createReturn(@PathVariable Long id, @Valid @RequestBody PurchaseReturnRequest req) {
        return purchaseReturnService.create(id, req);
    }
}
