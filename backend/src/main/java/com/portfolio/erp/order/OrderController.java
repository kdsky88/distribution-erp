package com.portfolio.erp.order;

import com.portfolio.erp.common.PageResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {
    private final OrderService service;

    @GetMapping
    public PageResponse<OrderDto.Response> list(@RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size,
                                                @RequestParam(required = false) SalesOrder.Status status,
                                                @RequestParam(defaultValue = "") String keyword) {
        return service.list(keyword.trim(), status, PageResponse.newestFirst(page, size));
    }

    @GetMapping("/{id}")
    public OrderDto.Response get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderDto.Response create(@Valid @RequestBody OrderDto.Request req) {
        return service.create(req);
    }

    @PostMapping("/{id}/confirm")
    public OrderDto.Response confirm(@PathVariable Long id) {
        return service.confirm(id);
    }

    @PostMapping("/{id}/ship")
    public OrderDto.Response ship(@PathVariable Long id, Principal principal) {
        return service.ship(id, principal.getName());
    }

    @PostMapping("/{id}/cancel")
    public OrderDto.Response cancel(@PathVariable Long id) {
        return service.cancel(id);
    }
}
