package com.company.employeemanagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.employeemanagement.entity.AppUser;
import com.company.employeemanagement.entity.Department;
import com.company.employeemanagement.entity.Employee;
import com.company.employeemanagement.entity.EmployeeStatus;
import com.company.employeemanagement.entity.Gender;
import com.company.employeemanagement.entity.LeaveDurationType;
import com.company.employeemanagement.entity.LeaveRequest;
import com.company.employeemanagement.entity.LeaveStatus;
import com.company.employeemanagement.entity.LeaveType;
import com.company.employeemanagement.entity.Position;
import com.company.employeemanagement.entity.Role;
import com.company.employeemanagement.repository.AppUserRepository;
import com.company.employeemanagement.repository.AttendanceRecordRepository;
import com.company.employeemanagement.repository.DepartmentRepository;
import com.company.employeemanagement.repository.EmployeeRepository;
import com.company.employeemanagement.repository.LeaveRequestRepository;
import com.company.employeemanagement.repository.PositionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.LongStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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
class LeaveBulkApproveIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private LeaveRequestRepository leaveRequestRepository;

    @Autowired
    private AttendanceRecordRepository attendanceRecordRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private PositionRepository positionRepository;

    @Autowired
    private AppUserRepository appUserRepository;

    @BeforeEach
    void setUp() {
        attendanceRecordRepository.deleteAll();
        leaveRequestRepository.deleteAll();
    }

    @AfterEach
    void tearDown() {
        attendanceRecordRepository.deleteAll();
        leaveRequestRepository.deleteAll();
    }

    private String login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.get("token").asText();
    }

    private Employee ensureEmployee(String code, String fullName, String email, Department dept, Position pos) {
        return employeeRepository.findByEmployeeCodeIgnoreCase(code)
                .orElseGet(() -> {
                    Employee emp = new Employee();
                    emp.setEmployeeCode(code);
                    emp.setFullName(fullName);
                    emp.setDateOfBirth(LocalDate.of(1995, 5, 20));
                    emp.setGender(Gender.MALE);
                    emp.setPhone("0909888" + code.substring(Math.max(0, code.length() - 3)));
                    emp.setEmail(email);
                    emp.setDepartment(dept);
                    emp.setPosition(pos);
                    emp.setHireDate(LocalDate.of(2024, 1, 10));
                    emp.setStatus(EmployeeStatus.ACTIVE);
                    emp.setBaseSalary(new BigDecimal("15000000"));
                    return employeeRepository.save(emp);
                });
    }

    private LeaveRequest createLeave(Employee employee, LocalDate date, LeaveStatus status) {
        LeaveRequest req = new LeaveRequest();
        req.setEmployee(employee);
        req.setLeaveType(LeaveType.SICK);
        req.setDurationType(LeaveDurationType.FULL_DAY);
        req.setStartDate(date);
        req.setEndDate(date);
        req.setDays(1);
        req.setLeaveMinutes(480);
        req.setReason("Bulk test " + date);
        req.setStatus(status);
        return leaveRequestRepository.save(req);
    }

    @Test
    void adminBulkApproveCommitsValidItemsEvenWhenBatchContainsFailures() throws Exception {
        Employee emp1 = employeeRepository.findByEmployeeCodeIgnoreCase("EMP001").orElseThrow();
        Employee mgr1 = employeeRepository.findByEmployeeCodeIgnoreCase("MGR001").orElseThrow();

        LeaveRequest pending1 = createLeave(emp1, LocalDate.of(2026, 12, 2), LeaveStatus.PENDING);
        LeaveRequest pending2 = createLeave(mgr1, LocalDate.of(2026, 12, 3), LeaveStatus.PENDING);
        LeaveRequest alreadyApproved = createLeave(emp1, LocalDate.of(2026, 12, 4), LeaveStatus.APPROVED);
        long missingId = 999999L;

        String adminToken = login("ADMIN001", "ADMIN001");

        MvcResult result = mockMvc.perform(put("/api/leave/bulk-approve")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "ids", List.of(pending1.getId(), pending2.getId(), alreadyApproved.getId(), missingId),
                                "reviewNote", "Duyệt theo lô"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(4))
                .andExpect(jsonPath("$.succeeded").value(2))
                .andExpect(jsonPath("$.failed").value(2))
                .andExpect(jsonPath("$.results[0].id").value(pending1.getId()))
                .andExpect(jsonPath("$.results[0].success").value(true))
                .andExpect(jsonPath("$.results[1].id").value(pending2.getId()))
                .andExpect(jsonPath("$.results[1].success").value(true))
                .andExpect(jsonPath("$.results[2].id").value(alreadyApproved.getId()))
                .andExpect(jsonPath("$.results[2].success").value(false))
                .andExpect(jsonPath("$.results[3].id").value(missingId))
                .andExpect(jsonPath("$.results[3].success").value(false))
                .andReturn();

        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(root.get("results").get(2).get("message").asText()).isNotBlank();
        assertThat(root.get("results").get(3).get("message").asText()).isNotBlank();

        assertThat(leaveRequestRepository.findById(pending1.getId()).orElseThrow().getStatus())
                .isEqualTo(LeaveStatus.APPROVED);
        assertThat(leaveRequestRepository.findById(pending2.getId()).orElseThrow().getStatus())
                .isEqualTo(LeaveStatus.APPROVED);
    }

    @Test
    void managerBulkApproveEnforcesDepartmentAndSelfPermissionsPerItem() throws Exception {
        Employee mgr1 = employeeRepository.findByEmployeeCodeIgnoreCase("MGR001").orElseThrow();
        Employee sameDeptEmp = employeeRepository.findByEmployeeCodeIgnoreCase("EMP001").orElseThrow();

        var departments = departmentRepository.findAll();
        Department otherDept = departments.stream()
                .filter(d -> !d.getId().equals(mgr1.getDepartment().getId()))
                .findFirst()
                .orElseThrow();
        Position pos = positionRepository.findAll().stream().findFirst().orElseThrow();
        Employee otherDeptEmp = ensureEmployee("BLK902", "Nhân viên Phòng khác", "blk902@company.vn", otherDept, pos);

        LeaveRequest validSameDept = createLeave(sameDeptEmp, LocalDate.of(2026, 12, 7), LeaveStatus.PENDING);
        LeaveRequest ownRequest = createLeave(mgr1, LocalDate.of(2026, 12, 8), LeaveStatus.PENDING);
        LeaveRequest otherDeptRequest = createLeave(otherDeptEmp, LocalDate.of(2026, 12, 9), LeaveStatus.PENDING);

        String mgrToken = login("MGR001", "MGR001");

        mockMvc.perform(put("/api/leave/bulk-approve")
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "ids", List.of(validSameDept.getId(), ownRequest.getId(), otherDeptRequest.getId())))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.succeeded").value(1))
                .andExpect(jsonPath("$.failed").value(2))
                .andExpect(jsonPath("$.results[0].success").value(true))
                .andExpect(jsonPath("$.results[1].success").value(false))
                .andExpect(jsonPath("$.results[2].success").value(false));

        assertThat(leaveRequestRepository.findById(validSameDept.getId()).orElseThrow().getStatus())
                .isEqualTo(LeaveStatus.APPROVED);
        assertThat(leaveRequestRepository.findById(ownRequest.getId()).orElseThrow().getStatus())
                .isEqualTo(LeaveStatus.PENDING);
        assertThat(leaveRequestRepository.findById(otherDeptRequest.getId()).orElseThrow().getStatus())
                .isEqualTo(LeaveStatus.PENDING);
    }

    @Test
    void employeeCannotCallBulkApproveEndpoint() throws Exception {
        Employee emp1 = employeeRepository.findByEmployeeCodeIgnoreCase("EMP001").orElseThrow();
        LeaveRequest req = createLeave(emp1, LocalDate.of(2026, 12, 10), LeaveStatus.PENDING);
        String empToken = login("EMP001", "EMP001");

        mockMvc.perform(put("/api/leave/bulk-approve")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("ids", List.of(req.getId())))))
                .andExpect(status().isForbidden());
    }

    @Test
    void managerCannotBulkApproveAnotherManagerInSameDepartment() throws Exception {
        Employee mgr1 = employeeRepository.findByEmployeeCodeIgnoreCase("MGR001").orElseThrow();
        Employee sameDeptEmp = employeeRepository.findByEmployeeCodeIgnoreCase("EMP001").orElseThrow();
        Position pos = positionRepository.findAll().stream().findFirst().orElseThrow();
        Employee peerManager = ensureEmployee(
                "BLKMGR2", "Quản lý Đồng cấp", "blkmgr2@company.vn", mgr1.getDepartment(), pos);
        appUserRepository.findByUsernameIgnoreCase("BLKMGR2").orElseGet(() -> {
            AppUser user = new AppUser();
            user.setUsername("BLKMGR2");
            user.setPasswordHash("$2a$10$dummyhashforintegrationtest0000000000000000000000000");
            user.setRole(Role.MANAGER);
            user.setEmployee(peerManager);
            user.setDisplayName(peerManager.getFullName());
            user.setEnabled(true);
            return appUserRepository.save(user);
        });

        LeaveRequest peerManagerRequest = createLeave(peerManager, LocalDate.of(2026, 12, 11), LeaveStatus.PENDING);
        LeaveRequest sameDeptEmpRequest = createLeave(sameDeptEmp, LocalDate.of(2026, 12, 14), LeaveStatus.PENDING);
        String mgrToken = login("MGR001", "MGR001");

        mockMvc.perform(put("/api/leave/bulk-approve")
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "ids", List.of(peerManagerRequest.getId(), sameDeptEmpRequest.getId())))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.succeeded").value(1))
                .andExpect(jsonPath("$.failed").value(1))
                .andExpect(jsonPath("$.results[0].id").value(peerManagerRequest.getId()))
                .andExpect(jsonPath("$.results[0].success").value(false))
                .andExpect(jsonPath("$.results[0].message",
                        containsString("Chỉ Admin mới có quyền duyệt đơn nghỉ phép của Quản lý")))
                .andExpect(jsonPath("$.results[1].id").value(sameDeptEmpRequest.getId()))
                .andExpect(jsonPath("$.results[1].success").value(true));

        assertThat(leaveRequestRepository.findById(peerManagerRequest.getId()).orElseThrow().getStatus())
                .isEqualTo(LeaveStatus.PENDING);
        assertThat(leaveRequestRepository.findById(sameDeptEmpRequest.getId()).orElseThrow().getStatus())
                .isEqualTo(LeaveStatus.APPROVED);
    }

    @Test
    void bulkApproveRejectsEmptyIdsWithBadRequest() throws Exception {
        String adminToken = login("ADMIN001", "ADMIN001");
        mockMvc.perform(put("/api/leave/bulk-approve")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("ids", List.of()))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void bulkApproveRejectsUnauthenticatedRequestWithUnauthorized() throws Exception {
        mockMvc.perform(put("/api/leave/bulk-approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("ids", List.of(1L)))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void bulkApproveDeduplicatesIdsAndProcessesEachOnce() throws Exception {
        Employee emp1 = employeeRepository.findByEmployeeCodeIgnoreCase("EMP001").orElseThrow();
        Employee mgr1 = employeeRepository.findByEmployeeCodeIgnoreCase("MGR001").orElseThrow();
        LeaveRequest pending1 = createLeave(emp1, LocalDate.of(2026, 12, 15), LeaveStatus.PENDING);
        LeaveRequest pending2 = createLeave(mgr1, LocalDate.of(2026, 12, 16), LeaveStatus.PENDING);

        String adminToken = login("ADMIN001", "ADMIN001");

        mockMvc.perform(put("/api/leave/bulk-approve")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "ids", List.of(
                                        pending1.getId(),
                                        pending1.getId(),
                                        pending2.getId(),
                                        pending1.getId())))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.succeeded").value(2))
                .andExpect(jsonPath("$.failed").value(0))
                .andExpect(jsonPath("$.results", hasSize(2)))
                .andExpect(jsonPath("$.results[0].id").value(pending1.getId()))
                .andExpect(jsonPath("$.results[0].success").value(true))
                .andExpect(jsonPath("$.results[1].id").value(pending2.getId()))
                .andExpect(jsonPath("$.results[1].success").value(true));

        assertThat(leaveRequestRepository.findById(pending1.getId()).orElseThrow().getStatus())
                .isEqualTo(LeaveStatus.APPROVED);
        assertThat(leaveRequestRepository.findById(pending2.getId()).orElseThrow().getStatus())
                .isEqualTo(LeaveStatus.APPROVED);
    }

    @Test
    void bulkApproveRejectsWhenIdsExceedMaxLimit() throws Exception {
        String adminToken = login("ADMIN001", "ADMIN001");
        List<Long> oversizedIds = LongStream.rangeClosed(1, 101).boxed().toList();

        mockMvc.perform(put("/api/leave/bulk-approve")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("ids", oversizedIds))))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("100")));
    }
}
