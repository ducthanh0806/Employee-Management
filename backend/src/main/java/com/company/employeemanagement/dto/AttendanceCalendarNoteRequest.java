package com.company.employeemanagement.dto;

import jakarta.validation.constraints.Size;

public record AttendanceCalendarNoteRequest(
        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
        String note
) {
}
