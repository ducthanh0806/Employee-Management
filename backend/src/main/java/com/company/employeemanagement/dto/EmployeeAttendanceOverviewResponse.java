package com.company.employeemanagement.dto;

import com.company.employeemanagement.entity.EmployeeStatus;
import java.time.LocalDate;

public record EmployeeAttendanceOverviewResponse(
        Long employeeId,
        String employeeCode,
        String fullName,
        Long departmentId,
        String departmentName,
        String positionName,
        LocalDate hireDate,
        EmployeeStatus employeeStatus,
        int year,
        int month,
        AttendanceMonthlySummaryResponse summary
) {
}
