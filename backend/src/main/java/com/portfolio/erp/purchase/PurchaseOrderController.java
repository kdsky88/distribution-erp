package com.portfolio.erp.purchase;

import com.portfolio.erp.common.OrderStatus;
import com.portfolio.erp.common.PageResponse;
import com.portfolio.erp.purchase.dto.GoodsReceiptResponse;
import com.portfolio.erp.purchase.dto.PurchaseOrderRequest;
import com.portfolio.erp.purchase.dto.PurchaseOrderResponse;
import com.portfolio.erp.purchase.dto.ReceiptRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/purchase-orders")
@RequiredArgsConstructor
public class PurchaseOrderController {
    private final PurchaseOrderService service;
    private final GoodsReceiptService receiptService;

    @GetMapping
    public PageResponse<PurchaseOrderResponse> search(
            @RequestParam(required = false) String keyword, @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @ParameterObject @PageableDefault(sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.search(keyword, status, supplierId, from, to, pageable);
    }

    @GetMapping("/{id}")
    public PurchaseOrderResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','PURCHASE')")
    public PurchaseOrderResponse create(@Valid @RequestBody PurchaseOrderRequest req) {
        return service.create(req);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','PURCHASE')")
    public PurchaseOrderResponse update(@PathVariable Long id, @Valid @RequestBody PurchaseOrderRequest req) {
        return service.update(id, req);
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAnyRole('ADMIN','PURCHASE')")
    public PurchaseOrderResponse confirm(@PathVariable Long id) {
        return service.confirm(id);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN','PURCHASE')")
    public PurchaseOrderResponse cancel(@PathVariable Long id) {
        return service.cancel(id);
    }

    @PostMapping("/{id}/close")
    @PreAuthorize("hasAnyRole('ADMIN','PURCHASE')")
    public PurchaseOrderResponse close(@PathVariable Long id) {
        return service.close(id);
    }

    @PostMapping("/{id}/receipts")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE')")
    public GoodsReceiptResponse receive(@PathVariable Long id, @Valid @RequestBody ReceiptRequest req) {
        return receiptService.receive(id, req);
    }
}
