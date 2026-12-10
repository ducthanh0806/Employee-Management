package com.company.employeemanagement.dto;

import java.util.List;

public record PayrollCalculateResponse(
        int year,
        int month,
        int standardWorkingDays,
        int calculatedCount,
        int skippedFinalizedCount,
        List<PayrollResponse> records
) {
}
