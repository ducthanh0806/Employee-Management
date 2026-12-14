package com.company.employeemanagement;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.employeemanagement.entity.AttendanceRecord;
import com.company.employeemanagement.entity.AttendanceStatus;
import com.company.employeemanagement.entity.Department;
import com.company.employeemanagement.entity.Employee;
import com.company.employeemanagement.entity.EmployeeStatus;
import com.company.employeemanagement.entity.Gender;
import com.company.employeemanagement.entity.Position;
import com.company.employeemanagement.repository.AttendanceRecordRepository;
import com.company.employeemanagement.repository.DepartmentRepository;
import com.company.employeemanagement.repository.EmployeeRepository;
import com.company.employeemanagement.repository.PositionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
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
class AttendanceStandardDaysBugTest {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @TestConfiguration
    static class FixedClockConfig {
        @Bean
        @Primary
        public Clock bugTestClock() {
            Instant fixed = LocalDateTime.of(2026, 12, 14, 10, 0).atZone(VN_ZONE).toInstant();
            return Clock.fixed(fixed, VN_ZONE);
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AttendanceRecordRepository attendanceRecordRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private PositionRepository positionRepository;

    private Department dept;
    private Position pos;

    @BeforeEach
    void setUp() {
        attendanceRecordRepository.deleteAll();
        dept = departmentRepository.findAll().stream().findFirst().orElseThrow();
        pos = positionRepository.findAll().stream().findFirst().orElseThrow();
    }

    private String loginAsAdmin() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("username", "ADMIN001", "password", "ADMIN001"))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.get("token").asText();
    }

    private Employee createEmployee(
            String code,
            EmployeeStatus status,
            LocalDate hireDate,
            LocalDate resignedDate) {
        return employeeRepository.findByEmployeeCodeIgnoreCase(code)
                .map(existing -> {
                    existing.setStatus(status);
                    existing.setHireDate(hireDate);
                    existing.setResignedDate(resignedDate);
                    return employeeRepository.save(existing);
                })
                .orElseGet(() -> {
                    Employee emp = new Employee();
                    emp.setEmployeeCode(code);
                    emp.setFullName("Bug Test " + code);
                    emp.setDateOfBirth(LocalDate.of(1995, 1, 1));
                    emp.setGender(Gender.MALE);
                    emp.setPhone("0909000" + code.substring(Math.max(0, code.length() - 3)));
                    emp.setEmail(code.toLowerCase() + "@test.local");
                    emp.setDepartment(dept);
                    emp.setPosition(pos);
                    emp.setHireDate(hireDate);
                    emp.setResignedDate(resignedDate);
                    emp.setStatus(status);
                    emp.setBaseSalary(new BigDecimal("15000000"));
                    return employeeRepository.save(emp);
                });
    }

    @Test
    void activeEmployeeWithStaleResignedDateStillGetsDecemberStandardDays() throws Exception {
        Employee activeWithStaleResigned = createEmployee(
                "BUGACT01",
                EmployeeStatus.ACTIVE,
                LocalDate.of(2025, 1, 1),
                LocalDate.of(2026, 11, 28));

        String token = loginAsAdmin();

        // Dec 1..14, 2026 has 10 weekdays (1,2,3,4, 7,8,9,10,11, 14)
        mockMvc.perform(get("/api/attendance/monthly/{employeeId}", activeWithStaleResigned.getId())
                        .header("Authorization", "Bearer " + token)
                        .param("year", "2026")
                        .param("month", "12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.standardWorkingDays").value(10));
    }

    @Test
    void workedDaysMustIgnoreRecordsOutsideHireDateAndEligibleEnd() throws Exception {
        Employee resigned = createEmployee(
                "BUGRES01",
                EmployeeStatus.RESIGNED,
                LocalDate.of(2026, 11, 2),
                LocalDate.of(2026, 11, 28));

        AttendanceRecord afterResigned = new AttendanceRecord();
        afterResigned.setEmployee(resigned);
        afterResigned.setWorkDate(LocalDate.of(2026, 12, 2));
        afterResigned.setCheckInTime(LocalTime.of(8, 30));
        afterResigned.setCheckOutTime(LocalTime.of(17, 30));
        afterResigned.setStatus(AttendanceStatus.PRESENT);
        afterResigned.setWorkMinutes(480);
        afterResigned.setRegularMinutes(480);
        attendanceRecordRepository.save(afterResigned);

        AttendanceRecord beforeHire = new AttendanceRecord();
        beforeHire.setEmployee(resigned);
        beforeHire.setWorkDate(LocalDate.of(2026, 11, 1));
        beforeHire.setCheckInTime(LocalTime.of(8, 30));
        beforeHire.setCheckOutTime(LocalTime.of(17, 30));
        beforeHire.setStatus(AttendanceStatus.WEEKEND_WORK);
        beforeHire.setWorkMinutes(480);
        beforeHire.setOvertimeMinutes(480);
        attendanceRecordRepository.save(beforeHire);

        String token = loginAsAdmin();

        // In Dec 2026: resigned on 2026-11-28 -> standardWorkingDays = 0 AND workedDays = 0
        mockMvc.perform(get("/api/attendance/monthly/{employeeId}", resigned.getId())
                        .header("Authorization", "Bearer " + token)
                        .param("year", "2026")
                        .param("month", "12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.standardWorkingDays").value(0))
                .andExpect(jsonPath("$.summary.workedDays").value(0));

        // In Nov 2026: record on 2026-11-01 (before hireDate 2026-11-02) must not be counted
        mockMvc.perform(get("/api/attendance/monthly/{employeeId}", resigned.getId())
                        .header("Authorization", "Bearer " + token)
                        .param("year", "2026")
                        .param("month", "11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.workedDays").value(0));
    }
}
