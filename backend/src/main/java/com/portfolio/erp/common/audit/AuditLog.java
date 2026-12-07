package com.portfolio.erp.common.audit;

import com.portfolio.erp.common.BaseEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.Map;

/** append-only. user_id는 로그인 실패 시 null. */
@Entity
@Table(name = "audit_logs")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuditLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long userId;
    @Column(nullable = false)
    private String username;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AuditAction action;
    @Column(nullable = false)
    private String targetType;
    private Long targetId;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> detail;
    @Column(nullable = false, updatable = false)
    private OffsetDateTime createdAt = BaseEntity.now();

    AuditLog(Long userId, String username, AuditAction action, AuditTarget targetType, Long targetId,
             Map<String, Object> detail) {
        this.userId = userId;
        this.username = username.length() > 50 ? username.substring(0, 50) : username;
        this.action = action;
        this.targetType = targetType.name();
        this.targetId = targetId;
        this.detail = detail;
    }
}
