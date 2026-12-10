package com.company.employeemanagement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFChart;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTBarChart;
import org.openxmlformats.schemas.drawingml.x2006.chart.STBarDir;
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
class DashboardExportIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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

    @Test
    void exportWithoutChartHasSingleEmployeeSheet() throws Exception {
        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");

        MvcResult result = mockMvc.perform(get("/api/employees/export")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();

        byte[] bytes = result.getResponse().getContentAsByteArray();
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            assertEquals(1, workbook.getNumberOfSheets());
            assertEquals("Nhân viên", workbook.getSheetName(0));
        }
    }

    @Test
    void exportFromDashboardIncludesDepartmentStatsSheetAndColumnChart() throws Exception {
        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");

        MvcResult dashboardResult = mockMvc.perform(get("/api/dashboard")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode dashboardJson = objectMapper.readTree(
                dashboardResult.getResponse().getContentAsString(StandardCharsets.UTF_8));
        JsonNode byDepartment = dashboardJson.get("byDepartment");

        MvcResult exportResult = mockMvc.perform(get("/api/employees/export")
                        .param("includeDepartmentChart", "true")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();

        byte[] bytes = exportResult.getResponse().getContentAsByteArray();
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            assertEquals(2, workbook.getNumberOfSheets());
            assertEquals("Nhân viên", workbook.getSheetName(0));
            assertEquals("Thống kê phòng ban", workbook.getSheetName(1));

            XSSFSheet statsSheet = workbook.getSheetAt(1);
            assertEquals("Phòng ban", statsSheet.getRow(2).getCell(0).getStringCellValue());
            assertEquals("Nhân viên đang làm", statsSheet.getRow(2).getCell(1).getStringCellValue());
            assertEquals("Tỷ lệ (%)", statsSheet.getRow(2).getCell(2).getStringCellValue());

            for (int i = 0; i < byDepartment.size(); i++) {
                JsonNode dept = byDepartment.get(i);
                Row row = statsSheet.getRow(3 + i);
                assertEquals(dept.get("departmentName").asText(), row.getCell(0).getStringCellValue());
                assertEquals(dept.get("activeCount").asLong(), (long) row.getCell(1).getNumericCellValue());
            }

            Row totalRow = statsSheet.getRow(3 + byDepartment.size());
            assertEquals("Tổng cộng", totalRow.getCell(0).getStringCellValue());
            assertEquals(dashboardJson.get("totalActive").asLong(), (long) totalRow.getCell(1).getNumericCellValue());

            XSSFDrawing drawing = statsSheet.getDrawingPatriarch();
            List<XSSFChart> charts = drawing.getCharts();
            assertEquals(1, charts.size());

            CTBarChart ctBarChart = charts.get(0).getCTChart().getPlotArea().getBarChartArray(0);
            assertEquals(STBarDir.COL, ctBarChart.getBarDir().getVal());
            assertTrue(ctBarChart.getDLbls().getShowVal().getVal());
        }
    }

    @Test
    void managerDashboardExportScopesChartToOwnDepartmentAndEmployeeForbidden() throws Exception {
        String mgrToken = loginAndGetToken("MGR001", "MGR001");
        String empToken = loginAndGetToken("EMP001", "EMP001");

        MvcResult exportResult = mockMvc.perform(get("/api/employees/export")
                        .param("includeDepartmentChart", "true")
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isOk())
                .andReturn();

        byte[] bytes = exportResult.getResponse().getContentAsByteArray();
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            assertEquals(2, workbook.getNumberOfSheets());
            XSSFSheet statsSheet = workbook.getSheetAt(1);
            assertEquals("Công nghệ thông tin", statsSheet.getRow(3).getCell(0).getStringCellValue());
            assertEquals("Tổng cộng", statsSheet.getRow(4).getCell(0).getStringCellValue());
            assertEquals(1, statsSheet.getDrawingPatriarch().getCharts().size());
        }

        mockMvc.perform(get("/api/employees/export")
                        .param("includeDepartmentChart", "true")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void dashboardReturnsSameCompanyWideStatsForAdminManagerAndEmployee() throws Exception {
        String adminToken = loginAndGetToken("ADMIN001", "ADMIN001");
        String mgrToken = loginAndGetToken("MGR001", "MGR001");
        String empToken = loginAndGetToken("EMP001", "EMP001");

        for (String queryYear : new String[] {"", "2026"}) {
            var adminReq = get("/api/dashboard").header("Authorization", "Bearer " + adminToken);
            var mgrReq = get("/api/dashboard").header("Authorization", "Bearer " + mgrToken);
            var empReq = get("/api/dashboard").header("Authorization", "Bearer " + empToken);
            if (!queryYear.isEmpty()) {
                adminReq = adminReq.param("year", queryYear);
                mgrReq = mgrReq.param("year", queryYear);
                empReq = empReq.param("year", queryYear);
            }

            JsonNode adminJson = objectMapper.readTree(mockMvc.perform(adminReq)
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString(StandardCharsets.UTF_8));
            JsonNode mgrJson = objectMapper.readTree(mockMvc.perform(mgrReq)
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString(StandardCharsets.UTF_8));
            JsonNode empJson = objectMapper.readTree(mockMvc.perform(empReq)
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString(StandardCharsets.UTF_8));

            assertEquals(adminJson, mgrJson);
            assertEquals(adminJson, empJson);
            assertTrue(adminJson.get("byDepartment").size() > 1);
        }
    }
}
