package com.portfolio.erp.user.dto;

import com.portfolio.erp.user.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** password는 넣을 때만 변경. */
public record UserUpdateRequest(@NotBlank @Size(max = 100) String name, @NotNull Role role, @NotNull Boolean active,
                                @Size(min = 4, max = 64) String password) {}
