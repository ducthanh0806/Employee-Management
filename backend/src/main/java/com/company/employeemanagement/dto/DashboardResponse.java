package com.company.employeemanagement.dto;

import java.util.List;

public record DashboardResponse(
        int year,
        Integer month,
        long totalActive,
        long totalResigned,
        long newHires,
        long resignedInPeriod,
        long resignedWithoutDateCount,
        List<DepartmentHeadcountResponse> byDepartment
) {
}
