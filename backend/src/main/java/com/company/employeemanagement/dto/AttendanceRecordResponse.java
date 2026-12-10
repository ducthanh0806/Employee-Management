package com.company.employeemanagement.dto;

import com.company.employeemanagement.entity.AttendanceStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

public record AttendanceRecordResponse(
        Long id,
        Long employeeId,
        String employeeCode,
        String employeeName,
        Long departmentId,
        String departmentName,
        LocalDate workDate,
        LocalTime checkInTime,
        LocalTime checkOutTime,
        AttendanceStatus status,
        int lateMinutes,
        int earlyLeaveMinutes,
        int workMinutes,
        int regularMinutes,
        int overtimeMinutes,
        boolean manualAdjusted,
        Long adjustedByEmployeeId,
        String adjustedByName,
        String note,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
