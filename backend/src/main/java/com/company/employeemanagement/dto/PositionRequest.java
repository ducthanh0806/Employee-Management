package com.company.employeemanagement.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PositionRequest(
        @NotBlank(message = "Mã chức vụ không được để trống")
        @Size(max = 50, message = "Mã chức vụ tối đa 50 ký tự")
        String code,

        @NotBlank(message = "Tên chức vụ không được để trống")
        @Size(max = 100, message = "Tên chức vụ tối đa 100 ký tự")
        String name,

        @Size(max = 255, message = "Mô tả tối đa 255 ký tự")
        String description
) {
}
