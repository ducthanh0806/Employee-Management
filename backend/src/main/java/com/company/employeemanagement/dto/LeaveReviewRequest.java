package com.company.employeemanagement.dto;

import jakarta.validation.constraints.Size;

public record LeaveReviewRequest(
        @Size(max = 255, message = "Ghi chú duyệt/từ chối tối đa 255 ký tự")
        String reviewNote
) {
}
