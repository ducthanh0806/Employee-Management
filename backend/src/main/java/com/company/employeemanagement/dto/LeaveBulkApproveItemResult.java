package com.company.employeemanagement.dto;

public record LeaveBulkApproveItemResult(
        Long id,
        boolean success,
        String message,
        LeaveRequestResponse item
) {
}
