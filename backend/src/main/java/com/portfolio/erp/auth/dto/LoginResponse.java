package com.portfolio.erp.auth.dto;

import com.portfolio.erp.user.dto.UserResponse;

public record LoginResponse(String accessToken, UserResponse user) {}
