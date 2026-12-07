package com.portfolio.erp.user.dto;

import com.portfolio.erp.user.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UserCreateRequest(
        @NotBlank @Size(max = 50) @Pattern(regexp = "^[a-zA-Z0-9._-]+$", message = "영문, 숫자, . _ - 만 사용할 수 있습니다.") String username,
        @NotBlank @Size(min = 4, max = 64) String password,
        @NotBlank @Size(max = 100) String name,
        @NotNull Role role) {}
