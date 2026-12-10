package com.company.employeemanagement;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.employeemanagement.entity.Department;
import com.company.employeemanagement.entity.Employee;
import com.company.employeemanagement.entity.Position;
import com.company.employeemanagement.repository.AppUserRepository;
import com.company.employeemanagement.repository.AttendanceRecordRepository;
import com.company.employeemanagement.repository.DepartmentRepository;
import com.company.employeemanagement.repository.EmployeeRepository;
import com.company.employeemanagement.repository.LeaveRequestRepository;
import com.company.employeemanagement.repository.PositionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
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
class ManagerPeerIsolationIntegrationTest {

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
    private AppUserRepository appUserRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private PositionRepository positionRepository;

    private final List<Long> createdEmployeeIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        attendanceRecordRepository.deleteAll();
        leaveRequestRepository.deleteAll();
        clock.setVnDateTime(2026, 12, 10, 10, 0, 0);
    }

    @AfterEach
    void tearDown() {
        attendanceRecordRepository.deleteAll();
        leaveRequestRepository.deleteAll();
        for (Long empId : createdEmployeeIds) {
            appUserRepository.findByEmployeeId(empId).ifPresent(appUserRepository::delete);
            employeeRepository.deleteById(empId);
        }
        createdEmployeeIds.clear();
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

    private long createPeerManagerInIt(String adminToken, Department itDept, Position pos) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("employeeCode", "MGR_PEER_IT");
        body.put("fullName", "Quản lý Đồng Cấp IT");
        body.put("departmentId", itDept.getId());
        body.put("positionId", pos.getId());
        body.put("hireDate", "2026-01-05");
        body.put("role", "MANAGER");

        MvcResult result = mockMvc.perform(post("/api/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("MANAGER"))
                .andReturn();

        long id = objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
        createdEmployeeIds.add(id);
        return id;
    }

    @Test
    void managerCannotMutatePeerManagerOrSelfAcrossEmployeeAttendanceAndLeave() throws Exception {
        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");
        String mgrToken = loginAndGetToken("MGR001", "MGR001");

        Department itDept = findDepartmentByCode("IT");
        Position devPos = findPositionByCode("DEV");
        Employee mgr001 = findEmployeeByCode("MGR001");
        long mgrPeerId = createPeerManagerInIt(adminToken, itDept, devPos);
        String initialMgrPeerToken = loginAndGetToken("MGR_PEER_IT", "MGR_PEER_IT");
        MvcResult changePassRes = mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", "Bearer " + initialMgrPeerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("currentPassword", "MGR_PEER_IT", "newPassword", "PeerMgrPass9"))))
                .andExpect(status().isOk())
                .andReturn();
        String mgrPeerToken = objectMapper.readTree(changePassRes.getResponse().getContentAsString())
                .get("token").asText();

        // 1. Employee update: MGR001 cannot update MGR_PEER_IT or self; ADMIN001 can update MGR_PEER_IT
        Map<String, Object> updatePeerBody = new LinkedHashMap<>();
        updatePeerBody.put("employeeCode", "MGR_PEER_IT");
        updatePeerBody.put("fullName", "Tên bị sửa bởi peer");
        updatePeerBody.put("departmentId", itDept.getId());
        updatePeerBody.put("positionId", devPos.getId());
        updatePeerBody.put("hireDate", "2026-01-05");

        mockMvc.perform(put("/api/employees/{id}", mgrPeerId)
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updatePeerBody)))
                .andExpect(status().isForbidden());

        Map<String, Object> updateSelfBody = new LinkedHashMap<>();
        updateSelfBody.put("employeeCode", mgr001.getEmployeeCode());
        updateSelfBody.put("fullName", "Tự sửa hồ sơ");
        updateSelfBody.put("departmentId", itDept.getId());
        updateSelfBody.put("positionId", mgr001.getPosition().getId());
        updateSelfBody.put("hireDate", mgr001.getHireDate().toString());

        mockMvc.perform(put("/api/employees/{id}", mgr001.getId())
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateSelfBody)))
                .andExpect(status().isForbidden());

        updatePeerBody.put("fullName", "Quản lý Đồng Cấp IT Updated");
        mockMvc.perform(put("/api/employees/{id}", mgrPeerId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updatePeerBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Quản lý Đồng Cấp IT Updated"));

        // 2. Attendance: MGR001 can view monthly (with employeeRole=MANAGER), but cannot adjust peer or self; ADMIN001 can
        mockMvc.perform(get("/api/attendance/monthly/{id}", mgrPeerId)
                        .param("year", "2026")
                        .param("month", "12")
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employeeRole").value("MANAGER"));

        Map<String, Object> adjustPeerBody = Map.of(
                "employeeId", mgrPeerId,
                "workDate", "2026-12-08",
                "checkInTime", "08:30",
                "checkOutTime", "17:30",
                "note", "Chỉnh công đồng cấp");

        mockMvc.perform(put("/api/attendance/manual")
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adjustPeerBody)))
                .andExpect(status().isForbidden());

        Map<String, Object> adjustSelfBody = Map.of(
                "employeeId", mgr001.getId(),
                "workDate", "2026-12-08",
                "checkInTime", "08:30",
                "checkOutTime", "17:30",
                "note", "Tự chỉnh công");

        mockMvc.perform(put("/api/attendance/manual")
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adjustSelfBody)))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/attendance/manual")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adjustPeerBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PRESENT"));

        // 3. Leave: MGR001 cannot approve, reject, or cancel MGR_PEER_IT's leave; ADMIN001 approves; MGR_PEER_IT self-cancels
        MvcResult createLeaveResult = mockMvc.perform(post("/api/leave")
                        .header("Authorization", "Bearer " + mgrPeerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "ANNUAL",
                                "startDate", "2026-12-15",
                                "endDate", "2026-12-16",
                                "reason", "Nghỉ phép quản lý"))))
                .andExpect(status().isCreated())
                .andReturn();

        long leaveId = objectMapper.readTree(createLeaveResult.getResponse().getContentAsString())
                .get("id")
                .asLong();

        mockMvc.perform(put("/api/leave/{id}/approve", leaveId)
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/leave/{id}/reject", leaveId)
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/leave/{id}/approve", leaveId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        mockMvc.perform(put("/api/leave/{id}/cancel", leaveId)
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/leave/{id}/cancel", leaveId)
                        .header("Authorization", "Bearer " + mgrPeerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }
}
