package com.company.employeemanagement.dto;

public record ExcelImportError(
        int rowNumber,
        String identifier,
        String message
) {
}
