package com.portfolio.erp.item;

import com.portfolio.erp.common.PageResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/items")
@RequiredArgsConstructor
public class ItemController {
    private final ItemService service;

    @GetMapping
    public PageResponse<ItemDto.Response> list(@RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "20") int size,
                                               @RequestParam(defaultValue = "") String keyword) {
        return service.list(keyword.trim(), PageResponse.newestFirst(page, size));
    }

    @GetMapping("/{id}")
    public ItemDto.Response get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ItemDto.Response create(@Valid @RequestBody ItemDto.Request req) {
        return service.create(req);
    }

    @PutMapping("/{id}")
    public ItemDto.Response update(@PathVariable Long id, @Valid @RequestBody ItemDto.Request req) {
        return service.update(id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
