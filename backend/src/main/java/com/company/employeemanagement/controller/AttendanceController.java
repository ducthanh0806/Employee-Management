package com.company.employeemanagement.controller;

import com.company.employeemanagement.dto.AttendanceCalendarNoteRequest;
import com.company.employeemanagement.dto.AttendanceCalendarNoteResponse;
import com.company.employeemanagement.dto.AttendanceManualRequest;
import com.company.employeemanagement.dto.AttendanceNoteRequest;
import com.company.employeemanagement.dto.AttendanceRecordResponse;
import com.company.employeemanagement.dto.AttendanceTodayResponse;
import com.company.employeemanagement.dto.EmployeeAttendanceOverviewResponse;
import com.company.employeemanagement.dto.EmployeeMonthlyAttendanceResponse;
import com.company.employeemanagement.entity.EmployeeStatus;
import com.company.employeemanagement.service.AttendanceService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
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
@RequestMapping("/api/attendance")
public class AttendanceController {

    private final AttendanceService attendanceService;

    public AttendanceController(AttendanceService attendanceService) {
        this.attendanceService = attendanceService;
    }

    @GetMapping("/today")
    public AttendanceTodayResponse today() {
        return attendanceService.getTodayStatus();
    }

    @PostMapping("/check-in")
    public ResponseEntity<AttendanceRecordResponse> checkIn(
            @Valid @RequestBody(required = false) AttendanceNoteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(attendanceService.checkIn(request));
    }

    @PostMapping("/check-out")
    public AttendanceRecordResponse checkOut(
            @Valid @RequestBody(required = false) AttendanceNoteRequest request) {
        return attendanceService.checkOut(request);
    }

    @GetMapping("/monthly/me")
    public EmployeeMonthlyAttendanceResponse myMonthly(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month) {
        return attendanceService.getMonthlyForCurrentUser(year, month);
    }

    @GetMapping("/monthly/{employeeId}")
    public EmployeeMonthlyAttendanceResponse employeeMonthly(
            @PathVariable Long employeeId,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month) {
        return attendanceService.getMonthlyForEmployee(employeeId, year, month);
    }

    @GetMapping("/summary")
    public Page<EmployeeAttendanceOverviewResponse> summary(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) EmployeeStatus status,
            @PageableDefault(size = 20, sort = "employeeCode", direction = Sort.Direction.ASC) Pageable pageable) {
        return attendanceService.getMonthlySummary(year, month, keyword, departmentId, status, pageable);
    }

    @PutMapping("/manual")
    public AttendanceRecordResponse manualAdjust(@Valid @RequestBody AttendanceManualRequest request) {
        return attendanceService.adjustAttendance(request);
    }

    @PutMapping("/notes/{workDate}")
    public AttendanceCalendarNoteResponse saveMyPersonalNote(
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate workDate,
            @Valid @RequestBody(required = false) AttendanceCalendarNoteRequest request) {
        return attendanceService.saveMyPersonalNote(workDate, request);
    }
}
