package com.company.employeemanagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.employeemanagement.entity.AttendanceRecord;
import com.company.employeemanagement.entity.AttendanceStatus;
import com.company.employeemanagement.entity.Employee;
import com.company.employeemanagement.repository.AttendanceRecordRepository;
import com.company.employeemanagement.repository.EmployeeRepository;
import com.company.employeemanagement.repository.HolidayRepository;
import com.company.employeemanagement.repository.LeaveRequestRepository;
import com.company.employeemanagement.repository.PayrollRecordRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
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
class HourlyLeaveAndLateEarlyIntegrationTest {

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

    @Autowired
    private EmployeeRepository employeeRepository;

    @BeforeEach
    void setUp() {
        payrollRecordRepository.deleteAll();
        attendanceRecordRepository.deleteAll();
        leaveRequestRepository.deleteAll();
        holidayRepository.deleteAll();
        clock.setVnDateTime(2026, 12, 1, 8, 0, 0);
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

    private Employee findEmployeeByCode(String code) {
        return employeeRepository.findAll().stream()
                .filter(e -> code.equalsIgnoreCase(e.getEmployeeCode()))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void onlyLateArrivalAndEarlyDepartureAllowHourlyWhileRegularLeavesStayFullDay() throws Exception {
        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");
        String empToken = loginAndGetToken("EMP001", "EMP001");
        String mgrToken = loginAndGetToken("MGR001", "MGR001");

        // Reject ANNUAL, SICK, UNPAID as HOURLY
        for (String type : new String[] {"ANNUAL", "SICK", "UNPAID"}) {
            mockMvc.perform(post("/api/leave")
                            .header("Authorization", "Bearer " + empToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "leaveType", type,
                                    "durationType", "HOURLY",
                                    "startDate", "2026-12-01",
                                    "endDate", "2026-12-01",
                                    "startTime", "08:30",
                                    "endTime", "10:30",
                                    "reason", "Không được phép theo giờ"))))
                    .andExpect(status().isBadRequest());
        }

        // Reject LATE_ARRIVAL, EARLY_DEPARTURE, and EMERGENCY as FULL_DAY
        for (String type : new String[] {"LATE_ARRIVAL", "EARLY_DEPARTURE", "EMERGENCY"}) {
            mockMvc.perform(post("/api/leave")
                            .header("Authorization", "Bearer " + empToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "leaveType", type,
                                    "durationType", "FULL_DAY",
                                    "startDate", "2026-12-01",
                                    "endDate", "2026-12-01",
                                    "reason", "Không được phép theo ngày"))))
                    .andExpect(status().isBadRequest());
        }

        // 1. Tue 2026-12-01: Full-day ANNUAL leave (1 day / 480m)
        clock.setVnDateTime(2026, 12, 1, 8, 0, 0);
        MvcResult annualCreate = mockMvc.perform(post("/api/leave")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "ANNUAL",
                                "durationType", "FULL_DAY",
                                "startDate", "2026-12-01",
                                "endDate", "2026-12-01",
                                "reason", "Nghỉ phép năm 1 ngày"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.durationType").value("FULL_DAY"))
                .andExpect(jsonPath("$.days").value(1))
                .andExpect(jsonPath("$.leaveMinutes").value(480))
                .andReturn();
        long annualId = objectMapper.readTree(annualCreate.getResponse().getContentAsString()).get("id").asLong();
        mockMvc.perform(put("/api/leave/{id}/approve", annualId)
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        Employee emp = findEmployeeByCode("EMP001");
        AttendanceRecord dec01 = attendanceRecordRepository
                .findByEmployeeIdAndWorkDate(emp.getId(), LocalDate.of(2026, 12, 1))
                .orElseThrow();
        assertThat(dec01.getStatus()).isEqualTo(AttendanceStatus.ON_LEAVE);

        // 2. Wed 2026-12-02: LATE_ARRIVAL 08:30-10:00 (90m)
        MvcResult lateCreate = mockMvc.perform(post("/api/leave")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "LATE_ARRIVAL",
                                "durationType", "HOURLY",
                                "startDate", "2026-12-02",
                                "endDate", "2026-12-02",
                                "startTime", "08:30",
                                "endTime", "10:00",
                                "reason", "Đi khám răng buổi sáng"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.leaveMinutes").value(90))
                .andExpect(jsonPath("$.days").value(0))
                .andReturn();
        long lateId = objectMapper.readTree(lateCreate.getResponse().getContentAsString()).get("id").asLong();
        mockMvc.perform(put("/api/leave/{id}/approve", lateId)
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isOk());

        // Check in at 10:16:00 (> 15m after 10:00) -> LATE, 16 lateMinutes
        clock.setVnDateTime(2026, 12, 2, 10, 16, 0);
        mockMvc.perform(post("/api/attendance/check-in")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("LATE"))
                .andExpect(jsonPath("$.lateMinutes").value(16));

        // Check out at 19:16:00 -> 9h gross - 1h lunch = 480m regular, 0 OT
        clock.setVnDateTime(2026, 12, 2, 19, 16, 0);
        mockMvc.perform(post("/api/attendance/check-out")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workMinutes").value(480))
                .andExpect(jsonPath("$.regularMinutes").value(480))
                .andExpect(jsonPath("$.overtimeMinutes").value(0));

        // 3. Thu 2026-12-03: Combine LATE_ARRIVAL (08:30-10:00 = 90m) + EARLY_DEPARTURE (15:30-17:30 = 120m)
        clock.setVnDateTime(2026, 12, 3, 8, 20, 0);
        MvcResult comboLate = mockMvc.perform(post("/api/leave")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "LATE_ARRIVAL",
                                "startDate", "2026-12-03",
                                "endDate", "2026-12-03",
                                "startTime", "08:30",
                                "endTime", "10:00",
                                "reason", "Đi muộn sáng"))))
                .andExpect(status().isCreated())
                .andReturn();
        long comboLateId = objectMapper.readTree(comboLate.getResponse().getContentAsString()).get("id").asLong();
        mockMvc.perform(put("/api/leave/{id}/approve", comboLateId)
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isOk());

        // Overlapping EARLY_DEPARTURE (09:30-17:30) fails with 409 Conflict
        mockMvc.perform(post("/api/leave")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "EARLY_DEPARTURE",
                                "startDate", "2026-12-03",
                                "endDate", "2026-12-03",
                                "startTime", "09:30",
                                "endTime", "17:30",
                                "reason", "Trùng khung giờ"))))
                .andExpect(status().isConflict());

        // Non-overlapping touching boundary making >= 480m total (10:00-17:30 = 390m; 90 + 390 = 480m) fails with 400
        mockMvc.perform(post("/api/leave")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "EARLY_DEPARTURE",
                                "startDate", "2026-12-03",
                                "endDate", "2026-12-03",
                                "startTime", "10:00",
                                "endTime", "17:30",
                                "reason", "Tổng bằng 8 giờ"))))
                .andExpect(status().isBadRequest());

        MvcResult comboEarly = mockMvc.perform(post("/api/leave")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "EARLY_DEPARTURE",
                                "startDate", "2026-12-03",
                                "endDate", "2026-12-03",
                                "startTime", "15:30",
                                "endTime", "17:30",
                                "reason", "Đưa con đi học"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.leaveMinutes").value(120))
                .andReturn();
        long comboEarlyId = objectMapper.readTree(comboEarly.getResponse().getContentAsString()).get("id").asLong();
        mockMvc.perform(put("/api/leave/{id}/approve", comboEarlyId)
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isOk());

        // Check in 10:10 (within 15m of 10:00), check out 15:20 (within 15m of 15:30) -> PRESENT, 250m worked
        clock.setVnDateTime(2026, 12, 3, 10, 10, 0);
        mockMvc.perform(post("/api/attendance/check-in")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PRESENT"));
        clock.setVnDateTime(2026, 12, 3, 15, 20, 0);
        mockMvc.perform(post("/api/attendance/check-out")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PRESENT"))
                .andExpect(jsonPath("$.lateMinutes").value(0))
                .andExpect(jsonPath("$.earlyLeaveMinutes").value(0))
                .andExpect(jsonPath("$.workMinutes").value(250));

        // 4. Fri 2026-12-04: Lunch jump (LATE_ARRIVAL 08:30-12:00 = 210m -> check-in 13:10 is PRESENT 0 late)
        clock.setVnDateTime(2026, 12, 4, 8, 0, 0);
        MvcResult lunchCreate = mockMvc.perform(post("/api/leave")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "LATE_ARRIVAL",
                                "startDate", "2026-12-04",
                                "endDate", "2026-12-04",
                                "startTime", "08:30",
                                "endTime", "12:00",
                                "reason", "Bận việc cả buổi sáng"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.leaveMinutes").value(210))
                .andReturn();
        long lunchId = objectMapper.readTree(lunchCreate.getResponse().getContentAsString()).get("id").asLong();
        mockMvc.perform(put("/api/leave/{id}/approve", lunchId)
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isOk());

        clock.setVnDateTime(2026, 12, 4, 13, 10, 0);
        mockMvc.perform(post("/api/attendance/check-in")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PRESENT"))
                .andExpect(jsonPath("$.lateMinutes").value(0));
        clock.setVnDateTime(2026, 12, 4, 17, 30, 0);
        mockMvc.perform(post("/api/attendance/check-out")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workMinutes").value(260));

        // 5. Mon 2026-12-07: Retroactive LATE_ARRIVAL approval recalculates LATE -> PRESENT, then cancel future succeeds
        clock.setVnDateTime(2026, 12, 7, 10, 0, 0);
        mockMvc.perform(post("/api/attendance/check-in")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("LATE"))
                .andExpect(jsonPath("$.lateMinutes").value(90));

        MvcResult retroCreate = mockMvc.perform(post("/api/leave")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "LATE_ARRIVAL",
                                "startDate", "2026-12-07",
                                "endDate", "2026-12-07",
                                "startTime", "08:30",
                                "endTime", "10:00",
                                "reason", "Kẹt xe xin đi muộn"))))
                .andExpect(status().isCreated())
                .andReturn();
        long retroId = objectMapper.readTree(retroCreate.getResponse().getContentAsString()).get("id").asLong();
        mockMvc.perform(put("/api/leave/{id}/approve", retroId)
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isOk());

        AttendanceRecord dec07 = attendanceRecordRepository
                .findByEmployeeIdAndWorkDate(emp.getId(), LocalDate.of(2026, 12, 7))
                .orElseThrow();
        assertThat(dec07.getStatus()).isEqualTo(AttendanceStatus.PRESENT);
        assertThat(dec07.getLateMinutes()).isEqualTo(0);

        // Cancel future approved LATE_ARRIVAL before start time succeeds
        MvcResult futureLate = mockMvc.perform(post("/api/leave")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "LATE_ARRIVAL",
                                "startDate", "2026-12-08",
                                "endDate", "2026-12-08",
                                "startTime", "08:30",
                                "endTime", "09:45",
                                "reason", "Đi muộn 1h15p"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.leaveMinutes").value(75))
                .andReturn();
        long futureLateId = objectMapper.readTree(futureLate.getResponse().getContentAsString()).get("id").asLong();
        mockMvc.perform(put("/api/leave/{id}/approve", futureLateId)
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/leave/{id}/cancel", futureLateId)
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        // Quota unchanged by LATE_ARRIVAL/EARLY_DEPARTURE (only 1 full day ANNUAL used = 480m)
        mockMvc.perform(get("/api/leave/me")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usedAnnualDays").value(1))
                .andExpect(jsonPath("$.usedAnnualMinutes").value(480));

        // 6. Wed 2026-12-09: Mid-shift EMERGENCY 10:00-11:30 (90m)
        // Employee works 08:30-17:30 -> workMinutes = 540 - 90 (emergency) - 60 (lunch) = 390m
        clock.setVnDateTime(2026, 12, 9, 8, 30, 0);
        MvcResult emergMid = mockMvc.perform(post("/api/leave")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "EMERGENCY",
                                "durationType", "HOURLY",
                                "startDate", "2026-12-09",
                                "endDate", "2026-12-09",
                                "startTime", "10:00",
                                "endTime", "11:30",
                                "reason", "Việc khẩn cấp gia đình"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.leaveMinutes").value(90))
                .andReturn();
        long emergMidId = objectMapper.readTree(emergMid.getResponse().getContentAsString()).get("id").asLong();
        mockMvc.perform(put("/api/leave/{id}/approve", emergMidId)
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/attendance/check-in")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isCreated());
        clock.setVnDateTime(2026, 12, 9, 17, 30, 0);
        mockMvc.perform(post("/api/attendance/check-out")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PRESENT"))
                .andExpect(jsonPath("$.workMinutes").value(390))
                .andExpect(jsonPath("$.regularMinutes").value(390))
                .andExpect(jsonPath("$.overtimeMinutes").value(0));

        // 7. Thu 2026-12-10: EMERGENCY spanning lunch 11:00-14:00 (net 120m excluding lunch)
        // Employee works 08:30-18:30 (600m span - 180m merged [11:00,14:00] = 420m work; 420+120=540m -> 60m OT 1.5x, 360m regular)
        clock.setVnDateTime(2026, 12, 10, 8, 30, 0);
        MvcResult emergLunch = mockMvc.perform(post("/api/leave")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "EMERGENCY",
                                "durationType", "HOURLY",
                                "startDate", "2026-12-10",
                                "endDate", "2026-12-10",
                                "startTime", "11:00",
                                "endTime", "14:00",
                                "reason", "Xử lý việc khẩn cấp trưa"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.leaveMinutes").value(120))
                .andReturn();
        long emergLunchId = objectMapper.readTree(emergLunch.getResponse().getContentAsString()).get("id").asLong();
        mockMvc.perform(put("/api/leave/{id}/approve", emergLunchId)
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/attendance/check-in")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isCreated());
        clock.setVnDateTime(2026, 12, 10, 18, 30, 0);
        mockMvc.perform(post("/api/attendance/check-out")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PRESENT"))
                .andExpect(jsonPath("$.workMinutes").value(420))
                .andExpect(jsonPath("$.regularMinutes").value(360))
                .andExpect(jsonPath("$.overtimeMinutes").value(60));

        // Annual quota now includes ANNUAL (480) + EMERGENCY (90 + 120) = 690m
        mockMvc.perform(get("/api/leave/me")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usedAnnualMinutes").value(690));

        // 8. Verify Payroll calculation for 2026-12:
        // Paid leave minutes: Dec 1 (480) + Dec 9 (90) + Dec 10 (120) = 690m
        // Worked regular minutes: Dec 2 (480) + Dec 3 (250) + Dec 4 (260) + Dec 9 (390) + Dec 10 (360) = 1740m
        // Paid regular minutes: 1740 + 690 = 2430m
        // Overtime minutes: 60m (from Dec 10)
        clock.setVnDateTime(2026, 12, 31, 18, 0, 0);
        MvcResult calcRes = mockMvc.perform(post("/api/payroll/calculate")
                        .param("year", "2026")
                        .param("month", "12")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode records = objectMapper.readTree(calcRes.getResponse().getContentAsString()).get("records");
        JsonNode empPayroll = null;
        for (JsonNode r : records) {
            if ("EMP001".equals(r.get("employeeCode").asText())) {
                empPayroll = r;
                break;
            }
        }
        assertThat(empPayroll).isNotNull();
        assertThat(empPayroll.get("paidLeaveDays").asInt()).isEqualTo(1);
        assertThat(empPayroll.get("paidLeaveMinutes").asInt()).isEqualTo(690);
        assertThat(empPayroll.get("workedRegularMinutes").asInt()).isEqualTo(1740);
        assertThat(empPayroll.get("paidRegularMinutes").asInt()).isEqualTo(2430);
        assertThat(empPayroll.get("overtimeMinutes").asInt()).isEqualTo(60);
        // baseSalary for EMP001 = 15,000,000; 23 weekdays (11040m)
        // grossPay = round(15,000,000 * 2430 / 11040) = 3,301,630
        // overtimePay = round(15,000,000 * 90 / 11040) = 122,283
        assertThat(empPayroll.get("grossPay").asLong()).isEqualTo(3_301_630L);
        assertThat(empPayroll.get("overtimePay").asLong()).isEqualTo(122_283L);
        assertThat(empPayroll.get("netPay").asLong()).isEqualTo(3_423_913L);
    }
}
