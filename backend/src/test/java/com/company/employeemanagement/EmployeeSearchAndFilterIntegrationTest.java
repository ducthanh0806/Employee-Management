package com.company.employeemanagement;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.employeemanagement.entity.Department;
import com.company.employeemanagement.entity.Employee;
import com.company.employeemanagement.entity.EmployeeStatus;
import com.company.employeemanagement.entity.Gender;
import com.company.employeemanagement.entity.Position;
import com.company.employeemanagement.repository.DepartmentRepository;
import com.company.employeemanagement.repository.EmployeeRepository;
import com.company.employeemanagement.repository.PositionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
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
class EmployeeSearchAndFilterIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private PositionRepository positionRepository;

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
                    emp.setDateOfBirth(LocalDate.of(1996, 3, 15));
                    emp.setGender(Gender.MALE);
                    emp.setPhone("0908111" + code.substring(Math.max(0, code.length() - 3)));
                    emp.setEmail(email);
                    emp.setDepartment(dept);
                    emp.setPosition(pos);
                    emp.setHireDate(LocalDate.of(2024, 1, 10));
                    emp.setStatus(EmployeeStatus.ACTIVE);
                    emp.setBaseSalary(new BigDecimal("16000000"));
                    return employeeRepository.save(emp);
                });
    }

    @Test
    void searchEmployeesMatchesFullNameEmployeeCodeAndEmailCaseInsensitively() throws Exception {
        Department dept = departmentRepository.findAll().stream().findFirst().orElseThrow();
        Position pos = positionRepository.findAll().stream().findFirst().orElseThrow();
        ensureEmployee("SRCH901", "Trần Quang Hải", "quanghai.unique@company.vn", dept, pos);

        String adminToken = login("ADMIN001", "ADMIN001");

        // By full name
        mockMvc.perform(get("/api/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("keyword", "quang hải"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].employeeCode", hasItem("SRCH901")));

        // By employee code (lowercase)
        mockMvc.perform(get("/api/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("keyword", "srch901"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].employeeCode", hasItem("SRCH901")));

        // By email (mixed case)
        mockMvc.perform(get("/api/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("keyword", "QUANGHAI.UNIQUE@company"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].employeeCode", hasItem("SRCH901")));
    }

    @Test
    void filterEmployeesByPositionIdRespectsAdminAndManagerScope() throws Exception {
        var departments = departmentRepository.findAll();
        var positions = positionRepository.findAll();
        Department itDept = departments.stream()
                .filter(d -> "IT".equals(d.getCode()))
                .findFirst()
                .orElse(departments.get(0));
        Department otherDept = departments.stream()
                .filter(d -> !d.getId().equals(itDept.getId()))
                .findFirst()
                .orElse(itDept);
        Position posA = positions.get(0);
        Position posB = positions.size() > 1 ? positions.get(1) : positions.get(0);

        ensureEmployee("POSFLT1", "Nhân viên Chức vụ A", "posa@company.vn", itDept, posA);
        if (!posA.getId().equals(posB.getId())) {
            ensureEmployee("POSFLT2", "Nhân viên Chức vụ B", "posb@company.vn", otherDept, posB);
        }

        String adminToken = login("ADMIN001", "ADMIN001");
        mockMvc.perform(get("/api/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("positionId", String.valueOf(posA.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].employeeCode", hasItem("POSFLT1")))
                .andExpect(jsonPath("$.content[*].positionId", everyItem(is(posA.getId().intValue()))));

        if (!itDept.getId().equals(otherDept.getId())) {
            String mgrToken = login("MGR001", "MGR001");
            mockMvc.perform(get("/api/employees")
                            .header("Authorization", "Bearer " + mgrToken)
                            .param("positionId", String.valueOf(posA.getId())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[*].departmentId", everyItem(is(itDept.getId().intValue()))))
                    .andExpect(jsonPath("$.content[*].employeeCode", not(hasItem("POSFLT2"))));
        }
    }
}
