package com.portfolio.erp.sales;

import com.portfolio.erp.common.PageResponse;
import com.portfolio.erp.sales.dto.SalesReturnResponse;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/** 등록은 POST /api/shipments/{id}/returns (ShipmentController). */
@RestController
@RequestMapping("/api/sales-returns")
@RequiredArgsConstructor
public class SalesReturnController {
    private final SalesReturnService service;

    @GetMapping
    public PageResponse<SalesReturnResponse> search(
            @RequestParam(required = false) String keyword, @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @ParameterObject @PageableDefault(sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.search(keyword, customerId, warehouseId, from, to, pageable);
    }

    @GetMapping("/{id}")
    public SalesReturnResponse get(@PathVariable Long id) {
        return service.get(id);
    }
}
