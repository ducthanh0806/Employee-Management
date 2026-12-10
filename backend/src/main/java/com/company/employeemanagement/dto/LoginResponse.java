package com.company.employeemanagement.dto;

public record LoginResponse(
        String token,
        String tokenType,
        long expiresInMs,
        AuthUserResponse user
) {
}
