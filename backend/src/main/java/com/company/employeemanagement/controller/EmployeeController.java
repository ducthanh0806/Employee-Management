package com.company.employeemanagement.controller;

import com.company.employeemanagement.dto.AdminAccountResponse;
import com.company.employeemanagement.dto.EmployeeProfileUpdateRequest;
import com.company.employeemanagement.dto.EmployeeRequest;
import com.company.employeemanagement.dto.EmployeeResponse;
import com.company.employeemanagement.entity.EmployeeStatus;
import com.company.employeemanagement.entity.Role;
import java.util.List;
import com.company.employeemanagement.service.EmployeeExportService;
import com.company.employeemanagement.service.EmployeeService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/employees")
public class EmployeeController {

    private final EmployeeService employeeService;
    private final EmployeeExportService employeeExportService;

    public EmployeeController(
            EmployeeService employeeService,
            EmployeeExportService employeeExportService) {
        this.employeeService = employeeService;
        this.employeeExportService = employeeExportService;
    }

    @GetMapping
    public Page<EmployeeResponse> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) Long positionId,
            @RequestParam(required = false) EmployeeStatus status,
            @RequestParam(required = false) Role role,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return employeeService.search(keyword, departmentId, positionId, status, role, pageable);
    }

    @GetMapping("/admin-accounts")
    public List<AdminAccountResponse> adminAccounts() {
        return employeeService.findSystemAdminAccounts();
    }

    @GetMapping("/me")
    public EmployeeResponse me() {
        return employeeService.findCurrentEmployee();
    }

    @PutMapping("/me")
    public EmployeeResponse updateMe(@Valid @RequestBody EmployeeProfileUpdateRequest request) {
        return employeeService.updateCurrentEmployee(request);
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportExcel(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) Long positionId,
            @RequestParam(required = false) EmployeeStatus status,
            @RequestParam(defaultValue = "false") boolean includeDepartmentChart) {
        EmployeeExportService.ExportFileResult file =
                employeeExportService.exportExcel(
                        keyword, departmentId, positionId, status, includeDepartmentChart);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.filename() + "\"")
                .body(file.content());
    }

    @GetMapping("/{id}")
    public EmployeeResponse getById(@PathVariable Long id) {
        return employeeService.findById(id);
    }

    @PostMapping
    public ResponseEntity<EmployeeResponse> create(@Valid @RequestBody EmployeeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(employeeService.create(request));
    }

    @PutMapping("/{id}")
    public EmployeeResponse update(
            @PathVariable Long id,
            @Valid @RequestBody EmployeeRequest request) {
        return employeeService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        employeeService.softDelete(id);
    }
}
