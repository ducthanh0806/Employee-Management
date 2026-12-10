package com.company.employeemanagement.dto;

import java.time.LocalDateTime;

public record PasswordResetResultResponse(
        Long requestId,
        Long targetUserId,
        Long employeeId,
        String employeeCode,
        String fullName,
        String temporaryPassword,
        LocalDateTime processedAt
) {
}
