package com.portfolio.erp.partner;

import com.portfolio.erp.common.BaseEntity;
import com.portfolio.erp.partner.dto.PartnerRequest;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "partners")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Partner extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private String name;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PartnerType type;
    @Column(nullable = false, unique = true)
    private String businessNo;
    private String contactName;
    private String phone;
    private String email;
    private boolean active = true;

    public Partner(PartnerRequest r) {
        update(r);
    }

    public void update(PartnerRequest r) {
        this.name = r.name();
        this.type = r.type();
        this.businessNo = r.businessNo().trim();
        this.contactName = r.contactName();
        this.phone = r.phone();
        this.email = r.email();
        if (r.active() != null) this.active = r.active();
    }
}
