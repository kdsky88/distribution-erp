package com.portfolio.erp.partner.dto;

import com.portfolio.erp.partner.Partner;
import com.portfolio.erp.partner.PartnerType;

import java.time.OffsetDateTime;

public record PartnerResponse(Long id, String name, PartnerType type, String businessNo, String contactName,
                              String phone, String email, boolean active, OffsetDateTime createdAt) {
    public static PartnerResponse from(Partner p) {
        return new PartnerResponse(p.getId(), p.getName(), p.getType(), p.getBusinessNo(), p.getContactName(),
                p.getPhone(), p.getEmail(), p.isActive(), p.getCreatedAt());
    }
}
