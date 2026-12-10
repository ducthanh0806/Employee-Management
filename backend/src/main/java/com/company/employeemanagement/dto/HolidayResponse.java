package com.company.employeemanagement.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record HolidayResponse(
        Long id,
        LocalDate holidayDate,
        String name,
        LocalDateTime createdAt
) {
}
