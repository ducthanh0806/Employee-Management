package com.company.employeemanagement.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record HolidayRequest(
        @NotNull(message = "Ngày lễ không được để trống")
        LocalDate holidayDate,

        @NotBlank(message = "Tên ngày lễ không được để trống")
        @Size(max = 150, message = "Tên ngày lễ tối đa 150 ký tự")
        String name
) {
}
