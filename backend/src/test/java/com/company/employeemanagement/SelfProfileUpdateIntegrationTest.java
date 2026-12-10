package com.company.employeemanagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.employeemanagement.entity.AppUser;
import com.company.employeemanagement.entity.Employee;
import com.company.employeemanagement.entity.Gender;
import com.company.employeemanagement.entity.Role;
import com.company.employeemanagement.repository.AppUserRepository;
import com.company.employeemanagement.repository.EmployeeRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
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
class SelfProfileUpdateIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private AppUserRepository appUserRepository;

    private Long empId;
    private String origFullName;
    private LocalDate origDob;
    private Gender origGender;
    private String origPhone;
    private String origEmail;
    private String origAddress;
    private String origAvatar;

    @BeforeEach
    void captureOriginalState() {
        Employee emp = employeeRepository.findAll().stream()
                .filter(e -> "EMP001".equalsIgnoreCase(e.getEmployeeCode()))
                .findFirst()
                .orElseThrow();
        empId = emp.getId();
        origFullName = emp.getFullName();
        origDob = emp.getDateOfBirth();
        origGender = emp.getGender();
        origPhone = emp.getPhone();
        origEmail = emp.getEmail();
        origAddress = emp.getAddress();
        origAvatar = emp.getAvatar();
    }

    @AfterEach
    void restoreOriginalState() {
        Employee emp = employeeRepository.findWithDetailsById(empId).orElseThrow();
        emp.setFullName(origFullName);
        emp.setDateOfBirth(origDob);
        emp.setGender(origGender);
        emp.setPhone(origPhone);
        emp.setEmail(origEmail);
        emp.setAddress(origAddress);
        emp.setAvatar(origAvatar);
        employeeRepository.save(emp);

        AppUser user = emp.getUser();
        if (user != null) {
            user.setDisplayName(origFullName);
            appUserRepository.save(user);
        }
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
    void employeeCanUpdatePersonalFieldsAndAvatarWhileCompanyFieldsStayImmutable() throws Exception {
        String empToken = loginAndGetToken("EMP001", "EMP001");
        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");

        Employee original = employeeRepository.findWithDetailsById(empId).orElseThrow();
        BigDecimal origBaseSalary = original.getBaseSalary();
        Long origDeptId = original.getDepartment().getId();
        Long origPosId = original.getPosition().getId();
        LocalDate origHireDate = original.getHireDate();

        // Attempt to also pass company fields in JSON body (mass-assignment attempt)
        Map<String, Object> payload = new HashMap<>();
        payload.put("fullName", "Nguyễn Văn Tự Sửa");
        payload.put("dateOfBirth", "1996-05-20");
        payload.put("gender", "OTHER");
        payload.put("phone", "0987654321");
        payload.put("email", "emp001.updated@company.local");
        payload.put("address", "123 Đường Lê Lợi, Q1, TP.HCM");
        payload.put("avatar", "preset:emerald");
        payload.put("employeeCode", "HACKED999");
        payload.put("baseSalary", 999999999);
        payload.put("departmentId", 999);
        payload.put("positionId", 999);
        payload.put("role", "ADMIN");
        payload.put("status", "RESIGNED");

        mockMvc.perform(put("/api/employees/me")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Nguyễn Văn Tự Sửa"))
                .andExpect(jsonPath("$.dateOfBirth").value("1996-05-20"))
                .andExpect(jsonPath("$.gender").value("OTHER"))
                .andExpect(jsonPath("$.phone").value("0987654321"))
                .andExpect(jsonPath("$.email").value("emp001.updated@company.local"))
                .andExpect(jsonPath("$.address").value("123 Đường Lê Lợi, Q1, TP.HCM"))
                .andExpect(jsonPath("$.avatar").value("preset:emerald"))
                .andExpect(jsonPath("$.employeeCode").value("EMP001"))
                .andExpect(jsonPath("$.departmentId").value(origDeptId))
                .andExpect(jsonPath("$.positionId").value(origPosId))
                .andExpect(jsonPath("$.role").value("EMPLOYEE"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        // Verify auth/me returns updated displayName & avatar
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Nguyễn Văn Tự Sửa"))
                .andExpect(jsonPath("$.avatar").value("preset:emerald"));

        // Verify baseSalary & hireDate & user role unchanged in DB
        Employee reloaded = employeeRepository.findWithDetailsById(empId).orElseThrow();
        assertThat(reloaded.getBaseSalary()).isEqualByComparingTo(origBaseSalary);
        assertThat(reloaded.getHireDate()).isEqualTo(origHireDate);
        assertThat(reloaded.getUser().getRole()).isEqualTo(Role.EMPLOYEE);

        // Valid PNG data URL accepted
        Map<String, Object> pngPayload = new HashMap<>();
        pngPayload.put("fullName", "Nguyễn Văn Tự Sửa");
        pngPayload.put("avatar", "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=");
        mockMvc.perform(put("/api/employees/me")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pngPayload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatar").value(
                        "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="));

        // SVG data URL & arbitrary URL rejected with 400
        for (String badAvatar : new String[] {
            "data:image/svg+xml;base64,PHN2Zz4=",
            "https://evil.example/avatar.png",
            "preset:unknown"
        }) {
            Map<String, Object> badPayload = new HashMap<>();
            badPayload.put("fullName", "Nguyễn Văn Tự Sửa");
            badPayload.put("avatar", badAvatar);
            mockMvc.perform(put("/api/employees/me")
                            .header("Authorization", "Bearer " + empToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(badPayload)))
                    .andExpect(status().isBadRequest());
        }

        // Duplicate email belonging to another employee -> 409 Conflict
        String otherEmail = employeeRepository.findAll().stream()
                .filter(e -> !e.getId().equals(empId) && e.getEmail() != null)
                .map(Employee::getEmail)
                .findFirst()
                .orElseThrow();
        Map<String, Object> dupPayload = new HashMap<>();
        dupPayload.put("fullName", "Nguyễn Văn Tự Sửa");
        dupPayload.put("email", otherEmail);
        mockMvc.perform(put("/api/employees/me")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dupPayload)))
                .andExpect(status().isConflict());

        // System ADMIN (employeeId == null) cannot call /api/employees/me -> 400
        Map<String, Object> adminPayload = new HashMap<>();
        adminPayload.put("fullName", "System Admin");
        mockMvc.perform(put("/api/employees/me")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adminPayload)))
                .andExpect(status().isBadRequest());
    }
}
