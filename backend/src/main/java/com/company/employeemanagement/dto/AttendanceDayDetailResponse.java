package com.company.employeemanagement.dto;

import java.time.DayOfWeek;
import java.time.LocalDate;

public record AttendanceDayDetailResponse(
        LocalDate date,
        DayOfWeek dayOfWeek,
        boolean weekend,
        boolean holiday,
        String holidayName,
        String dayState,
        AttendanceRecordResponse record,
        String personalNote
) {
}
