package com.company.employeemanagement.dto;

import jakarta.validation.constraints.DecimalMin;
import java.math.BigDecimal;

public record PayrollUpdateRequest(
        @DecimalMin(value = "0", message = "Phụ cấp phải lớn hơn hoặc bằng 0")
        BigDecimal allowance,

        @DecimalMin(value = "0", message = "Thưởng phải lớn hơn hoặc bằng 0")
        BigDecimal bonus,

        @DecimalMin(value = "0", message = "Khấu trừ phải lớn hơn hoặc bằng 0")
        BigDecimal deduction
) {
}
