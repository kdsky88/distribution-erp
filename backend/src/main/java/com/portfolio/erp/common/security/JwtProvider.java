package com.portfolio.erp.common.security;

import com.portfolio.erp.user.Role;
import com.portfolio.erp.user.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Date;
import java.util.List;

/** ADR-08: HS256, sub=userId, role claim, 만료 8시간. */
@Component
public class JwtProvider {
    private final SecretKey key;
    private final Duration ttl;

    public JwtProvider(@Value("${jwt.secret}") String secret, @Value("${jwt.ttl-hours}") long ttlHours) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.ttl = Duration.ofHours(ttlHours);
    }

    public String create(User user) {
        Date now = new Date();
        return Jwts.builder()
                .subject(String.valueOf(user.getId()))
                .claim("username", user.getUsername())
                .claim("role", user.getRole().name())
                .issuedAt(now)
                .expiration(new Date(now.getTime() + ttl.toMillis()))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    /** 유효하지 않거나 만료된 토큰이면 null. */
    public Authentication parse(String token) {
        try {
            Claims c = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
            Role role = Role.valueOf(c.get("role", String.class));
            AuthUser user = new AuthUser(Long.valueOf(c.getSubject()), c.get("username", String.class), role);
            return new UsernamePasswordAuthenticationToken(user, null,
                    List.of(new SimpleGrantedAuthority("ROLE_" + role.name())));
        } catch (JwtException | IllegalArgumentException e) {
            return null;
        }
    }
}
