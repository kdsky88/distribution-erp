package com.portfolio.erp.sales;

import com.portfolio.erp.common.PageResponse;
import com.portfolio.erp.sales.dto.ShipmentResponse;
import com.portfolio.erp.sales.dto.SalesReturnRequest;
import com.portfolio.erp.sales.dto.SalesReturnResponse;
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
@RequestMapping("/api/shipments")
@RequiredArgsConstructor
public class ShipmentController {
    private final ShipmentService service;
    private final SalesReturnService salesReturnService;

    @GetMapping
    public PageResponse<ShipmentResponse> search(
            @RequestParam(required = false) Long salesOrderId, @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @ParameterObject @PageableDefault(sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.search(salesOrderId, warehouseId, from, to, pageable);
    }

    @GetMapping("/{id}")
    public ShipmentResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    /** 07 §5.1: 반품 등록 (A, W). */
    @PostMapping("/{id}/returns")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE')")
    public SalesReturnResponse createReturn(@PathVariable Long id, @Valid @RequestBody SalesReturnRequest req) {
        return salesReturnService.create(id, req);
    }
}
