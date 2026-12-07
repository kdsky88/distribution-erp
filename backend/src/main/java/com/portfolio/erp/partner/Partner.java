package com.portfolio.erp.partner;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Partner {
    public enum Type { CUSTOMER, SUPPLIER }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private String name;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Type type;
    private String businessNo;
    private String contact;
    private String phone;
    private String email;
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);

    public Partner(PartnerDto.Request r) {
        update(r);
    }

    public void update(PartnerDto.Request r) {
        this.name = r.name();
        this.type = r.type();
        this.businessNo = r.businessNo();
        this.contact = r.contact();
        this.phone = r.phone();
        this.email = r.email();
    }
}
