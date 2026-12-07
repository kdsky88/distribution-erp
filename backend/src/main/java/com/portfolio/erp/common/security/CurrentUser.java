package com.portfolio.erp.common.security;

import com.portfolio.erp.common.error.BusinessException;
import com.portfolio.erp.common.error.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class CurrentUser {
    private CurrentUser() {}

    public static AuthUser get() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthUser user) return user;
        throw new BusinessException(ErrorCode.UNAUTHORIZED);
    }
}
