package com.company.employeemanagement.dto;

public record DepartmentHeadcountResponse(
        Long departmentId,
        String departmentName,
        long activeCount,
        double percent
) {
}
