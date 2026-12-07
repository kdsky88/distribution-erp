package com.portfolio.erp.stock;

import com.portfolio.erp.common.PageResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@RestController
@RequestMapping("/api/stock/movements")
@RequiredArgsConstructor
public class StockController {
    private final StockService service;

    @GetMapping
    public PageResponse<StockDto.Response> list(@RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size,
                                                @RequestParam(required = false) Long itemId,
                                                @RequestParam(required = false) StockMovement.Type type) {
        return service.list(itemId, type, PageResponse.newestFirst(page, size));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public StockDto.Response create(@Valid @RequestBody StockDto.Request req, Principal principal) {
        return service.create(req, principal.getName());
    }
}
