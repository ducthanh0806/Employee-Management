package com.company.employeemanagement.dto;

import com.company.employeemanagement.entity.EmployeeStatus;
import com.company.employeemanagement.entity.Gender;
import com.company.employeemanagement.entity.Role;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record EmployeeRequest(
        @NotBlank(message = "Mã nhân viên không được để trống")
        @Size(max = 50, message = "Mã nhân viên tối đa 50 ký tự")
        String employeeCode,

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

        @NotNull(message = "Phòng ban không được để trống")
        Long departmentId,

        @NotNull(message = "Chức vụ không được để trống")
        Long positionId,

        @NotNull(message = "Ngày vào làm không được để trống")
        LocalDate hireDate,

        EmployeeStatus status,

        Role role,

        @DecimalMin(value = "0", message = "Lương cơ bản phải lớn hơn hoặc bằng 0")
        BigDecimal baseSalary,

        LocalDate resignedDate
) {
}
