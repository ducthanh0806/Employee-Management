package com.company.employeemanagement.dto;

import java.time.LocalDate;
import java.time.LocalTime;

public record AttendanceTodayResponse(
        LocalDate workDate,
        boolean weekend,
        boolean holiday,
        String holidayName,
        LocalTime workStart,
        LocalTime workEnd,
        int graceMinutes,
        boolean canCheckIn,
        boolean canCheckOut,
        AttendanceRecordResponse record
) {
}
