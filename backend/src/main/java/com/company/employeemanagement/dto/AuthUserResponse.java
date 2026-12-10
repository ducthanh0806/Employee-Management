package com.company.employeemanagement.dto;

import com.company.employeemanagement.entity.Role;

public record AuthUserResponse(
        Long userId,
        String username,
        Role role,
        Long employeeId,
        String employeeCode,
        String fullName,
        Long departmentId,
        String departmentName,
        String avatar,
        boolean mustChangePassword
) {
}
