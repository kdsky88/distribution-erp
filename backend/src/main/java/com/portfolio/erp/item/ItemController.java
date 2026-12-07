package com.portfolio.erp.item;

import com.portfolio.erp.common.OnCreate;
import com.portfolio.erp.common.PageResponse;
import com.portfolio.erp.item.dto.ItemRequest;
import com.portfolio.erp.item.dto.ItemResponse;
import jakarta.validation.groups.Default;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/items")
@RequiredArgsConstructor
public class ItemController {
    private final ItemService service;

    @GetMapping
    public PageResponse<ItemResponse> search(@RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) Boolean active,
                                             @ParameterObject @PageableDefault(sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.search(keyword, active, pageable);
    }

    @GetMapping("/{id}")
    public ItemResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ItemResponse create(@Validated({Default.class, OnCreate.class}) @RequestBody ItemRequest req) {
        return service.create(req);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ItemResponse update(@PathVariable Long id, @Validated @RequestBody ItemRequest req) {
        return service.update(id, req);
    }
}
