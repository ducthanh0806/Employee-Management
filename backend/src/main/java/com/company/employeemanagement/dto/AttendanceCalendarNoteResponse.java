package com.company.employeemanagement.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record AttendanceCalendarNoteResponse(
        LocalDate workDate,
        String note,
        LocalDateTime updatedAt
) {
}
