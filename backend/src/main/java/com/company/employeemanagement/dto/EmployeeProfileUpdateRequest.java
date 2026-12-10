package com.company.employeemanagement.dto;

import com.company.employeemanagement.entity.Gender;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record EmployeeProfileUpdateRequest(
        @NotBlank(message = "Họ tên không được để trống")
        @Size(max = 150, message = "Họ tên tối đa 150 ký tự")
        String fullName,

        @Past(message = "Ngày sinh phải nhỏ hơn ngày hiện tại")
        LocalDate dateOfBirth,

        Gender gender,

        @Pattern(regexp = "^(\\+?[0-9]{9,15})?$", message = "Số điện thoại không đúng định dạng (9-15 chữ số)")
        String phone,

        @Email(message = "Email không đúng định dạng")
        @Size(max = 150, message = "Email tối đa 150 ký tự")
        String email,

        @Size(max = 255, message = "Địa chỉ tối đa 255 ký tự")
        String address,

        String avatar
) {
}
