package com.portfolio.erp.user;

import com.portfolio.erp.common.PageResponse;
import com.portfolio.erp.common.Specs;
import com.portfolio.erp.common.audit.AuditAction;
import com.portfolio.erp.common.audit.AuditService;
import com.portfolio.erp.common.audit.AuditTarget;
import com.portfolio.erp.common.error.BusinessException;
import com.portfolio.erp.common.error.ErrorCode;
import com.portfolio.erp.common.security.CurrentUser;
import com.portfolio.erp.user.dto.UserCreateRequest;
import com.portfolio.erp.user.dto.UserResponse;
import com.portfolio.erp.user.dto.UserUpdateRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class UserService {
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> search(String keyword, Role role, Boolean active, Pageable pageable) {
        Specification<User> spec = Specification.allOf(
                Specs.keyword(keyword, "username", "name"), Specs.eq("role", role), Specs.eq("active", active));
        return PageResponse.of(users.findAll(spec, pageable).map(UserResponse::from));
    }

    @Transactional(readOnly = true)
    public UserResponse get(Long id) {
        return UserResponse.from(find(id));
    }

    @Transactional
    public UserResponse create(UserCreateRequest r) {
        if (users.existsByUsername(r.username())) {
            throw new BusinessException(ErrorCode.DUPLICATE, "이미 사용 중인 아이디입니다: " + r.username());
        }
        User user = users.save(new User(r.username(), passwordEncoder.encode(r.password()), r.name(), r.role()));
        UserResponse res = UserResponse.from(user);
        auditService.record(AuditAction.CREATE, AuditTarget.USER, user.getId(), Map.of("after", res));
        return res;
    }

    @Transactional
    public UserResponse update(Long id, UserUpdateRequest r) {
        User user = find(id);
        if (Objects.equals(id, CurrentUser.get().id()) && (!r.active() || r.role() != Role.ADMIN)) {
            throw BusinessException.invalid("자기 자신을 비활성화하거나 ADMIN 역할을 해제할 수 없습니다.");
        }
        UserResponse before = UserResponse.from(user);
        user.update(r.name(), r.role(), r.active());
        if (r.password() != null && !r.password().isBlank()) user.changePassword(passwordEncoder.encode(r.password()));
        UserResponse after = UserResponse.from(user);
        AuditAction action = before.active() && !after.active() ? AuditAction.DEACTIVATE : AuditAction.UPDATE;
        auditService.record(action, AuditTarget.USER, id,
                Map.of("before", before, "after", after, "passwordChanged", r.password() != null && !r.password().isBlank()));
        return after;
    }

    public User find(Long id) {
        return users.findById(id).orElseThrow(() -> BusinessException.notFound("사용자"));
    }
}
