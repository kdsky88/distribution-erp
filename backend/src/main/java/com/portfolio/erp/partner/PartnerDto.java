package com.portfolio.erp.partner;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

public final class PartnerDto {
    private PartnerDto() {}

    public record Request(@NotBlank String name, @NotNull Partner.Type type, String businessNo,
                          String contact, String phone, @Email String email) {}

    public record Response(Long id, String name, Partner.Type type, String businessNo,
                           String contact, String phone, String email, LocalDateTime createdAt) {
        public static Response from(Partner p) {
            return new Response(p.getId(), p.getName(), p.getType(), p.getBusinessNo(),
                    p.getContact(), p.getPhone(), p.getEmail(), p.getCreatedAt());
        }
    }
}
