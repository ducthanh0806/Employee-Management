package com.company.employeemanagement.dto;

import java.util.List;

public record ExcelImportResult(
        boolean success,
        int totalRows,
        int createdCount,
        int updatedCount,
        int errorCount,
        List<ExcelImportError> errors
) {
}
