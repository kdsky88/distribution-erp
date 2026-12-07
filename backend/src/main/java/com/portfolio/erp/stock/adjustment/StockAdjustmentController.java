package com.portfolio.erp.stock.adjustment;

import com.portfolio.erp.common.PageResponse;
import com.portfolio.erp.stock.adjustment.dto.AdjustmentRequest;
import com.portfolio.erp.stock.adjustment.dto.StockAdjustmentResponse;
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
@RequestMapping("/api/stock-adjustments")
@RequiredArgsConstructor
public class StockAdjustmentController {
    private final StockAdjustmentService service;

    @GetMapping
    public PageResponse<StockAdjustmentResponse> search(
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @ParameterObject @PageableDefault(sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.search(warehouseId, from, to, pageable);
    }

    @GetMapping("/{id}")
    public StockAdjustmentResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE')")
    public StockAdjustmentResponse create(@Valid @RequestBody AdjustmentRequest req) {
        return service.create(req);
    }
}
