package com.portfolio.erp.common.security;

import com.portfolio.erp.user.Role;

/** JWT에서 복원한 인증 주체. */
public record AuthUser(Long id, String username, Role role) {}
