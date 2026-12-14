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
class HolidayAttendanceAndLeaveIntegrationTest {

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
            this.instant = LocalDateTime.of(2026, 12, 1, 9, 0).atZone(zone).toInstant();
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
    private HolidayRepository holidayRepository;

    @Autowired
    private LeaveRequestRepository leaveRequestRepository;

    @Autowired
    private AttendanceRecordRepository attendanceRecordRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @BeforeEach
    void setUp() {
        attendanceRecordRepository.deleteAll();
        leaveRequestRepository.deleteAll();
        holidayRepository.deleteAll();
        clock.setVnDateTime(2026, 12, 1, 9, 0, 0);
    }

    @AfterEach
    void tearDown() {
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
    void holidayAttendanceNoCheckInAndHolidayWorkAllowedWithoutLateOrEarly() throws Exception {
        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");
        String empToken = loginAndGetToken("EMP001", "EMP001");

        // Create holiday on Wednesday 2026-12-02
        mockMvc.perform(post("/api/holidays")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("holidayDate", "2026-12-02", "name", "Ngày lễ test"))))
                .andExpect(status().isCreated());

        clock.setVnDateTime(2026, 12, 2, 10, 0, 0);

        // Today status on holiday still allows check-in (Option A)
        mockMvc.perform(get("/api/attendance/today")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.holiday").value(true))
                .andExpect(jsonPath("$.holidayName").value("Ngày lễ test"))
                .andExpect(jsonPath("$.canCheckIn").value(true));

        // Monthly view before check-in: 2026-12-02 is HOLIDAY, 2026-12-01 is ABSENT
        mockMvc.perform(get("/api/attendance/monthly/me")
                        .param("year", "2026")
                        .param("month", "12")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days[1].date").value("2026-12-02"))
                .andExpect(jsonPath("$.days[1].holiday").value(true))
                .andExpect(jsonPath("$.days[1].holidayName").value("Ngày lễ test"))
                .andExpect(jsonPath("$.days[1].dayState").value("HOLIDAY"))
                .andExpect(jsonPath("$.summary.holidayDays").value(1))
                .andExpect(jsonPath("$.summary.absentDays").value(1));

        // Check-in on holiday at 10:00 -> HOLIDAY_WORK, 0 lateMinutes
        mockMvc.perform(post("/api/attendance/check-in")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("HOLIDAY_WORK"))
                .andExpect(jsonPath("$.lateMinutes").value(0));

        // Check-out on holiday at 15:00 -> HOLIDAY_WORK, 0 earlyLeaveMinutes, 240 net workMinutes (300 - 60 lunch)
        clock.setVnDateTime(2026, 12, 2, 15, 0, 0);
        mockMvc.perform(post("/api/attendance/check-out")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("HOLIDAY_WORK"))
                .andExpect(jsonPath("$.lateMinutes").value(0))
                .andExpect(jsonPath("$.earlyLeaveMinutes").value(0))
                .andExpect(jsonPath("$.workMinutes").value(240))
                .andExpect(jsonPath("$.regularMinutes").value(0))
                .andExpect(jsonPath("$.overtimeMinutes").value(240));

        // Monthly view after check-in/out: 2026-12-02 becomes HOLIDAY_WORK, workedDays=1, holidayDays=0, absentDays=1
        mockMvc.perform(get("/api/attendance/monthly/me")
                        .param("year", "2026")
                        .param("month", "12")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days[1].dayState").value("HOLIDAY_WORK"))
                .andExpect(jsonPath("$.summary.workedDays").value(1))
                .andExpect(jsonPath("$.summary.holidayDays").value(0))
                .andExpect(jsonPath("$.summary.absentDays").value(1));
    }

    @Test
    void leaveExcludesHolidaysFromDaysAndAttendanceSync() throws Exception {
        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");
        String empToken = loginAndGetToken("EMP001", "EMP001");
        String mgrToken = loginAndGetToken("MGR001", "MGR001");

        clock.setVnDateTime(2026, 12, 1, 9, 0, 0);

        // Create holiday on Wednesday 2026-12-09
        mockMvc.perform(post("/api/holidays")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("holidayDate", "2026-12-09", "name", "Lễ giữa tuần"))))
                .andExpect(status().isCreated());

        // Leave request only on the holiday -> 400 Bad Request
        mockMvc.perform(post("/api/leave")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "ANNUAL",
                                "startDate", "2026-12-09",
                                "endDate", "2026-12-09",
                                "reason", "Xin nghỉ trúng ngày lễ"))))
                .andExpect(status().isBadRequest());

        // Leave request spanning Tue 2026-12-08 .. Thu 2026-12-10 -> only 2 working days
        MvcResult createResult = mockMvc.perform(post("/api/leave")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "ANNUAL",
                                "startDate", "2026-12-08",
                                "endDate", "2026-12-10",
                                "reason", "Nghỉ phép qua ngày lễ"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.days").value(2))
                .andReturn();

        long leaveId = objectMapper.readTree(createResult.getResponse().getContentAsString())
                .get("id")
                .asLong();

        // Manager approves leave -> still 2 days
        mockMvc.perform(put("/api/leave/{id}/approve", leaveId)
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.days").value(2));

        Employee emp = findEmployeeByCode("EMP001");
        AttendanceRecord recDec08 = attendanceRecordRepository
                .findByEmployeeIdAndWorkDate(emp.getId(), LocalDate.of(2026, 12, 8))
                .orElseThrow();
        AttendanceRecord recDec10 = attendanceRecordRepository
                .findByEmployeeIdAndWorkDate(emp.getId(), LocalDate.of(2026, 12, 10))
                .orElseThrow();
        assertThat(recDec08.getStatus()).isEqualTo(AttendanceStatus.ON_LEAVE);
        assertThat(recDec10.getStatus()).isEqualTo(AttendanceStatus.ON_LEAVE);
        assertThat(attendanceRecordRepository.findByEmployeeIdAndWorkDate(
                emp.getId(), LocalDate.of(2026, 12, 9))).isEmpty();

        mockMvc.perform(get("/api/leave/me")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usedAnnualDays").value(2));

        // Move clock to 2026-12-10 18:00:00 and verify monthly attendance view
        clock.setVnDateTime(2026, 12, 10, 18, 0, 0);
        mockMvc.perform(get("/api/attendance/monthly/me")
                        .param("year", "2026")
                        .param("month", "12")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days[7].date").value("2026-12-08"))
                .andExpect(jsonPath("$.days[7].dayState").value("ON_LEAVE"))
                .andExpect(jsonPath("$.days[8].date").value("2026-12-09"))
                .andExpect(jsonPath("$.days[8].dayState").value("HOLIDAY"))
                .andExpect(jsonPath("$.days[9].date").value("2026-12-10"))
                .andExpect(jsonPath("$.days[9].dayState").value("ON_LEAVE"))
                .andExpect(jsonPath("$.summary.holidayDays").value(1))
                .andExpect(jsonPath("$.summary.onLeaveDays").value(2));
    }

    @Test
    void updateHolidaySupportsAdminChecksDuplicateDateAndEnforcesRole() throws Exception {
        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");
        String mgrToken = loginAndGetToken("MGR001", "MGR001");
        String empToken = loginAndGetToken("EMP001", "EMP001");

        MvcResult firstRes = mockMvc.perform(post("/api/holidays")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "holidayDate", "2026-09-02",
                                "name", "Quốc khánh"))))
                .andExpect(status().isCreated())
                .andReturn();
        long firstId = objectMapper.readTree(firstRes.getResponse().getContentAsString())
                .get("id")
                .asLong();

        mockMvc.perform(post("/api/holidays")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "holidayDate", "2026-04-30",
                                "name", "Giải phóng miền Nam"))))
                .andExpect(status().isCreated());

        // Non-admin rejected with 403
        mockMvc.perform(put("/api/holidays/{id}", firstId)
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "holidayDate", "2026-09-03",
                                "name", "Updated"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/holidays/{id}", firstId)
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "holidayDate", "2026-09-03",
                                "name", "Updated"))))
                .andExpect(status().isForbidden());

        // Duplicate date against another holiday -> 409
        mockMvc.perform(put("/api/holidays/{id}", firstId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "holidayDate", "2026-04-30",
                                "name", "Trùng ngày"))))
                .andExpect(status().isConflict());

        // Not found -> 404
        mockMvc.perform(put("/api/holidays/{id}", 999999L)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "holidayDate", "2026-05-01",
                                "name", "Không tồn tại"))))
                .andExpect(status().isNotFound());

        // Admin updates same or new date -> 200
        mockMvc.perform(put("/api/holidays/{id}", firstId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "holidayDate", "2026-09-03",
                                "name", "Nghỉ lễ Quốc khánh (điều chỉnh)"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(firstId))
                .andExpect(jsonPath("$.holidayDate").value("2026-09-03"))
                .andExpect(jsonPath("$.name").value("Nghỉ lễ Quốc khánh (điều chỉnh)"));
    }
}
