package com.company.employeemanagement.controller;

import com.company.employeemanagement.dto.LeaveBulkApproveRequest;
import com.company.employeemanagement.dto.LeaveBulkApproveResponse;
import com.company.employeemanagement.dto.LeaveCreateRequest;
import com.company.employeemanagement.dto.LeaveRequestResponse;
import com.company.employeemanagement.dto.LeaveReviewRequest;
import com.company.employeemanagement.dto.MyLeaveResponse;
import com.company.employeemanagement.entity.LeaveStatus;
import com.company.employeemanagement.entity.LeaveType;
import com.company.employeemanagement.service.LeaveService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/leave")
public class LeaveController {

    private final LeaveService leaveService;

    public LeaveController(LeaveService leaveService) {
        this.leaveService = leaveService;
    }

    @PostMapping
    public ResponseEntity<LeaveRequestResponse> create(@Valid @RequestBody LeaveCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(leaveService.createLeave(request));
    }

    @GetMapping("/me")
    public MyLeaveResponse myLeaves(
            @RequestParam(required = false) LeaveStatus status,
            @RequestParam(required = false) LeaveType leaveType,
            @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return leaveService.getMyLeaves(status, leaveType, pageable);
    }

    @GetMapping
    public Page<LeaveRequestResponse> list(
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) LeaveStatus status,
            @RequestParam(required = false) LeaveType leaveType,
            @RequestParam(required = false) String keyword,
            @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return leaveService.searchLeaves(departmentId, status, leaveType, keyword, pageable);
    }

    @PutMapping("/bulk-approve")
    public LeaveBulkApproveResponse bulkApprove(@Valid @RequestBody LeaveBulkApproveRequest request) {
        return leaveService.bulkApproveLeaves(request);
    }

    @PutMapping("/{id}/approve")
    public LeaveRequestResponse approve(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) LeaveReviewRequest request) {
        return leaveService.approveLeave(id, request);
    }

    @PutMapping("/{id}/reject")
    public LeaveRequestResponse reject(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) LeaveReviewRequest request) {
        return leaveService.rejectLeave(id, request);
    }

    @PutMapping("/{id}/cancel")
    public LeaveRequestResponse cancel(@PathVariable Long id) {
        return leaveService.cancelLeave(id);
    }
}
