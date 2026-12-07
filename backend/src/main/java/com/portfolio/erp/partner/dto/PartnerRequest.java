package com.portfolio.erp.partner.dto;

import com.portfolio.erp.partner.PartnerType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PartnerRequest(@NotBlank @Size(max = 100) String name, @NotNull PartnerType type,
                             @NotBlank @Size(max = 20) String businessNo, @Size(max = 50) String contactName,
                             @Size(max = 30) String phone, @Email @Size(max = 100) String email, Boolean active) {}
