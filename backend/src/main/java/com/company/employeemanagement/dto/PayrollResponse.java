package com.company.employeemanagement.dto;

import com.company.employeemanagement.entity.EmployeeStatus;
import com.company.employeemanagement.entity.PayrollStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PayrollResponse(
        Long id,
        Long employeeId,
        String employeeCode,
        String employeeName,
        Long departmentId,
        String departmentName,
        String positionName,
        EmployeeStatus employeeStatus,
        int year,
        int month,
        BigDecimal baseSalary,
        int standardWorkingDays,
        int paidDays,
        int workedDays,
        int paidLeaveDays,
        int holidayDays,
        int unpaidLeaveDays,
        int weekendWorkDays,
        int standardWorkingMinutes,
        int workedRegularMinutes,
        int paidRegularMinutes,
        int paidLeaveMinutes,
        int unpaidLeaveMinutes,
        int overtimeMinutes,
        BigDecimal overtimePay,
        BigDecimal allowance,
        BigDecimal bonus,
        BigDecimal deduction,
        BigDecimal grossPay,
        BigDecimal netPay,
        PayrollStatus status,
        Long finalizedById,
        String finalizedByName,
        LocalDateTime finalizedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
