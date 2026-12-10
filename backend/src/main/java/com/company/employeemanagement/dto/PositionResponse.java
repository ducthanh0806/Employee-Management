package com.company.employeemanagement.dto;

public record PositionResponse(
        Long id,
        String code,
        String name,
        String description,
        long employeeCount
) {
}
