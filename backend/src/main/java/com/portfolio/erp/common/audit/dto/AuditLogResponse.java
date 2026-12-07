package com.portfolio.erp.common.audit.dto;

import com.portfolio.erp.common.audit.AuditAction;
import com.portfolio.erp.common.audit.AuditLog;

import java.time.OffsetDateTime;
import java.util.Map;

public record AuditLogResponse(Long id, Long userId, String username, AuditAction action, String targetType,
                               Long targetId, Map<String, Object> detail, OffsetDateTime createdAt) {
    public static AuditLogResponse from(AuditLog a) {
        return new AuditLogResponse(a.getId(), a.getUserId(), a.getUsername(), a.getAction(), a.getTargetType(),
                a.getTargetId(), a.getDetail(), a.getCreatedAt());
    }
}
