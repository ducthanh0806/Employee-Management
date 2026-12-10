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
import com.company.employeemanagement.repository.DepartmentRepository;
import com.company.employeemanagement.repository.EmployeeRepository;
import com.company.employeemanagement.repository.PositionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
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
class AuthAndRbacIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private PositionRepository positionRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    private final List<Long> createdEmployeeIds = new ArrayList<>();

    @AfterEach
    void tearDown() {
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
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.get("token").asText();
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

    private Employee findEmployeeByCode(String code) {
        return employeeRepository.findAll().stream()
                .filter(e -> code.equalsIgnoreCase(e.getEmployeeCode()))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void unauthenticatedRequestsReturn401() throws Exception {
        mockMvc.perform(get("/api/employees"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(get("/api/departments"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidLoginReturns401AndLogoutReturns204() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("username", "ADMIN001", "password", "wrongpass"))))
                .andExpect(status().isUnauthorized());

        String token = loginAndGetToken("ADMIN001", "ADMIN001");
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("ADMIN001"))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.employeeId").doesNotExist())
                .andExpect(jsonPath("$.fullName").value("Quản trị Hệ thống"));

        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
    }

    @Test
    void employeeCanOnlyReadOwnProfile() throws Exception {
        String empToken = loginAndGetToken("EMP001", "EMP001");
        Employee emp = findEmployeeByCode("EMP001");
        Employee mgr = findEmployeeByCode("MGR001");

        mockMvc.perform(get("/api/employees/me")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employeeCode").value("EMP001"));

        mockMvc.perform(get("/api/employees/" + emp.getId())
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employeeCode").value("EMP001"));

        mockMvc.perform(get("/api/employees/" + mgr.getId())
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/employees")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/employees/" + emp.getId())
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/departments")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"OPS\",\"name\":\"Ops\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void managerScopedToOwnDepartmentAndCannotDeleteOrChangeCatalogs() throws Exception {
        String mgrToken = loginAndGetToken("MGR001", "MGR001");
        Department itDept = findDepartmentByCode("IT");
        Department hrDept = findDepartmentByCode("HR");
        Position devPos = findPositionByCode("DEV");
        Employee itEmp = findEmployeeByCode("EMP001");

        Employee hrEmp = new Employee();
        hrEmp.setEmployeeCode("HR_RBAC_01");
        hrEmp.setFullName("Nhân sự RBAC");
        hrEmp.setDepartment(hrDept);
        hrEmp.setPosition(findPositionByCode("HR_SPEC"));
        hrEmp.setHireDate(LocalDate.of(2024, 1, 1));
        hrEmp.setStatus(EmployeeStatus.ACTIVE);
        Employee savedHrEmp = employeeRepository.save(hrEmp);
        createdEmployeeIds.add(savedHrEmp.getId());

        mockMvc.perform(get("/api/employees")
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].departmentId",
                        everyItem(is(itDept.getId().intValue()))));

        mockMvc.perform(get("/api/employees?departmentId=" + hrDept.getId())
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/employees/" + savedHrEmp.getId())
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/employees/" + itEmp.getId())
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isForbidden());

        // Manager cannot set RESIGNED via PUT
        Map<String, Object> resignAttempt = new LinkedHashMap<>();
        resignAttempt.put("employeeCode", itEmp.getEmployeeCode());
        resignAttempt.put("fullName", itEmp.getFullName());
        resignAttempt.put("departmentId", itDept.getId());
        resignAttempt.put("positionId", devPos.getId());
        resignAttempt.put("hireDate", itEmp.getHireDate().toString());
        resignAttempt.put("status", "RESIGNED");

        mockMvc.perform(put("/api/employees/" + itEmp.getId())
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(resignAttempt)))
                .andExpect(status().isForbidden());

        // Manager cannot create employee in HR
        Map<String, Object> createOtherDept = new LinkedHashMap<>();
        createOtherDept.put("employeeCode", "HR_NEW1");
        createOtherDept.put("fullName", "HR Test");
        createOtherDept.put("departmentId", hrDept.getId());
        createOtherDept.put("positionId", devPos.getId());
        createOtherDept.put("hireDate", "2025-01-10");

        mockMvc.perform(post("/api/employees")
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createOtherDept)))
                .andExpect(status().isForbidden());

        // Manager can create employee in IT -> auto creates account
        Map<String, Object> createOwnDept = new LinkedHashMap<>();
        createOwnDept.put("employeeCode", "IT_NEW1");
        createOwnDept.put("fullName", "IT Newcomer");
        createOwnDept.put("departmentId", itDept.getId());
        createOwnDept.put("positionId", devPos.getId());
        createOwnDept.put("hireDate", "2025-01-10");

        mockMvc.perform(post("/api/employees")
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createOwnDept)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value("IT_NEW1"))
                .andExpect(jsonPath("$.role").value("EMPLOYEE"));

        loginAndGetToken("IT_NEW1", "IT_NEW1");

        // Manager cannot mutate departments/positions
        mockMvc.perform(post("/api/positions")
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"ARCH\",\"name\":\"Architect\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCreatesEmployeeAutoCreatesAccountAndSoftDeleteLocksLogin() throws Exception {
        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");
        Department finDept = findDepartmentByCode("FIN");
        Position accPos = findPositionByCode("ACC");

        Map<String, Object> createBody = new LinkedHashMap<>();
        createBody.put("employeeCode", "FIN_NEW1");
        createBody.put("fullName", "Kế toán Mới");
        createBody.put("departmentId", finDept.getId());
        createBody.put("positionId", accPos.getId());
        createBody.put("hireDate", "2025-02-01");

        MvcResult createResult = mockMvc.perform(post("/api/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createBody)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value("FIN_NEW1"))
                .andExpect(jsonPath("$.role").value("EMPLOYEE"))
                .andReturn();

        long createdId = objectMapper.readTree(createResult.getResponse().getContentAsString())
                .get("id").asLong();

        // Newly auto-created employee can login with employeeCode, but must change password first
        MvcResult initialLoginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("username", "FIN_NEW1", "password", "FIN_NEW1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.mustChangePassword").value(true))
                .andReturn();
        String initialToken = objectMapper.readTree(initialLoginResult.getResponse().getContentAsString())
                .get("token").asText();

        mockMvc.perform(get("/api/employees/me")
                        .header("Authorization", "Bearer " + initialToken))
                .andExpect(status().isForbidden());

        MvcResult changePasswordResult = mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", "Bearer " + initialToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("currentPassword", "FIN_NEW1", "newPassword", "Newpass123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.mustChangePassword").value(false))
                .andReturn();
        String newEmpToken = objectMapper.readTree(changePasswordResult.getResponse().getContentAsString())
                .get("token").asText();

        mockMvc.perform(get("/api/employees/me")
                        .header("Authorization", "Bearer " + newEmpToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employeeCode").value("FIN_NEW1"));

        // Admin soft deletes -> RESIGNED -> locks account & invalidates existing JWT
        mockMvc.perform(delete("/api/employees/" + createdId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/employees/me")
                        .header("Authorization", "Bearer " + newEmpToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("username", "FIN_NEW1", "password", "Newpass123"))))
                .andExpect(status().isUnauthorized());
    }
}
