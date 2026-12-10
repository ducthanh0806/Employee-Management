package com.company.employeemanagement.security;

import com.company.employeemanagement.entity.AppUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class JwtService {

    private final SecretKey signingKey;
    private final long expirationMs;

    public JwtService(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.expiration-ms}") long expirationMs) {
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMs = expirationMs;
    }

    public String generateToken(AppUser user) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + expirationMs);

        var builder = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(user.getUsername())
                .claim("userId", user.getId())
                .claim("role", user.getRole().name())
                .claim("tv", user.getTokenVersion())
                .issuedAt(now)
                .expiration(expiry);

        if (user.getEmployee() != null) {
            builder.claim("employeeId", user.getEmployee().getId());
            if (user.getEmployee().getDepartment() != null) {
                builder.claim("departmentId", user.getEmployee().getDepartment().getId());
            }
        }

        return builder
                .signWith(signingKey)
                .compact();
    }

    public String extractUsername(String token) {
        return parseClaims(token).getSubject();
    }

    public String extractJti(String token) {
        return parseClaims(token).getId();
    }

    public Instant extractExpiration(String token) {
        Date expiration = parseClaims(token).getExpiration();
        return expiration != null ? expiration.toInstant() : null;
    }

    public boolean isTokenValid(String token, UserDetails userDetails) {
        Claims claims = parseClaims(token);
        String username = claims.getSubject();
        String jti = claims.getId();
        Date expiration = claims.getExpiration();
        if (!StringUtils.hasText(jti)
                || username == null
                || !username.equalsIgnoreCase(userDetails.getUsername())
                || expiration == null
                || !expiration.after(new Date())) {
            return false;
        }
        if (userDetails instanceof CustomUserDetails customUser) {
            Object tvClaim = claims.get("tv");
            long tokenTv;
            if (tvClaim == null) {
                tokenTv = 0L;
            } else if (tvClaim instanceof Number number) {
                tokenTv = number.longValue();
            } else {
                return false;
            }
            return tokenTv == customUser.getTokenVersion();
        }
        return true;
    }

    public long getExpirationMs() {
        return expirationMs;
    }

    private Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
