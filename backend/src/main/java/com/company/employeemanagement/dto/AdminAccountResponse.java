package com.company.employeemanagement.dto;

import com.company.employeemanagement.entity.Role;

public record AdminAccountResponse(
        Long id,
        String username,
        String displayName,
        Role role,
        boolean enabled
) {
}
