package com.company.employeemanagement.dto;

import com.company.employeemanagement.entity.EmployeeStatus;
import com.company.employeemanagement.entity.Role;
import java.time.LocalDate;
import java.util.List;

public record EmployeeMonthlyAttendanceResponse(
        Long employeeId,
        String employeeCode,
        String fullName,
        Long departmentId,
        String departmentName,
        String positionName,
        LocalDate hireDate,
        EmployeeStatus employeeStatus,
        Role employeeRole,
        int year,
        int month,
        AttendanceMonthlySummaryResponse summary,
        List<AttendanceDayDetailResponse> days
) {
}
