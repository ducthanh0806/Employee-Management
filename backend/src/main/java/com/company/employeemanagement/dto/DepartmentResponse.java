package com.company.employeemanagement.dto;

public record DepartmentResponse(
        Long id,
        String code,
        String name,
        String description,
        long employeeCount
) {
}
