package com.portfolio.erp.user.dto;

import com.portfolio.erp.user.Role;
import com.portfolio.erp.user.User;

import java.time.OffsetDateTime;

public record UserResponse(Long id, String username, String name, Role role, boolean active, OffsetDateTime createdAt) {
    public static UserResponse from(User u) {
        return new UserResponse(u.getId(), u.getUsername(), u.getName(), u.getRole(), u.isActive(), u.getCreatedAt());
    }
}
