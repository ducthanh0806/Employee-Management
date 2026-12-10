package com.company.employeemanagement.dto;

import jakarta.validation.constraints.Size;

public record AttendanceNoteRequest(
        @Size(max = 255, message = "Ghi chú tối đa 255 ký tự")
        String note
) {
}
