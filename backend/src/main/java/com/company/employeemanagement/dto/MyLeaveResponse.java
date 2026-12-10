package com.company.employeemanagement.dto;

import org.springframework.data.domain.Page;

public record MyLeaveResponse(
        int year,
        int annualQuota,
        int usedAnnualDays,
        int pendingAnnualDays,
        int remainingAnnualDays,
        int availableAnnualDays,
        int annualQuotaMinutes,
        int usedAnnualMinutes,
        int pendingAnnualMinutes,
        int remainingAnnualMinutes,
        int availableAnnualMinutes,
        Page<LeaveRequestResponse> requests
) {
}
