package com.company.employeemanagement;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.employeemanagement.entity.AttendanceRecord;
import com.company.employeemanagement.entity.AttendanceStatus;
import com.company.employeemanagement.entity.Department;
import com.company.employeemanagement.entity.Employee;
import com.company.employeemanagement.entity.EmployeeStatus;
import com.company.employeemanagement.entity.LeaveRequest;
import com.company.employeemanagement.entity.LeaveStatus;
import com.company.employeemanagement.entity.LeaveType;
import com.company.employeemanagement.entity.PayrollRecord;
import com.company.employeemanagement.entity.PayrollStatus;
import com.company.employeemanagement.entity.Position;
import com.company.employeemanagement.repository.AttendanceRecordRepository;
import com.company.employeemanagement.repository.DepartmentRepository;
import com.company.employeemanagement.repository.EmployeeRepository;
import com.company.employeemanagement.repository.LeaveRequestRepository;
import com.company.employeemanagement.repository.PayrollRecordRepository;
import com.company.employeemanagement.repository.PositionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TableSortAndPaginationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private AttendanceRecordRepository attendanceRecordRepository;

    @Autowired
    private LeaveRequestRepository leaveRequestRepository;

    @Autowired
    private PayrollRecordRepository payrollRecordRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private PositionRepository positionRepository;

    private final List<Long> createdAttendanceIds = new ArrayList<>();
    private final List<Long> createdLeaveIds = new ArrayList<>();
    private final List<Long> createdPayrollIds = new ArrayList<>();
    private final List<Long> createdEmployeeIds = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        if (!createdPayrollIds.isEmpty()) {
            payrollRecordRepository.deleteAllById(createdPayrollIds);
            createdPayrollIds.clear();
        }
        if (!createdLeaveIds.isEmpty()) {
            leaveRequestRepository.deleteAllById(createdLeaveIds);
            createdLeaveIds.clear();
        }
        if (!createdAttendanceIds.isEmpty()) {
            attendanceRecordRepository.deleteAllById(createdAttendanceIds);
            createdAttendanceIds.clear();
        }
        if (!createdEmployeeIds.isEmpty()) {
            employeeRepository.deleteAllById(createdEmployeeIds);
            createdEmployeeIds.clear();
        }
    }

    private String loginAndGetToken(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.get("token").asText();
    }

    private Employee findEmployeeByCode(String code) {
        return employeeRepository.findAll().stream()
                .filter(e -> code.equalsIgnoreCase(e.getEmployeeCode()))
                .findFirst()
                .orElseThrow();
    }

    private List<String> extractFieldList(MvcResult result, String pathField) throws Exception {
        JsonNode content = objectMapper.readTree(result.getResponse().getContentAsString()).get("content");
        List<String> values = new ArrayList<>();
        for (JsonNode node : content) {
            values.add(node.get(pathField).asText());
        }
        return values;
    }

    @Test
    void employeesSortAndPaginationAndInvalidSortProperty() throws Exception {
        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");

        MvcResult ascRes = mockMvc.perform(get("/api/employees")
                        .param("page", "0")
                        .param("size", "2")
                        .param("sort", "employeeCode,asc")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.totalElements", greaterThanOrEqualTo(3)))
                .andExpect(jsonPath("$.totalPages", greaterThanOrEqualTo(2)))
                .andReturn();

        List<String> ascCodes = extractFieldList(ascRes, "employeeCode");
        assertTrue(ascCodes.get(0).compareToIgnoreCase(ascCodes.get(1)) <= 0);

        MvcResult descRes = mockMvc.perform(get("/api/employees")
                        .param("page", "0")
                        .param("size", "2")
                        .param("sort", "employeeCode,desc")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andReturn();

        List<String> descCodes = extractFieldList(descRes, "employeeCode");
        assertTrue(descCodes.get(0).compareToIgnoreCase(descCodes.get(1)) >= 0);

        for (String sortSpec : List.of(
                "fullName,desc",
                "department.name,asc",
                "position.name,asc",
                "email,asc",
                "status,asc")) {
            mockMvc.perform(get("/api/employees")
                            .param("page", "0")
                            .param("size", "2")
                            .param("sort", sortSpec)
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", hasSize(2)));
        }

        mockMvc.perform(get("/api/employees")
                        .param("sort", "nonExistentField,asc")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());
    }

    private Employee createTempHrEmployee(String code, String fullName) {
        Department hrDept = departmentRepository.findAll().stream()
                .filter(d -> "HR".equalsIgnoreCase(d.getCode()))
                .findFirst()
                .orElseThrow();
        Position pos = positionRepository.findAll().stream()
                .filter(p -> "ACC".equalsIgnoreCase(p.getCode()))
                .findFirst()
                .orElseThrow();
        Employee emp = new Employee();
        emp.setEmployeeCode(code);
        emp.setFullName(fullName);
        emp.setDepartment(hrDept);
        emp.setPosition(pos);
        emp.setHireDate(LocalDate.of(2024, 1, 1));
        emp.setStatus(EmployeeStatus.ACTIVE);
        Employee saved = employeeRepository.save(emp);
        createdEmployeeIds.add(saved.getId());
        return saved;
    }

    @Test
    void attendanceSummaryComputedAndEntitySortsWithPagination() throws Exception {
        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");
        Employee hrSort = createTempHrEmployee("HR_SORT_01", "Nhân sự Sắp Xếp");
        Employee mgr = findEmployeeByCode("MGR001");
        Employee emp = findEmployeeByCode("EMP001");

        // Create attendance records in 2025-01 with distinct worked/late/workMinutes metrics
        // EMP001: 3 days worked, 0 late, 1500 totalWorkMinutes
        createAttendance(emp, LocalDate.of(2025, 1, 6), AttendanceStatus.PRESENT, 0, 500);
        createAttendance(emp, LocalDate.of(2025, 1, 7), AttendanceStatus.PRESENT, 0, 500);
        createAttendance(emp, LocalDate.of(2025, 1, 8), AttendanceStatus.PRESENT, 0, 500);

        // MGR001: 2 days worked, 2 late (45m total), 900 totalWorkMinutes
        createAttendance(mgr, LocalDate.of(2025, 1, 6), AttendanceStatus.LATE, 25, 450);
        createAttendance(mgr, LocalDate.of(2025, 1, 7), AttendanceStatus.LATE, 20, 450);

        // HR_SORT_01: 1 day worked, 1 late (10m), 480 totalWorkMinutes
        createAttendance(hrSort, LocalDate.of(2025, 1, 6), AttendanceStatus.LATE, 10, 480);

        // Entity sort + pagination
        mockMvc.perform(get("/api/attendance/summary")
                        .param("year", "2025")
                        .param("month", "1")
                        .param("page", "0")
                        .param("size", "2")
                        .param("sort", "employeeCode,desc")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.totalElements", greaterThanOrEqualTo(3)))
                .andExpect(jsonPath("$.totalPages", greaterThanOrEqualTo(2)));

        mockMvc.perform(get("/api/attendance/summary")
                        .param("year", "2025")
                        .param("month", "1")
                        .param("page", "0")
                        .param("size", "2")
                        .param("sort", "department.name,asc")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)));

        // Computed sort: workedDays,desc -> EMP001 first (3), MGR001 second (2)
        MvcResult workedRes = mockMvc.perform(get("/api/attendance/summary")
                        .param("year", "2025")
                        .param("month", "1")
                        .param("page", "0")
                        .param("size", "2")
                        .param("sort", "workedDays,desc")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andReturn();
        List<String> workedCodes = extractFieldList(workedRes, "employeeCode");
        assertEquals("EMP001", workedCodes.get(0));
        assertEquals("MGR001", workedCodes.get(1));

        // Page 1 of workedDays,desc -> remaining item(s)
        mockMvc.perform(get("/api/attendance/summary")
                        .param("year", "2025")
                        .param("month", "1")
                        .param("page", "1")
                        .param("size", "2")
                        .param("sort", "workedDays,desc")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(greaterThanOrEqualTo(1))));

        // Computed sort: lateDays,desc -> MGR001 first (2)
        MvcResult lateRes = mockMvc.perform(get("/api/attendance/summary")
                        .param("year", "2025")
                        .param("month", "1")
                        .param("page", "0")
                        .param("size", "2")
                        .param("sort", "lateDays,desc")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals("MGR001", extractFieldList(lateRes, "employeeCode").get(0));

        // Computed sort: totalWorkMinutes,desc -> EMP001 first (1500)
        MvcResult workMinRes = mockMvc.perform(get("/api/attendance/summary")
                        .param("year", "2025")
                        .param("month", "1")
                        .param("page", "0")
                        .param("size", "2")
                        .param("sort", "totalWorkMinutes,desc")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals("EMP001", extractFieldList(workMinRes, "employeeCode").get(0));

        // Computed sort: absentDays,asc -> verify non-decreasing absentDays and EMP001 before MGR001 in IT
        MvcResult absentRes = mockMvc.perform(get("/api/attendance/summary")
                        .param("year", "2025")
                        .param("month", "1")
                        .param("departmentId", String.valueOf(emp.getDepartment().getId()))
                        .param("page", "0")
                        .param("size", "20")
                        .param("sort", "absentDays,asc")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode absentContent = objectMapper.readTree(absentRes.getResponse().getContentAsString()).get("content");
        assertTrue(absentContent.size() >= 2);
        for (int i = 1; i < absentContent.size(); i++) {
            assertTrue(
                    absentContent.get(i - 1).get("summary").get("absentDays").asInt()
                            <= absentContent.get(i).get("summary").get("absentDays").asInt());
        }
        List<String> absentCodes = extractFieldList(absentRes, "employeeCode");
        int empIdx = absentCodes.indexOf("EMP001");
        int mgrIdx = absentCodes.indexOf("MGR001");
        assertTrue(empIdx >= 0 && mgrIdx >= 0 && empIdx < mgrIdx);
    }

    @Test
    void leaveApprovalAndMyLeaveSortAndPagination() throws Exception {
        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");
        String empToken = loginAndGetToken("EMP001", "EMP001");
        Employee emp = findEmployeeByCode("EMP001");
        Employee mgr = findEmployeeByCode("MGR001");

        createLeave(emp, LeaveType.ANNUAL, LocalDate.of(2025, 2, 3), 2, LeaveStatus.APPROVED, "Nghỉ A");
        createLeave(emp, LeaveType.SICK, LocalDate.of(2025, 2, 10), 1, LeaveStatus.REJECTED, "Nghỉ B");
        createLeave(mgr, LeaveType.UNPAID, LocalDate.of(2025, 2, 17), 3, LeaveStatus.PENDING, "Nghỉ C");

        for (String sortSpec : List.of(
                "employee.fullName,asc",
                "employee.department.name,asc",
                "startDate,asc",
                "days,desc",
                "status,asc")) {
            mockMvc.perform(get("/api/leave")
                            .param("page", "0")
                            .param("size", "2")
                            .param("sort", sortSpec)
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", hasSize(2)))
                    .andExpect(jsonPath("$.totalElements", greaterThanOrEqualTo(3)));
        }

        MvcResult daysDesc = mockMvc.perform(get("/api/leave")
                        .param("page", "0")
                        .param("size", "2")
                        .param("sort", "days,desc")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode firstLeave = objectMapper.readTree(daysDesc.getResponse().getContentAsString())
                .get("content").get(0);
        assertEquals(3, firstLeave.get("days").asInt());

        mockMvc.perform(get("/api/leave/me")
                        .param("page", "0")
                        .param("size", "1")
                        .param("sort", "startDate,asc")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requests.content", hasSize(1)))
                .andExpect(jsonPath("$.requests.totalElements", greaterThanOrEqualTo(2)));
    }

    @Test
    void payrollSortAndPagination() throws Exception {
        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");
        Employee hrSort = createTempHrEmployee("HR_SORT_02", "Nhân sự Bảng Lương");
        Employee mgr = findEmployeeByCode("MGR001");
        Employee emp = findEmployeeByCode("EMP001");

        createPayroll(hrSort, 2025, 1, 20, 20_000_000, 22_000_000);
        createPayroll(mgr, 2025, 1, 22, 18_000_000, 19_000_000);
        createPayroll(emp, 2025, 1, 18, 12_000_000, 12_500_000);

        for (String sortSpec : List.of(
                "employee.employeeCode,desc",
                "employee.fullName,asc",
                "netPay,desc",
                "grossPay,asc",
                "paidDays,desc")) {
            mockMvc.perform(get("/api/payroll")
                            .param("year", "2025")
                            .param("month", "1")
                            .param("page", "0")
                            .param("size", "2")
                            .param("sort", sortSpec)
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", hasSize(2)))
                    .andExpect(jsonPath("$.totalElements").value(3))
                    .andExpect(jsonPath("$.totalPages").value(2));
        }

        MvcResult netPayDesc = mockMvc.perform(get("/api/payroll")
                        .param("year", "2025")
                        .param("month", "1")
                        .param("page", "0")
                        .param("size", "2")
                        .param("sort", "netPay,desc")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals("HR_SORT_02", extractFieldList(netPayDesc, "employeeCode").get(0));
    }

    private void createAttendance(
            Employee employee,
            LocalDate workDate,
            AttendanceStatus status,
            int lateMinutes,
            int workMinutes) {
        AttendanceRecord rec = new AttendanceRecord();
        rec.setEmployee(employee);
        rec.setWorkDate(workDate);
        rec.setCheckInTime(LocalTime.of(8, 30).plusMinutes(lateMinutes));
        rec.setCheckOutTime(LocalTime.of(17, 30));
        rec.setStatus(status);
        rec.setLateMinutes(lateMinutes);
        rec.setEarlyLeaveMinutes(0);
        rec.setWorkMinutes(workMinutes);
        rec.setManualAdjusted(false);
        createdAttendanceIds.add(attendanceRecordRepository.save(rec).getId());
    }

    private void createLeave(
            Employee employee,
            LeaveType type,
            LocalDate startDate,
            int days,
            LeaveStatus status,
            String reason) {
        LeaveRequest lr = new LeaveRequest();
        lr.setEmployee(employee);
        lr.setLeaveType(type);
        lr.setStartDate(startDate);
        lr.setEndDate(startDate.plusDays(days - 1L));
        lr.setDays(days);
        lr.setReason(reason);
        lr.setStatus(status);
        createdLeaveIds.add(leaveRequestRepository.save(lr).getId());
    }

    private void createPayroll(
            Employee employee,
            int year,
            int month,
            int paidDays,
            long grossPay,
            long netPay) {
        PayrollRecord pr = new PayrollRecord();
        pr.setEmployee(employee);
        pr.setYear(year);
        pr.setMonth(month);
        pr.setBaseSalary(BigDecimal.valueOf(grossPay));
        pr.setStandardWorkingDays(23);
        pr.setPaidDays(paidDays);
        pr.setWorkedDays(paidDays);
        pr.setPaidLeaveDays(0);
        pr.setHolidayDays(0);
        pr.setUnpaidLeaveDays(0);
        pr.setWeekendWorkDays(0);
        pr.setAllowance(BigDecimal.ZERO);
        pr.setBonus(BigDecimal.valueOf(netPay - grossPay));
        pr.setDeduction(BigDecimal.ZERO);
        pr.setGrossPay(BigDecimal.valueOf(grossPay));
        pr.setNetPay(BigDecimal.valueOf(netPay));
        pr.setStatus(PayrollStatus.DRAFT);
        createdPayrollIds.add(payrollRecordRepository.save(pr).getId());
    }
}
