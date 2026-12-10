package com.company.employeemanagement.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ForgotPasswordRequest(
        @NotBlank(message = "Vui lòng nhập mã nhân viên")
        @Size(max = 50, message = "Mã nhân viên tối đa 50 ký tự")
        String employeeCode
) {
}
