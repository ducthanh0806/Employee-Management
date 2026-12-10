package com.company.employeemanagement.dto;

import com.company.employeemanagement.entity.LeaveDurationType;
import com.company.employeemanagement.entity.LeaveStatus;
import com.company.employeemanagement.entity.LeaveType;
import com.company.employeemanagement.entity.Role;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

public record LeaveRequestResponse(
        Long id,
        Long employeeId,
        String employeeCode,
        String employeeName,
        Role employeeRole,
        Long departmentId,
        String departmentName,
        LeaveType leaveType,
        LeaveDurationType durationType,
        LocalDate startDate,
        LocalDate endDate,
        LocalTime startTime,
        LocalTime endTime,
        int days,
        int leaveMinutes,
        String reason,
        LeaveStatus status,
        Long reviewerId,
        String reviewerName,
        String reviewNote,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
