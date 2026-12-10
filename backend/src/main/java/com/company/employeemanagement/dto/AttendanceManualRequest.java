package com.company.employeemanagement.dto;

import com.company.employeemanagement.entity.AttendanceStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;

public record AttendanceManualRequest(
        @NotNull(message = "Nhân viên không được để trống")
        Long employeeId,

        @NotNull(message = "Ngày chấm công không được để trống")
        LocalDate workDate,

        LocalTime checkInTime,

        LocalTime checkOutTime,

        AttendanceStatus status,

        @Size(max = 255, message = "Ghi chú tối đa 255 ký tự")
        String note
) {
}
