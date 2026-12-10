package com.company.employeemanagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.employeemanagement.repository.AttendanceRecordRepository;
import com.company.employeemanagement.repository.HolidayRepository;
import com.company.employeemanagement.repository.LeaveRequestRepository;
import com.company.employeemanagement.repository.PayrollRecordRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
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
class HourlyPayrollAndOvertimeIntegrationTest {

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
    private PayrollRecordRepository payrollRecordRepository;

    @Autowired
    private AttendanceRecordRepository attendanceRecordRepository;

    @Autowired
    private LeaveRequestRepository leaveRequestRepository;

    @Autowired
    private HolidayRepository holidayRepository;

    @BeforeEach
    void setUp() {
        payrollRecordRepository.deleteAll();
        attendanceRecordRepository.deleteAll();
        leaveRequestRepository.deleteAll();
        holidayRepository.deleteAll();
        clock.setVnDateTime(2026, 12, 1, 8, 30, 0);
    }

    @AfterEach
    void tearDown() {
        payrollRecordRepository.deleteAll();
        attendanceRecordRepository.deleteAll();
        leaveRequestRepository.deleteAll();
        holidayRepository.deleteAll();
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

    @Test
    void hourlyAttendanceWithLunchDeductionAndOvertimeRatesCalculatesPayrollCorrectly() throws Exception {
        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");
        String empToken = loginAndGetToken("EMP001", "EMP001");

        // Create holiday on Wednesday 2026-12-09
        mockMvc.perform(post("/api/holidays")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("holidayDate", "2026-12-09", "name", "Ngày lễ test OT"))))
                .andExpect(status().isCreated());

        // 1. Tue 2026-12-01: 08:30 -> 19:30 (11h - 1h lunch = 10h = 600m -> 480 regular + 120 OT at 1.5x)
        clock.setVnDateTime(2026, 12, 1, 8, 30, 0);
        mockMvc.perform(post("/api/attendance/check-in")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isCreated());
        clock.setVnDateTime(2026, 12, 1, 19, 30, 0);
        mockMvc.perform(post("/api/attendance/check-out")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workMinutes").value(600))
                .andExpect(jsonPath("$.regularMinutes").value(480))
                .andExpect(jsonPath("$.overtimeMinutes").value(120));

        // 2. Wed 2026-12-02: 09:30 -> 13:30 (4h - 1h lunch = 3h = 180m -> 180 regular + 0 OT)
        clock.setVnDateTime(2026, 12, 2, 9, 30, 0);
        mockMvc.perform(post("/api/attendance/check-in")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isCreated());
        clock.setVnDateTime(2026, 12, 2, 13, 30, 0);
        mockMvc.perform(post("/api/attendance/check-out")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workMinutes").value(180))
                .andExpect(jsonPath("$.regularMinutes").value(180))
                .andExpect(jsonPath("$.overtimeMinutes").value(0));

        // 3. Thu 2026-12-03: check-in 08:30 without check-out -> 0 workMinutes, 0 regular, 0 OT
        clock.setVnDateTime(2026, 12, 3, 8, 30, 0);
        mockMvc.perform(post("/api/attendance/check-in")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.workMinutes").value(0))
                .andExpect(jsonPath("$.regularMinutes").value(0))
                .andExpect(jsonPath("$.overtimeMinutes").value(0));

        // 4. Sat 2026-12-05: 09:00 -> 14:00 (5h - 1h lunch = 240m -> 0 regular + 240 OT at 2.0x)
        clock.setVnDateTime(2026, 12, 5, 9, 0, 0);
        mockMvc.perform(post("/api/attendance/check-in")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isCreated());
        clock.setVnDateTime(2026, 12, 5, 14, 0, 0);
        mockMvc.perform(post("/api/attendance/check-out")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WEEKEND_WORK"))
                .andExpect(jsonPath("$.workMinutes").value(240))
                .andExpect(jsonPath("$.regularMinutes").value(0))
                .andExpect(jsonPath("$.overtimeMinutes").value(240));

        // 5. Wed 2026-12-09 (Holiday): 10:00 -> 15:00 (5h - 1h lunch = 240m -> 0 regular + 240 OT at 3.0x, plus 480 holiday regular)
        clock.setVnDateTime(2026, 12, 9, 10, 0, 0);
        mockMvc.perform(post("/api/attendance/check-in")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isCreated());
        clock.setVnDateTime(2026, 12, 9, 15, 0, 0);
        mockMvc.perform(post("/api/attendance/check-out")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("HOLIDAY_WORK"))
                .andExpect(jsonPath("$.workMinutes").value(240))
                .andExpect(jsonPath("$.regularMinutes").value(0))
                .andExpect(jsonPath("$.overtimeMinutes").value(240));

        // 6. Calculate payroll for 2026-12 (23 weekdays -> standardWorkingMinutes = 11040)
        clock.setVnDateTime(2026, 12, 31, 18, 0, 0);
        MvcResult calcResult = mockMvc.perform(post("/api/payroll/calculate")
                        .param("year", "2026")
                        .param("month", "12")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode records = objectMapper.readTree(calcResult.getResponse().getContentAsString()).get("records");
        JsonNode empPayroll = null;
        for (JsonNode rec : records) {
            if ("EMP001".equals(rec.get("employeeCode").asText())) {
                empPayroll = rec;
                break;
            }
        }
        assertThat(empPayroll).isNotNull();
        assertThat(empPayroll.get("standardWorkingMinutes").asInt()).isEqualTo(11040);
        assertThat(empPayroll.get("workedRegularMinutes").asInt()).isEqualTo(660);
        assertThat(empPayroll.get("paidRegularMinutes").asInt()).isEqualTo(1140);
        assertThat(empPayroll.get("overtimeMinutes").asInt()).isEqualTo(600);
        assertThat(empPayroll.get("grossPay").asLong()).isEqualTo(1_548_913L);
        assertThat(empPayroll.get("overtimePay").asLong()).isEqualTo(1_875_000L);
        assertThat(empPayroll.get("netPay").asLong()).isEqualTo(3_423_913L);

        // 7. Updating allowance/bonus/deduction preserves overtimePay in netPay
        long payrollId = empPayroll.get("id").asLong();
        mockMvc.perform(put("/api/payroll/{id}", payrollId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "allowance", 500_000,
                                "bonus", 200_000,
                                "deduction", 100_000))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overtimePay").value(1_875_000))
                .andExpect(jsonPath("$.netPay").value(4_023_913));
    }
}
