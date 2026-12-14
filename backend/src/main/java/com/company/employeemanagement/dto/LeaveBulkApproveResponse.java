package com.company.employeemanagement.dto;

import java.util.List;

public record LeaveBulkApproveResponse(
        int total,
        int succeeded,
        int failed,
        List<LeaveBulkApproveItemResult> results
) {
}
