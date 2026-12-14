package com.company.employeemanagement.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record LeaveBulkApproveRequest(
        @NotEmpty(message = "Danh sách đơn nghỉ phép không được để trống")
        @Size(max = MAX_IDS, message = "Chỉ được duyệt tối đa 100 đơn nghỉ phép mỗi lần")
        List<Long> ids,
        @Size(max = 255, message = "Ghi chú duyệt/từ chối tối đa 255 ký tự")
        String reviewNote
) {
    public static final int MAX_IDS = 100;
}
