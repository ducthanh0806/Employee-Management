package com.company.employeemanagement;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.employeemanagement.entity.Department;
import com.company.employeemanagement.entity.Employee;
import com.company.employeemanagement.entity.EmployeeStatus;
import com.company.employeemanagement.entity.Position;
import com.company.employeemanagement.repository.AttendanceRecordRepository;
import com.company.employeemanagement.repository.DepartmentRepository;
import com.company.employeemanagement.repository.EmployeeRepository;
import com.company.employeemanagement.repository.PositionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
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
class AttendanceIntegrationTest {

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
            this.instant = LocalDateTime.of(2026, 12, 1, 8, 30).atZone(zone).toInstant();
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
    private EmployeeRepository employeeRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private PositionRepository positionRepository;

    @BeforeEach
    void setUp() {
        attendanceRecordRepository.deleteAll();
        clock.setVnDateTime(2026, 12, 1, 8, 30, 0);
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
    void checkInOutGraceThresholdDuplicateAndLateEarlyRules() throws Exception {
        String empToken = loginAndGetToken("EMP001", "EMP001");
        String mgrToken = loginAndGetToken("MGR001", "MGR001");

        // Tuesday 2026-12-01 08:45:00 -> within 15-min grace -> PRESENT
        clock.setVnDateTime(2026, 12, 1, 8, 45, 0);
        mockMvc.perform(post("/api/attendance/check-in")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"Đến đúng hạn du di\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PRESENT"))
                .andExpect(jsonPath("$.lateMinutes").value(0));

        // Duplicate check-in same day -> 409 Conflict
        mockMvc.perform(post("/api/attendance/check-in")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isConflict());

        // Check-out at 17:15:00 -> within 15-min grace -> PRESENT (510 - 60 lunch = 450)
        clock.setVnDateTime(2026, 12, 1, 17, 15, 0);
        mockMvc.perform(post("/api/attendance/check-out")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PRESENT"))
                .andExpect(jsonPath("$.earlyLeaveMinutes").value(0))
                .andExpect(jsonPath("$.workMinutes").value(450))
                .andExpect(jsonPath("$.regularMinutes").value(450))
                .andExpect(jsonPath("$.overtimeMinutes").value(0));

        // Duplicate check-out same day -> 409 Conflict
        mockMvc.perform(post("/api/attendance/check-out")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isConflict());

        // Check-out without check-in -> 400 Bad Request
        mockMvc.perform(post("/api/attendance/check-out")
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isBadRequest());

        // MGR001 checks in at 08:46:00 (late) and checks out at 17:14:00 (early) -> LATE_AND_EARLY
        clock.setVnDateTime(2026, 12, 1, 8, 46, 0);
        mockMvc.perform(post("/api/attendance/check-in")
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("LATE"))
                .andExpect(jsonPath("$.lateMinutes").value(16));

        clock.setVnDateTime(2026, 12, 1, 17, 14, 0);
        mockMvc.perform(post("/api/attendance/check-out")
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("LATE_AND_EARLY"))
                .andExpect(jsonPath("$.lateMinutes").value(16))
                .andExpect(jsonPath("$.earlyLeaveMinutes").value(16))
                .andExpect(jsonPath("$.workMinutes").value(448))
                .andExpect(jsonPath("$.regularMinutes").value(448))
                .andExpect(jsonPath("$.overtimeMinutes").value(0));
    }

    @Test
    void weekendWorkAndMonthlySummaryAbsentCalculation() throws Exception {
        String empToken = loginAndGetToken("EMP001", "EMP001");
        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");
        Employee emp = findEmployeeByCode("EMP001");

        // Tue 2026-12-01: on-time check-in & check-out
        clock.setVnDateTime(2026, 12, 1, 8, 25, 0);
        mockMvc.perform(post("/api/attendance/check-in")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isCreated());
        clock.setVnDateTime(2026, 12, 1, 17, 35, 0);
        mockMvc.perform(post("/api/attendance/check-out")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk());

        // Sat 2026-12-05: weekend work -> WEEKEND_WORK, 0 late/early
        clock.setVnDateTime(2026, 12, 5, 10, 0, 0);
        mockMvc.perform(post("/api/attendance/check-in")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("WEEKEND_WORK"))
                .andExpect(jsonPath("$.lateMinutes").value(0));
        clock.setVnDateTime(2026, 12, 5, 14, 0, 0);
        mockMvc.perform(post("/api/attendance/check-out")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WEEKEND_WORK"))
                .andExpect(jsonPath("$.earlyLeaveMinutes").value(0))
                .andExpect(jsonPath("$.workMinutes").value(180))
                .andExpect(jsonPath("$.regularMinutes").value(0))
                .andExpect(jsonPath("$.overtimeMinutes").value(180));

        // Move to Mon 2026-12-07 18:00: weekdays in Dec 1..7 are Dec 1, 2, 3, 4, 7 (5 days)
        clock.setVnDateTime(2026, 12, 7, 18, 0, 0);

        // Admin marks Dec 3 as ON_LEAVE
        Map<String, Object> leaveBody = new LinkedHashMap<>();
        leaveBody.put("employeeId", emp.getId());
        leaveBody.put("workDate", "2026-12-03");
        leaveBody.put("status", "ON_LEAVE");
        leaveBody.put("note", "Nghỉ phép năm");

        mockMvc.perform(put("/api/attendance/manual")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(leaveBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ON_LEAVE"))
                .andExpect(jsonPath("$.manualAdjusted").value(true));

        // Monthly sheet for EMP001: 5 standard days -> 1 present, 1 onLeave, 3 absent (Dec 2,4,7), + 1 weekendWork = 2 workedDays
        mockMvc.perform(get("/api/attendance/monthly/me")
                        .param("year", "2026")
                        .param("month", "12")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.standardWorkingDays").value(5))
                .andExpect(jsonPath("$.summary.workedDays").value(2))
                .andExpect(jsonPath("$.summary.presentOnTimeDays").value(1))
                .andExpect(jsonPath("$.summary.weekendWorkDays").value(1))
                .andExpect(jsonPath("$.summary.onLeaveDays").value(1))
                .andExpect(jsonPath("$.summary.absentDays").value(3));
    }

    @Test
    void rbacForSummaryAndManualAdjustmentByDepartmentAndStatus() throws Exception {
        String empToken = loginAndGetToken("EMP001", "EMP001");
        String mgrToken = loginAndGetToken("MGR001", "MGR001");
        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");

        Employee emp = findEmployeeByCode("EMP001");
        Employee mgr = findEmployeeByCode("MGR001");
        Department itDept = findDepartmentByCode("IT");
        Department hrDept = findDepartmentByCode("HR");
        Position devPos = findPositionByCode("DEV");

        Employee hrEmp = new Employee();
        hrEmp.setEmployeeCode("HR_ATT_01");
        hrEmp.setFullName("Nhân sự Test Công");
        hrEmp.setDepartment(hrDept);
        hrEmp.setPosition(findPositionByCode("HR_SPEC"));
        hrEmp.setHireDate(LocalDate.of(2024, 1, 1));
        hrEmp.setStatus(EmployeeStatus.ACTIVE);
        Employee savedHrEmp = employeeRepository.save(hrEmp);

        clock.setVnDateTime(2026, 12, 3, 10, 0, 0);

        // Employee forbidden from summary, manual, or other's monthly
        mockMvc.perform(get("/api/attendance/summary")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/attendance/monthly/" + mgr.getId())
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isForbidden());

        Map<String, Object> empManualBody = new LinkedHashMap<>();
        empManualBody.put("employeeId", emp.getId());
        empManualBody.put("workDate", "2026-12-02");
        empManualBody.put("checkInTime", "08:30");
        empManualBody.put("checkOutTime", "17:30");

        mockMvc.perform(put("/api/attendance/manual")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(empManualBody)))
                .andExpect(status().isForbidden());

        // Manager summary scoped to IT department
        mockMvc.perform(get("/api/attendance/summary")
                        .param("year", "2026")
                        .param("month", "12")
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].departmentId",
                        everyItem(is(itDept.getId().intValue()))));

        mockMvc.perform(get("/api/attendance/summary")
                        .param("departmentId", String.valueOf(hrDept.getId()))
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isForbidden());

        // Manager can adjust ACTIVE employee in IT
        mockMvc.perform(put("/api/attendance/manual")
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(empManualBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PRESENT"))
                .andExpect(jsonPath("$.manualAdjusted").value(true));

        // Manager cannot adjust employee in HR
        Map<String, Object> hrManualBody = new LinkedHashMap<>();
        hrManualBody.put("employeeId", savedHrEmp.getId());
        hrManualBody.put("workDate", "2026-12-02");
        hrManualBody.put("checkInTime", "08:30");
        hrManualBody.put("checkOutTime", "17:30");

        mockMvc.perform(put("/api/attendance/manual")
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(hrManualBody)))
                .andExpect(status().isForbidden());

        employeeRepository.deleteById(savedHrEmp.getId());

        // Create and resign an IT employee -> Manager cannot adjust RESIGNED, Admin can
        Map<String, Object> createResigned = new LinkedHashMap<>();
        createResigned.put("employeeCode", "IT_RES_ATT");
        createResigned.put("fullName", "IT Đã Nghỉ");
        createResigned.put("departmentId", itDept.getId());
        createResigned.put("positionId", devPos.getId());
        createResigned.put("hireDate", "2026-01-01");

        MvcResult createdRes = mockMvc.perform(post("/api/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createResigned)))
                .andExpect(status().isCreated())
                .andReturn();
        long resignedId = objectMapper.readTree(createdRes.getResponse().getContentAsString())
                .get("id").asLong();

        mockMvc.perform(delete("/api/employees/" + resignedId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        Map<String, Object> resignedManualBody = new LinkedHashMap<>();
        resignedManualBody.put("employeeId", resignedId);
        resignedManualBody.put("workDate", "2026-12-02");
        resignedManualBody.put("checkInTime", "09:00");
        resignedManualBody.put("checkOutTime", "17:00");

        mockMvc.perform(put("/api/attendance/manual")
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(resignedManualBody)))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/attendance/manual")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(resignedManualBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("LATE_AND_EARLY"));
    }

    @Test
    void todayBeforeWorkEndIsPendingAndNotCountedAsAbsent() throws Exception {
        String empToken = loginAndGetToken("EMP001", "EMP001");
        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");
        Employee emp = findEmployeeByCode("EMP001");

        // Wed 2026-12-09 10:30 (before 17:30 workEnd): Dec 1,2,3,4,7,8 are ABSENT (6), Dec 9 is PENDING
        clock.setVnDateTime(2026, 12, 9, 10, 30, 0);

        mockMvc.perform(get("/api/attendance/monthly/me")
                        .param("year", "2026")
                        .param("month", "12")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days[8].date").value("2026-12-09"))
                .andExpect(jsonPath("$.days[8].dayState").value("PENDING"))
                .andExpect(jsonPath("$.summary.standardWorkingDays").value(7))
                .andExpect(jsonPath("$.summary.absentDays").value(6));

        mockMvc.perform(get("/api/attendance/summary")
                        .param("year", "2026")
                        .param("month", "12")
                        .param("keyword", emp.getFullName())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].employeeCode").value("EMP001"))
                .andExpect(jsonPath("$.content[0].summary.absentDays").value(6));

        // At 17:30 (workEnd), today without record becomes ABSENT and absentDays becomes 7
        clock.setVnDateTime(2026, 12, 9, 17, 30, 0);

        mockMvc.perform(get("/api/attendance/monthly/me")
                        .param("year", "2026")
                        .param("month", "12")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days[8].date").value("2026-12-09"))
                .andExpect(jsonPath("$.days[8].dayState").value("ABSENT"))
                .andExpect(jsonPath("$.summary.standardWorkingDays").value(7))
                .andExpect(jsonPath("$.summary.absentDays").value(7));
    }
}
