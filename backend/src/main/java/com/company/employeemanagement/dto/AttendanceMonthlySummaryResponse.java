package com.company.employeemanagement.dto;

public record AttendanceMonthlySummaryResponse(
        int standardWorkingDays,
        int workedDays,
        int presentOnTimeDays,
        int lateDays,
        int earlyLeaveDays,
        int lateAndEarlyDays,
        int weekendWorkDays,
        int absentDays,
        int onLeaveDays,
        int holidayDays,
        int totalLateMinutes,
        int totalEarlyLeaveMinutes,
        int totalWorkMinutes,
        int totalRegularMinutes,
        int totalOvertimeMinutes
) {
}
