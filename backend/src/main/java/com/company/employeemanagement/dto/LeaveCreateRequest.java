package com.company.employeemanagement.dto;

import com.company.employeemanagement.entity.LeaveDurationType;
import com.company.employeemanagement.entity.LeaveType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;

public record LeaveCreateRequest(
        @NotNull(message = "Loại phép không được để trống")
        LeaveType leaveType,

        LeaveDurationType durationType,

        @NotNull(message = "Ngày bắt đầu không được để trống")
        LocalDate startDate,

        @NotNull(message = "Ngày kết thúc không được để trống")
        LocalDate endDate,

        LocalTime startTime,

        LocalTime endTime,

        @NotBlank(message = "Lý do nghỉ phép không được để trống")
        @Size(max = 500, message = "Lý do nghỉ phép tối đa 500 ký tự")
        String reason
) {
}
