package com.portfolio.erp.auth;

import com.portfolio.erp.auth.dto.LoginRequest;
import com.portfolio.erp.auth.dto.LoginResponse;
import com.portfolio.erp.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService service;

    @PostMapping("/login")
    @SecurityRequirements
    public LoginResponse login(@Valid @RequestBody LoginRequest req) {
        return service.login(req);
    }

    @GetMapping("/me")
    public UserResponse me() {
        return service.me();
    }
}
