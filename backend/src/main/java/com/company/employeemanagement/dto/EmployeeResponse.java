package com.company.employeemanagement.dto;

import com.company.employeemanagement.entity.EmployeeStatus;
import com.company.employeemanagement.entity.Gender;
import com.company.employeemanagement.entity.Role;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record EmployeeResponse(
        Long id,
        String employeeCode,
        String fullName,
        LocalDate dateOfBirth,
        Gender gender,
        String phone,
        String email,
        String address,
        Long departmentId,
        String departmentName,
        Long positionId,
        String positionName,
        LocalDate hireDate,
        EmployeeStatus status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        String username,
        Role role,
        BigDecimal baseSalary,
        LocalDate resignedDate,
        String avatar
) {
}
