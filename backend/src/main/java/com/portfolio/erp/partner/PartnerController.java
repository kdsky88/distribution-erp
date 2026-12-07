package com.portfolio.erp.partner;

import com.portfolio.erp.common.PageResponse;
import com.portfolio.erp.partner.dto.PartnerRequest;
import com.portfolio.erp.partner.dto.PartnerResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/partners")
@RequiredArgsConstructor
public class PartnerController {
    private final PartnerService service;

    @GetMapping
    public PageResponse<PartnerResponse> search(@RequestParam(required = false) String keyword,
                                                @RequestParam(required = false) PartnerType type,
                                                @RequestParam(required = false) Boolean active,
                                                @ParameterObject @PageableDefault(sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.search(keyword, type, active, pageable);
    }

    @GetMapping("/{id}")
    public PartnerResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public PartnerResponse create(@Valid @RequestBody PartnerRequest req) {
        return service.create(req);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public PartnerResponse update(@PathVariable Long id, @Valid @RequestBody PartnerRequest req) {
        return service.update(id, req);
    }
}
