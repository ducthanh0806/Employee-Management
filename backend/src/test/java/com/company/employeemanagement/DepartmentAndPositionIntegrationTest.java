package com.company.employeemanagement;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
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
class DepartmentAndPositionIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String loginAdmin() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("username", "ADMIN001", "password", "ADMIN001"))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.get("token").asText();
    }

    @Test
    void departmentAndPositionRejectCaseInsensitiveDuplicateCodeAndName() throws Exception {
        String token = loginAdmin();

        mockMvc.perform(post("/api/departments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"hr\",\"name\":\"Phòng mới\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/departments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"NEW_DEPT\",\"name\":\"nhân sự\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/positions")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"dev\",\"name\":\"Chức vụ mới\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/positions")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"NEW_POS\",\"name\":\"lập trình viên\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void departmentAndPositionCrudActiveCountAndDeleteLifecycle() throws Exception {
        String token = loginAdmin();

        // Create department and position
        MvcResult deptRes = mockMvc.perform(post("/api/departments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"OPS\",\"name\":\"Vận hành\",\"description\":\"Ops team\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.employeeCount").value(0))
                .andReturn();
        long deptId = objectMapper.readTree(deptRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult posRes = mockMvc.perform(post("/api/positions")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"SPEC\",\"name\":\"Chuyên viên\",\"description\":\"Specialist\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.employeeCount").value(0))
                .andReturn();
        long posId = objectMapper.readTree(posRes.getResponse().getContentAsString()).get("id").asLong();

        // Update department
        mockMvc.perform(put("/api/departments/" + deptId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"OPS\",\"name\":\"Vận hành & Hỗ trợ\",\"description\":\"Updated\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Vận hành & Hỗ trợ"));

        // Create an active employee in the new department & position
        Map<String, Object> empPayload = new LinkedHashMap<>();
        empPayload.put("employeeCode", "OPS001");
        empPayload.put("fullName", "Phạm Văn Ops");
        empPayload.put("departmentId", deptId);
        empPayload.put("positionId", posId);
        empPayload.put("hireDate", "2025-02-15");

        MvcResult empRes = mockMvc.perform(post("/api/employees")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(empPayload)))
                .andExpect(status().isCreated())
                .andReturn();
        long empId = objectMapper.readTree(empRes.getResponse().getContentAsString()).get("id").asLong();

        // Filter employees by departmentId
        mockMvc.perform(get("/api/employees")
                        .param("departmentId", String.valueOf(deptId))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].employeeCode").value("OPS001"));

        // Active employeeCount should be 1
        mockMvc.perform(get("/api/departments/" + deptId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employeeCount").value(1));

        mockMvc.perform(get("/api/positions/" + posId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employeeCount").value(1));

        // Delete blocked while employee is ACTIVE -> 409 Conflict
        mockMvc.perform(delete("/api/departments/" + deptId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict());

        mockMvc.perform(delete("/api/positions/" + posId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict());

        // Resign employee (soft delete) -> activeCount becomes 0
        mockMvc.perform(delete("/api/employees/" + empId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/departments/" + deptId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employeeCount").value(0));

        // Now delete succeeds via soft delete while preserving resigned employee history
        mockMvc.perform(delete("/api/departments/" + deptId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(delete("/api/positions/" + posId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/departments/" + deptId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/departments")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code", not(hasItem("OPS"))));

        mockMvc.perform(get("/api/employees/" + empId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESIGNED"))
                .andExpect(jsonPath("$.departmentName").value("Vận hành & Hỗ trợ"))
                .andExpect(jsonPath("$.positionName").value("Chuyên viên"));
    }

    @Test
    void unusedDepartmentIsHardDeletedAndCodeCanBeReused() throws Exception {
        String token = loginAdmin();

        MvcResult created = mockMvc.perform(post("/api/departments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"TEMP\",\"name\":\"Phòng Tạm\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long tempId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(delete("/api/departments/" + tempId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        // Since it had 0 employees, it was hard-deleted so code/name can be created again
        mockMvc.perform(post("/api/departments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"TEMP\",\"name\":\"Phòng Tạm\"}"))
                .andExpect(status().isCreated());
    }
}
