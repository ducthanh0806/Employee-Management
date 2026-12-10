package com.company.employeemanagement.controller;

import com.company.employeemanagement.dto.PayrollCalculateResponse;
import com.company.employeemanagement.dto.PayrollResponse;
import com.company.employeemanagement.dto.PayrollUpdateRequest;
import com.company.employeemanagement.entity.PayrollStatus;
import com.company.employeemanagement.service.PayrollService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payroll")
public class PayrollController {

    private final PayrollService payrollService;

    public PayrollController(PayrollService payrollService) {
        this.payrollService = payrollService;
    }

    @PostMapping("/calculate")
    public PayrollCalculateResponse calculate(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month) {
        return payrollService.calculate(year, month);
    }

    @GetMapping
    public Page<PayrollResponse> list(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) PayrollStatus status,
            @RequestParam(required = false) String keyword,
            @PageableDefault(size = 20, sort = "employee.employeeCode", direction = Sort.Direction.ASC) Pageable pageable) {
        return payrollService.search(year, month, departmentId, status, keyword, pageable);
    }

    @PutMapping("/{id}")
    public PayrollResponse update(
            @PathVariable Long id,
            @Valid @RequestBody PayrollUpdateRequest request) {
        return payrollService.update(id, request);
    }

    @PostMapping("/{id}/finalize")
    public PayrollResponse finalizePayroll(@PathVariable Long id) {
        return payrollService.finalizePayroll(id);
    }

    @GetMapping("/me")
    public PayrollResponse myPayroll(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month) {
        return payrollService.getMyFinalizedPayroll(year, month);
    }
}
