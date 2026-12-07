package com.portfolio.erp.partner;

import com.portfolio.erp.common.PageResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/partners")
@RequiredArgsConstructor
public class PartnerController {
    private final PartnerService service;

    @GetMapping
    public PageResponse<PartnerDto.Response> list(@RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int size,
                                                  @RequestParam(defaultValue = "") String keyword,
                                                  @RequestParam(required = false) Partner.Type type) {
        return service.list(keyword.trim(), type, PageResponse.newestFirst(page, size));
    }

    @GetMapping("/{id}")
    public PartnerDto.Response get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PartnerDto.Response create(@Valid @RequestBody PartnerDto.Request req) {
        return service.create(req);
    }

    @PutMapping("/{id}")
    public PartnerDto.Response update(@PathVariable Long id, @Valid @RequestBody PartnerDto.Request req) {
        return service.update(id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
