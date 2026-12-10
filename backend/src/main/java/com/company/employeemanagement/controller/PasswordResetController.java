package com.company.employeemanagement.controller;

import com.company.employeemanagement.dto.PasswordResetRequestResponse;
import com.company.employeemanagement.dto.PasswordResetResultResponse;
import com.company.employeemanagement.entity.PasswordResetStatus;
import com.company.employeemanagement.service.PasswordRecoveryService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PasswordResetController {

    private final PasswordRecoveryService passwordRecoveryService;

    public PasswordResetController(PasswordRecoveryService passwordRecoveryService) {
        this.passwordRecoveryService = passwordRecoveryService;
    }

    @GetMapping("/api/password-reset-requests")
    public Page<PasswordResetRequestResponse> listRequests(
            @RequestParam(required = false) PasswordResetStatus status,
            @PageableDefault(size = 20, sort = "requestedAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return passwordRecoveryService.listRequests(status, pageable);
    }

    @PostMapping("/api/password-reset-requests/{id}/reset")
    public PasswordResetResultResponse resetByRequest(@PathVariable Long id) {
        return passwordRecoveryService.resetByRequestId(id);
    }

    @PostMapping("/api/employees/{id}/reset-password")
    public PasswordResetResultResponse resetByEmployee(
            @PathVariable Long id,
            HttpServletRequest httpRequest) {
        return passwordRecoveryService.resetByEmployeeId(id, httpRequest.getRemoteAddr());
    }
}
