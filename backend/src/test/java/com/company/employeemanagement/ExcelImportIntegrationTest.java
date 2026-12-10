package com.company.employeemanagement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.employeemanagement.repository.DepartmentRepository;
import com.company.employeemanagement.repository.EmployeeRepository;
import com.company.employeemanagement.repository.HolidayRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ExcelImportIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private HolidayRepository holidayRepository;

    private String loginAndGetToken(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return root.get("token").asText();
    }

    private byte[] buildXlsx(String sheetName, String[] headers, List<String[]> rows) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet(sheetName);
            Row headerRow = sheet.createRow(0);
            for (int c = 0; c < headers.length; c++) {
                headerRow.createCell(c).setCellValue(headers[c]);
            }
            for (int r = 0; r < rows.size(); r++) {
                Row row = sheet.createRow(r + 1);
                String[] vals = rows.get(r);
                for (int c = 0; c < vals.length; c++) {
                    if (vals[c] != null) {
                        row.createCell(c).setCellValue(vals[c]);
                    }
                }
            }
            workbook.write(out);
            return out.toByteArray();
        }
    }

    @Test
    void adminCanDownloadTemplatesForAllGroups() throws Exception {
        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");
        for (String type : List.of("employees", "departments", "positions", "holidays", "attendance", "payroll")) {
            MvcResult res = mockMvc.perform(get("/api/import/" + type + "/template")
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andReturn();
            byte[] bytes = res.getResponse().getContentAsByteArray();
            try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
                assertTrue(wb.getNumberOfSheets() >= 1);
                assertTrue(wb.getSheetAt(0).getLastRowNum() >= 1);
            }
        }
    }

    @Test
    void upsertDepartmentsUpdatesDuplicateAndCreatesNew() throws Exception {
        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");
        byte[] xlsx = buildXlsx(
                "PhongBan",
                new String[]{"Mã", "Tên", "Mô tả"},
                List.of(
                        new String[]{"IT", "Công nghệ thông tin", "Cập nhật từ Excel"},
                        new String[]{"IMP_DEPT", "Phòng Import Test", "Mô tả mới"}
                ));

        MockMultipartFile file = new MockMultipartFile(
                "file", "departments.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", xlsx);

        MvcResult res = mockMvc.perform(multipart("/api/import/departments")
                        .file(file)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertTrue(json.get("success").asBoolean());
        assertEquals(2, json.get("totalRows").asInt());
        assertEquals(1, json.get("createdCount").asInt());
        assertEquals(1, json.get("updatedCount").asInt());
        assertEquals(0, json.get("errorCount").asInt());

        assertEquals("Cập nhật từ Excel", departmentRepository.findByCodeIgnoreCase("IT").orElseThrow().getDescription());
        assertTrue(departmentRepository.findByCodeIgnoreCase("IMP_DEPT").isPresent());
    }

    @Test
    void importRollsBackAllRowsWhenAnyRowFailsValidation() throws Exception {
        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");
        LocalDate validDate = LocalDate.of(2028, 8, 15);
        assertFalse(holidayRepository.existsByHolidayDate(validDate));

        byte[] xlsx = buildXlsx(
                "NgayLe",
                new String[]{"Ngày lễ", "Tên ngày lễ"},
                List.of(
                        new String[]{"2028-08-15", "Ngày hợp lệ bị hủy rollback"},
                        new String[]{"not-a-date", "Dòng lỗi định dạng"}
                ));

        MockMultipartFile file = new MockMultipartFile(
                "file", "holidays.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", xlsx);

        MvcResult res = mockMvc.perform(multipart("/api/import/holidays")
                        .file(file)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertFalse(json.get("success").asBoolean());
        assertEquals(2, json.get("totalRows").asInt());
        assertEquals(0, json.get("createdCount").asInt());
        assertEquals(1, json.get("errorCount").asInt());
        assertEquals(3, json.get("errors").get(0).get("rowNumber").asInt());
        assertFalse(holidayRepository.existsByHolidayDate(validDate));
    }

    @Test
    void employeeImportCreatesAndUpdatesByEmployeeCode() throws Exception {
        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");
        byte[] xlsx = buildXlsx(
                "NhanVien",
                new String[]{"Mã", "Tên", "DOB", "Gender", "Phone", "Email", "Addr", "Dept", "Pos", "Hire", "Status", "Salary", "Role"},
                List.<String[]>of(
                        new String[]{"IMP001", "Nhân viên Import", "1995-03-10", "FEMALE", "0912345678", "imp001@company.com", "Hà Nội", "IT", "DEV", "2026-01-05", "ACTIVE", "18000000", "EMPLOYEE"}
                ));

        MockMultipartFile file = new MockMultipartFile(
                "file", "employees.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", xlsx);

        MvcResult createRes = mockMvc.perform(multipart("/api/import/employees")
                        .file(file)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode createJson = objectMapper.readTree(createRes.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertTrue(createJson.get("success").asBoolean());
        assertEquals(1, createJson.get("createdCount").asInt());
        assertTrue(employeeRepository.findByEmployeeCodeIgnoreCase("IMP001").isPresent());

        byte[] updateXlsx = buildXlsx(
                "NhanVien",
                new String[]{"Mã", "Tên", "DOB", "Gender", "Phone", "Email", "Addr", "Dept", "Pos", "Hire", "Status", "Salary", "Role"},
                List.<String[]>of(
                        new String[]{"IMP001", "Nhân viên Import Đã Sửa", "1995-03-10", "FEMALE", "0912345678", "imp001@company.com", "TP HCM", "IT", "DEV", "2026-01-05", "ACTIVE", "21000000", "EMPLOYEE"}
                ));
        MockMultipartFile updateFile = new MockMultipartFile(
                "file", "employees-update.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", updateXlsx);

        MvcResult updateRes = mockMvc.perform(multipart("/api/import/employees")
                        .file(updateFile)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode updateJson = objectMapper.readTree(updateRes.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertTrue(updateJson.get("success").asBoolean());
        assertEquals(0, updateJson.get("createdCount").asInt());
        assertEquals(1, updateJson.get("updatedCount").asInt());
        assertEquals("Nhân viên Import Đã Sửa", employeeRepository.findByEmployeeCodeIgnoreCase("IMP001").orElseThrow().getFullName());
    }

    @Test
    void managerCannotImportEmployeesOrPayroll() throws Exception {
        String mgrToken = loginAndGetToken("MGR001", "MGR001");
        MockMultipartFile file = new MockMultipartFile(
                "file", "test.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                buildXlsx("S", new String[]{"A"}, List.<String[]>of(new String[]{"B"})));

        mockMvc.perform(multipart("/api/import/employees")
                        .file(file)
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(multipart("/api/import/payroll")
                        .file(file)
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isForbidden());
    }
}
