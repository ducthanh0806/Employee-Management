package com.company.employeemanagement.security;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class TokenBlacklistService {

    private final ConcurrentHashMap<String, Instant> blacklistedTokens = new ConcurrentHashMap<>();

    public void blacklist(String jti, Instant expiresAt) {
        if (!StringUtils.hasText(jti) || expiresAt == null) {
            return;
        }
        Instant now = Instant.now();
        purgeExpired(now);
        if (expiresAt.isAfter(now)) {
            blacklistedTokens.put(jti, expiresAt);
        }
    }

    public boolean isBlacklisted(String jti) {
        if (!StringUtils.hasText(jti)) {
            return false;
        }
        Instant now = Instant.now();
        purgeExpired(now);
        Instant expiresAt = blacklistedTokens.get(jti);
        return expiresAt != null && expiresAt.isAfter(now);
    }

    private void purgeExpired(Instant now) {
        if (!blacklistedTokens.isEmpty()) {
            blacklistedTokens.entrySet().removeIf(entry -> !entry.getValue().isAfter(now));
        }
    }
}
