package com.company.employeemanagement.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DepartmentRequest(
        @NotBlank(message = "Mã phòng ban không được để trống")
        @Size(max = 50, message = "Mã phòng ban tối đa 50 ký tự")
        String code,

        @NotBlank(message = "Tên phòng ban không được để trống")
        @Size(max = 100, message = "Tên phòng ban tối đa 100 ký tự")
        String name,

        @Size(max = 255, message = "Mô tả tối đa 255 ký tự")
        String description
) {
}
