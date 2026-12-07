package com.portfolio.erp.auth;

import com.portfolio.erp.common.ApiException;
import com.portfolio.erp.security.JwtProvider;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwt;

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {}

    public record UserResponse(Long id, String username, String name, User.Role role) {
        static UserResponse from(User u) {
            return new UserResponse(u.getId(), u.getUsername(), u.getName(), u.getRole());
        }
    }

    public record LoginResponse(String accessToken, UserResponse user) {}

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest req) {
        User user = users.findByUsername(req.username())
                .filter(u -> passwordEncoder.matches(req.password(), u.getPassword()))
                .orElseThrow(() -> unauthorized("아이디 또는 비밀번호가 올바르지 않습니다."));
        return new LoginResponse(jwt.create(user), UserResponse.from(user));
    }

    @GetMapping("/me")
    public UserResponse me(Principal principal) {
        return users.findByUsername(principal.getName()).map(UserResponse::from)
                .orElseThrow(() -> unauthorized("사용자를 찾을 수 없습니다."));
    }

    private static ApiException unauthorized(String message) {
        return new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", message);
    }
}
