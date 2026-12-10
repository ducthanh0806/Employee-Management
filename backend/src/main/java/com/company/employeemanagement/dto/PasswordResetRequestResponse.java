package com.company.employeemanagement.dto;

import com.company.employeemanagement.entity.PasswordResetStatus;
import java.time.LocalDateTime;

public record PasswordResetRequestResponse(
        Long id,
        Long targetUserId,
        Long employeeId,
        String employeeCode,
        String fullName,
        String departmentName,
        PasswordResetStatus status,
        LocalDateTime requestedAt,
        LocalDateTime expiresAt,
        Long processedByUserId,
        String processedByName,
        LocalDateTime processedAt,
        String note
) {
}
