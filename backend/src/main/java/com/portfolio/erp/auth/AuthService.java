package com.portfolio.erp.auth;

import com.portfolio.erp.auth.dto.LoginRequest;
import com.portfolio.erp.auth.dto.LoginResponse;
import com.portfolio.erp.common.audit.AuditAction;
import com.portfolio.erp.common.audit.AuditService;
import com.portfolio.erp.common.audit.AuditTarget;
import com.portfolio.erp.common.error.BusinessException;
import com.portfolio.erp.common.error.ErrorCode;
import com.portfolio.erp.common.security.CurrentUser;
import com.portfolio.erp.common.security.JwtProvider;
import com.portfolio.erp.user.User;
import com.portfolio.erp.user.UserRepository;
import com.portfolio.erp.user.UserService;
import com.portfolio.erp.user.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {
    private static final String DUMMY_HASH = "$2y$10$1xGRskcDQBcwDBJWGKJcvuFLdgDHZY8uKbHv5CZVjETnTyRWz1UEe";

    private final UserRepository users;
    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwt;
    private final AuditService auditService;

    /** 실패·비활성 사용자는 같은 401 (어느 쪽인지 노출하지 않음). 실패 로그는 REQUIRES_NEW로 남는다. */
    @Transactional
    public LoginResponse login(LoginRequest req) {
        User user = users.findByUsername(req.username()).filter(User::isActive).orElse(null);
        // 없는/비활성 사용자도 더미 해시로 BCrypt 비교 1회를 해 응답 시간으로 아이디 존재 여부가 드러나지 않게 한다
        if (!passwordEncoder.matches(req.password(), user != null ? user.getPasswordHash() : DUMMY_HASH)) user = null;
        if (user == null) {
            auditService.recordLoginFailure(req.username());
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "아이디 또는 비밀번호가 올바르지 않습니다.");
        }
        auditService.recordAs(user.getId(), user.getUsername(), AuditAction.LOGIN_SUCCESS, AuditTarget.USER, user.getId());
        return new LoginResponse(jwt.create(user), UserResponse.from(user));
    }

    @Transactional(readOnly = true)
    public UserResponse me() {
        return UserResponse.from(userService.find(CurrentUser.get().id()));
    }
}
