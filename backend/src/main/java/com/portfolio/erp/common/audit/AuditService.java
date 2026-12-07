package com.portfolio.erp.common.audit;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.portfolio.erp.common.PageResponse;
import com.portfolio.erp.common.Specs;
import com.portfolio.erp.common.audit.dto.AuditLogResponse;
import com.portfolio.erp.common.security.AuthUser;
import com.portfolio.erp.common.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Map;

/** ADR-09: 서비스에서 명시적으로 호출. 업무 트랜잭션에 참여(MANDATORY) → 업무 롤백 시 로그도 롤백. */
@Service
@RequiredArgsConstructor
public class AuditService {
    private final AuditLogRepository repository;
    private final ObjectMapper objectMapper;

    /** detail: 변경 전/후 핵심 필드. DTO를 넣어도 JSON 객체로 변환해 저장한다. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(AuditAction action, AuditTarget target, Long targetId, Object detail) {
        AuthUser user = CurrentUser.get();
        Map<String, Object> json = detail == null ? null : objectMapper.convertValue(detail, new TypeReference<>() {});
        repository.save(new AuditLog(user.id(), user.username(), action, target, targetId, json));
    }

    /** 인증 전 단계(로그인 성공)처럼 SecurityContext가 없을 때. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordAs(Long userId, String username, AuditAction action, AuditTarget target, Long targetId) {
        repository.save(new AuditLog(userId, username, action, target, targetId, null));
    }

    /** 로그인 실패는 업무 트랜잭션이 없으므로 별도 커밋. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordLoginFailure(String username) {
        repository.save(new AuditLog(null, username, AuditAction.LOGIN_FAILURE, AuditTarget.USER, null, null));
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> search(Long userId, AuditAction action, String targetType, Long targetId,
                                                 LocalDate from, LocalDate to, Pageable pageable) {
        Specification<AuditLog> spec = Specification.allOf(
                Specs.eq("userId", userId), Specs.eq("action", action), Specs.eq("targetType", targetType),
                Specs.eq("targetId", targetId), Specs.createdBetween(from, to));
        return PageResponse.of(repository.findAll(spec, pageable).map(AuditLogResponse::from));
    }
}
