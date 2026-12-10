package com.company.employeemanagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.employeemanagement.entity.Department;
import com.company.employeemanagement.entity.Employee;
import com.company.employeemanagement.entity.Position;
import com.company.employeemanagement.repository.AttendanceRecordRepository;
import com.company.employeemanagement.repository.DepartmentRepository;
import com.company.employeemanagement.repository.EmployeeRepository;
import com.company.employeemanagement.repository.LeaveRequestRepository;
import com.company.employeemanagement.repository.PayrollRecordRepository;
import com.company.employeemanagement.repository.PositionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminSelfProtectionIntegrationTest {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @TestConfiguration
    static class MutableClockConfig {
        @Bean
        @Primary
        public MutableClock testClock() {
            return new MutableClock(VN_ZONE);
        }
    }

    static class MutableClock extends Clock {
        private final ZoneId zone;
        private Instant instant;

        MutableClock(ZoneId zone) {
            this.zone = zone;
            this.instant = LocalDateTime.of(2026, 12, 10, 10, 0).atZone(zone).toInstant();
        }

        void setVnDateTime(int year, int month, int day, int hour, int minute, int second) {
            this.instant = LocalDateTime.of(year, month, day, hour, minute, second)
                    .atZone(zone)
                    .toInstant();
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new MutableClock(zone);
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MutableClock clock;

    @Autowired
    private AttendanceRecordRepository attendanceRecordRepository;

    @Autowired
    private LeaveRequestRepository leaveRequestRepository;

    @Autowired
    private PayrollRecordRepository payrollRecordRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private PositionRepository positionRepository;

    @BeforeEach
    void setUp() {
        payrollRecordRepository.deleteAll();
        leaveRequestRepository.deleteAll();
        attendanceRecordRepository.deleteAll();
        clock.setVnDateTime(2026, 12, 10, 10, 0, 0);
    }

    @AfterEach
    void tearDown() {
        payrollRecordRepository.deleteAll();
        leaveRequestRepository.deleteAll();
        attendanceRecordRepository.deleteAll();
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

    private Department findDepartmentByCode(String code) {
        return departmentRepository.findAll().stream()
                .filter(d -> code.equalsIgnoreCase(d.getCode()))
                .findFirst()
                .orElseThrow();
    }

    private Position findPositionByCode(String code) {
        return positionRepository.findAll().stream()
                .filter(p -> code.equalsIgnoreCase(p.getCode()))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void systemAdminIsDecoupledFromEmployeesAndCannotBeAssignedToEmployees() throws Exception {
        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");

        // 1. /api/auth/me for ADMIN001 has null employeeId & departmentId, fullName = "Quản trị Hệ thống"
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("ADMIN001"))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.employeeId").doesNotExist())
                .andExpect(jsonPath("$.departmentId").doesNotExist())
                .andExpect(jsonPath("$.fullName").value("Quản trị Hệ thống"));

        // 2. ADMIN001 does not appear in employees, attendance summary, or payroll calculate
        String employeesRes = mockMvc.perform(get("/api/employees")
                        .param("size", "100")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(employeesRes).doesNotContain("ADMIN001");

        String summaryRes = mockMvc.perform(get("/api/attendance/summary")
                        .param("year", "2026")
                        .param("month", "12")
                        .param("size", "100")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(summaryRes).doesNotContain("ADMIN001");

        String payrollCalcRes = mockMvc.perform(post("/api/payroll/calculate")
                        .param("year", "2026")
                        .param("month", "12")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(payrollCalcRes).doesNotContain("ADMIN001");

        // 3. System admin calling personal endpoints receives 400 Bad Request
        mockMvc.perform(get("/api/employees/me")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/attendance/today")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/attendance/check-in")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());

        // 4. Cannot create an employee with role=ADMIN or promote an employee to role=ADMIN
        Department itDept = findDepartmentByCode("IT");
        Position devPos = findPositionByCode("DEV");
        Map<String, Object> createAdminAttempt = new LinkedHashMap<>();
        createAdminAttempt.put("employeeCode", "EMP_ADM_BLOCK");
        createAdminAttempt.put("fullName", "Thử Tạo Admin");
        createAdminAttempt.put("departmentId", itDept.getId());
        createAdminAttempt.put("positionId", devPos.getId());
        createAdminAttempt.put("hireDate", "2026-01-10");
        createAdminAttempt.put("role", "ADMIN");

        mockMvc.perform(post("/api/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createAdminAttempt)))
                .andExpect(status().isBadRequest());

        Employee emp001 = findEmployeeByCode("EMP001");
        Map<String, Object> promoteAttempt = new LinkedHashMap<>();
        promoteAttempt.put("employeeCode", emp001.getEmployeeCode());
        promoteAttempt.put("fullName", emp001.getFullName());
        promoteAttempt.put("departmentId", emp001.getDepartment().getId());
        promoteAttempt.put("positionId", emp001.getPosition().getId());
        promoteAttempt.put("hireDate", emp001.getHireDate().toString());
        promoteAttempt.put("status", emp001.getStatus().name());
        promoteAttempt.put("role", "ADMIN");

        mockMvc.perform(put("/api/employees/{id}", emp001.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(promoteAttempt)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void systemAdminAuditNamesDisplayCorrectlyAcrossAttendanceLeaveAndPayroll() throws Exception {
        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");
        String empToken = loginAndGetToken("EMP001", "EMP001");
        Employee emp001 = findEmployeeByCode("EMP001");

        // 1. Admin adjusts attendance -> adjustedByName = "Quản trị Hệ thống"
        mockMvc.perform(put("/api/attendance/manual")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", emp001.getId(),
                                "workDate", "2026-12-08",
                                "checkInTime", "08:30",
                                "checkOutTime", "17:30",
                                "note", "Admin chỉnh công"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.adjustedByName").value("Quản trị Hệ thống"));

        // 2. Employee requests leave and Admin approves -> reviewerName = "Quản trị Hệ thống"
        MvcResult leaveCreate = mockMvc.perform(post("/api/leave")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "ANNUAL",
                                "startDate", "2026-12-15",
                                "endDate", "2026-12-15",
                                "reason", "Nghỉ phép test audit"))))
                .andExpect(status().isCreated())
                .andReturn();
        long leaveId = objectMapper.readTree(leaveCreate.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(put("/api/leave/{id}/approve", leaveId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewerName").value("Quản trị Hệ thống"));

        // 3. Calculate November 2026 payroll (ended before 2026-12-10) and finalize -> finalizedByName = "Quản trị Hệ thống"
        MvcResult calcRes = mockMvc.perform(post("/api/payroll/calculate")
                        .param("year", "2026")
                        .param("month", "11")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        long payrollId = objectMapper.readTree(calcRes.getResponse().getContentAsString())
                .get("records").get(0).get("id").asLong();

        mockMvc.perform(post("/api/payroll/{id}/finalize", payrollId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FINALIZED"))
                .andExpect(jsonPath("$.finalizedByName").value("Quản trị Hệ thống"));
    }
}
