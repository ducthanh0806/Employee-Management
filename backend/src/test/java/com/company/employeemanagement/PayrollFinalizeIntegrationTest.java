package com.company.employeemanagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.employeemanagement.entity.Department;
import com.company.employeemanagement.entity.Employee;
import com.company.employeemanagement.entity.EmployeeStatus;
import com.company.employeemanagement.entity.PayrollRecord;
import com.company.employeemanagement.entity.PayrollStatus;
import com.company.employeemanagement.entity.Position;
import com.company.employeemanagement.repository.DepartmentRepository;
import com.company.employeemanagement.repository.EmployeeRepository;
import com.company.employeemanagement.repository.PayrollRecordRepository;
import com.company.employeemanagement.repository.PositionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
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
class PayrollFinalizeIntegrationTest {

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
            this.instant = LocalDateTime.of(2026, 12, 31, 23, 59, 59).atZone(zone).toInstant();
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
    private EmployeeRepository employeeRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private PositionRepository positionRepository;

    private final List<Long> tempEmployeeIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        payrollRecordRepository.deleteAll();
        clock.setVnDateTime(2026, 12, 31, 23, 59, 59);
    }

    @AfterEach
    void tearDown() {
        payrollRecordRepository.deleteAll();
        if (!tempEmployeeIds.isEmpty()) {
            employeeRepository.deleteAllById(tempEmployeeIds);
            tempEmployeeIds.clear();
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
    void finalizeBlockedBeforeMonthEndsAndAllowedFromNextMonth() throws Exception {
        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");

        clock.setVnDateTime(2026, 12, 31, 23, 59, 59);
        MvcResult calcResult = mockMvc.perform(post("/api/payroll/calculate")
                        .param("year", "2026")
                        .param("month", "12")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode calcRoot = objectMapper.readTree(calcResult.getResponse().getContentAsString());
        long payrollId = calcRoot.get("records").get(0).get("id").asLong();

        // Still on 2026-12-31 -> finalize must fail with 400 Bad Request
        mockMvc.perform(post("/api/payroll/{id}/finalize", payrollId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Chỉ được chốt bảng lương sau khi kết thúc tháng 12/2026"));

        PayrollRecord unchanged = payrollRecordRepository.findById(payrollId).orElseThrow();
        assertThat(unchanged.getStatus()).isEqualTo(PayrollStatus.DRAFT);
        assertThat(unchanged.getFinalizedAt()).isNull();

        // Cross into 2027-01-01 00:00:00 -> finalize succeeds
        clock.setVnDateTime(2027, 1, 1, 0, 0, 0);
        mockMvc.perform(post("/api/payroll/{id}/finalize", payrollId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FINALIZED"))
                .andExpect(jsonPath("$.finalizedAt").isNotEmpty());

        // Second finalize -> 409 Conflict
        mockMvc.perform(post("/api/payroll/{id}/finalize", payrollId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());
    }

    @Test
    void finalizeAlsoBlockedBeforeMonthEndsForResignedEmployee() throws Exception {
        Department dept = departmentRepository.findAll().stream().findFirst().orElseThrow();
        Position pos = positionRepository.findAll().stream().findFirst().orElseThrow();

        Employee resignedEmp = new Employee();
        resignedEmp.setEmployeeCode("RESIGNED_TEST_01");
        resignedEmp.setFullName("Nhân viên đã nghỉ test");
        resignedEmp.setDepartment(dept);
        resignedEmp.setPosition(pos);
        resignedEmp.setHireDate(LocalDate.of(2026, 1, 1));
        resignedEmp.setStatus(EmployeeStatus.RESIGNED);
        resignedEmp.setResignedDate(LocalDate.of(2026, 12, 15));
        resignedEmp.setBaseSalary(BigDecimal.valueOf(12_000_000));
        Employee savedResigned = employeeRepository.save(resignedEmp);
        tempEmployeeIds.add(savedResigned.getId());

        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");

        clock.setVnDateTime(2026, 12, 20, 10, 0, 0);
        MvcResult calcResult = mockMvc.perform(post("/api/payroll/calculate")
                        .param("year", "2026")
                        .param("month", "12")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode records = objectMapper.readTree(calcResult.getResponse().getContentAsString()).get("records");
        Long resignedPayrollId = null;
        for (JsonNode node : records) {
            if ("RESIGNED_TEST_01".equals(node.get("employeeCode").asText())) {
                resignedPayrollId = node.get("id").asLong();
                break;
            }
        }
        assertThat(resignedPayrollId).isNotNull();

        mockMvc.perform(post("/api/payroll/{id}/finalize", resignedPayrollId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Chỉ được chốt bảng lương sau khi kết thúc tháng 12/2026"));

        PayrollRecord unchanged = payrollRecordRepository.findById(resignedPayrollId).orElseThrow();
        assertThat(unchanged.getStatus()).isEqualTo(PayrollStatus.DRAFT);
    }
}
