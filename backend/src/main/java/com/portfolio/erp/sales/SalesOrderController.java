package com.portfolio.erp.sales;

import com.portfolio.erp.common.OrderStatus;
import com.portfolio.erp.common.PageResponse;
import com.portfolio.erp.sales.dto.ShipmentResponse;
import com.portfolio.erp.sales.dto.SalesOrderRequest;
import com.portfolio.erp.sales.dto.SalesOrderResponse;
import com.portfolio.erp.sales.dto.ShipmentRequest;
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
@RequestMapping("/api/sales-orders")
@RequiredArgsConstructor
public class SalesOrderController {
    private final SalesOrderService service;
    private final ShipmentService shipmentService;

    @GetMapping
    public PageResponse<SalesOrderResponse> search(
            @RequestParam(required = false) String keyword, @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @ParameterObject @PageableDefault(sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.search(keyword, status, customerId, from, to, pageable);
    }

    @GetMapping("/{id}")
    public SalesOrderResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','SALES')")
    public SalesOrderResponse create(@Valid @RequestBody SalesOrderRequest req) {
        return service.create(req);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','SALES')")
    public SalesOrderResponse update(@PathVariable Long id, @Valid @RequestBody SalesOrderRequest req) {
        return service.update(id, req);
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAnyRole('ADMIN','SALES')")
    public SalesOrderResponse confirm(@PathVariable Long id) {
        return service.confirm(id);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN','SALES')")
    public SalesOrderResponse cancel(@PathVariable Long id) {
        return service.cancel(id);
    }

    @PostMapping("/{id}/close")
    @PreAuthorize("hasAnyRole('ADMIN','SALES')")
    public SalesOrderResponse close(@PathVariable Long id) {
        return service.close(id);
    }

    @PostMapping("/{id}/shipments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE')")
    public ShipmentResponse ship(@PathVariable Long id, @Valid @RequestBody ShipmentRequest req) {
        return shipmentService.ship(id, req);
    }
}
