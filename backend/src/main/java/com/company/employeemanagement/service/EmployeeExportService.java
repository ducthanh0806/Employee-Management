package com.company.employeemanagement.service;

import com.company.employeemanagement.dto.DepartmentHeadcountResponse;
import com.company.employeemanagement.entity.Employee;
import com.company.employeemanagement.entity.EmployeeStatus;
import com.company.employeemanagement.entity.Gender;
import com.company.employeemanagement.entity.Role;
import com.company.employeemanagement.repository.EmployeeRepository;
import com.company.employeemanagement.security.CustomUserDetails;
import com.company.employeemanagement.security.SecurityUtils;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xddf.usermodel.XDDFColor;
import org.apache.poi.xddf.usermodel.XDDFShapeProperties;
import org.apache.poi.xddf.usermodel.XDDFSolidFillProperties;
import org.apache.poi.xddf.usermodel.chart.AxisCrossBetween;
import org.apache.poi.xddf.usermodel.chart.AxisCrosses;
import org.apache.poi.xddf.usermodel.chart.AxisPosition;
import org.apache.poi.xddf.usermodel.chart.BarDirection;
import org.apache.poi.xddf.usermodel.chart.ChartTypes;
import org.apache.poi.xddf.usermodel.chart.XDDFBarChartData;
import org.apache.poi.xddf.usermodel.chart.XDDFCategoryAxis;
import org.apache.poi.xddf.usermodel.chart.XDDFDataSource;
import org.apache.poi.xddf.usermodel.chart.XDDFDataSourcesFactory;
import org.apache.poi.xddf.usermodel.chart.XDDFNumericalDataSource;
import org.apache.poi.xddf.usermodel.chart.XDDFValueAxis;
import org.apache.poi.xssf.usermodel.XSSFChart;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTBarChart;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTDLbls;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@Transactional(readOnly = true)
public class EmployeeExportService {

    private static final String[] HEADERS = {
            "Mã NV",
            "Họ tên",
            "Ngày sinh",
            "Giới tính",
            "SĐT",
            "Email",
            "Địa chỉ",
            "Phòng ban",
            "Chức vụ",
            "Ngày vào làm",
            "Trạng thái",
            "Ngày nghỉ việc"
    };

    private static final int[] COLUMN_WIDTHS = {
            14, 26, 14, 12, 16, 28, 32, 24, 22, 14, 14, 14
    };

    private final EmployeeRepository employeeRepository;
    private final DashboardService dashboardService;
    private final Clock clock;

    public EmployeeExportService(
            EmployeeRepository employeeRepository,
            DashboardService dashboardService,
            Clock clock) {
        this.employeeRepository = employeeRepository;
        this.dashboardService = dashboardService;
        this.clock = clock;
    }

    public ExportFileResult exportExcel(String keyword, Long departmentId, EmployeeStatus status) {
        return exportExcel(keyword, departmentId, null, status, false);
    }

    public ExportFileResult exportExcel(
            String keyword, Long departmentId, EmployeeStatus status, boolean includeDepartmentChart) {
        return exportExcel(keyword, departmentId, null, status, includeDepartmentChart);
    }

    public ExportFileResult exportExcel(
            String keyword,
            Long departmentId,
            Long positionId,
            EmployeeStatus status,
            boolean includeDepartmentChart) {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        Long effectiveDepartmentId = departmentId;

        if (currentUser.getRole() == Role.EMPLOYEE) {
            throw new AccessDeniedException("Nhân viên chỉ được xem thông tin của chính mình");
        }
        if (currentUser.getRole() == Role.MANAGER) {
            if (departmentId != null && !departmentId.equals(currentUser.getDepartmentId())) {
                throw new AccessDeniedException("Quản lý chỉ được xem nhân viên thuộc phòng ban của mình");
            }
            effectiveDepartmentId = currentUser.getDepartmentId();
        }

        String normalizedKeyword = StringUtils.hasText(keyword) ? keyword.trim() : null;
        List<Employee> employees = employeeRepository.searchForExport(
                normalizedKeyword, effectiveDepartmentId, positionId, status);
        List<DepartmentHeadcountResponse> departmentStats = includeDepartmentChart
                ? dashboardService.getActiveHeadcountByDepartment()
                : null;

        byte[] content = buildWorkbookBytes(employees, departmentStats);
        String filename = "employees-" + LocalDate.now(clock).format(DateTimeFormatter.BASIC_ISO_DATE) + ".xlsx";
        return new ExportFileResult(filename, content);
    }

    private byte[] buildWorkbookBytes(
            List<Employee> employees, List<DepartmentHeadcountResponse> departmentStats) {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Nhân viên");

            CellStyle headerStyle = createHeaderStyle(workbook);
            CellStyle bodyStyle = createBodyStyle(workbook);

            Row headerRow = sheet.createRow(0);
            for (int col = 0; col < HEADERS.length; col++) {
                Cell cell = headerRow.createCell(col);
                cell.setCellValue(HEADERS[col]);
                cell.setCellStyle(headerStyle);
                sheet.setColumnWidth(col, COLUMN_WIDTHS[col] * 256);
            }

            int rowIndex = 1;
            for (Employee emp : employees) {
                Row row = sheet.createRow(rowIndex++);
                String[] values = {
                        emp.getEmployeeCode(),
                        emp.getFullName(),
                        emp.getDateOfBirth() != null ? emp.getDateOfBirth().toString() : "",
                        formatGender(emp.getGender()),
                        emp.getPhone(),
                        emp.getEmail(),
                        emp.getAddress(),
                        emp.getDepartment() != null ? emp.getDepartment().getName() : "",
                        emp.getPosition() != null ? emp.getPosition().getName() : "",
                        emp.getHireDate() != null ? emp.getHireDate().toString() : "",
                        formatStatus(emp.getStatus()),
                        emp.getResignedDate() != null ? emp.getResignedDate().toString() : ""
                };

                for (int col = 0; col < values.length; col++) {
                    Cell cell = row.createCell(col);
                    cell.setCellValue(sanitizeCellValue(values[col]));
                    cell.setCellStyle(bodyStyle);
                }
            }

            if (departmentStats != null) {
                addDepartmentStatsSheet(workbook, departmentStats, headerStyle, bodyStyle);
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Không thể tạo file Excel", ex);
        }
    }

    private void addDepartmentStatsSheet(
            XSSFWorkbook workbook,
            List<DepartmentHeadcountResponse> departmentStats,
            CellStyle headerStyle,
            CellStyle bodyStyle) {
        XSSFSheet statsSheet = workbook.createSheet("Thống kê phòng ban");
        statsSheet.setColumnWidth(0, 28 * 256);
        statsSheet.setColumnWidth(1, 22 * 256);
        statsSheet.setColumnWidth(2, 14 * 256);

        DataFormat dataFormat = workbook.createDataFormat();

        Font titleFont = workbook.createFont();
        titleFont.setBold(true);
        titleFont.setFontHeightInPoints((short) 13);
        CellStyle titleStyle = workbook.createCellStyle();
        titleStyle.setFont(titleFont);

        CellStyle intStyle = workbook.createCellStyle();
        intStyle.setDataFormat(dataFormat.getFormat("#,##0"));
        applyThinBorders(intStyle);

        CellStyle percentStyle = workbook.createCellStyle();
        percentStyle.setDataFormat(dataFormat.getFormat("0.0%"));
        applyThinBorders(percentStyle);

        Font boldFont = workbook.createFont();
        boldFont.setBold(true);

        CellStyle totalLabelStyle = workbook.createCellStyle();
        totalLabelStyle.setFont(boldFont);
        applyThinBorders(totalLabelStyle);

        CellStyle totalIntStyle = workbook.createCellStyle();
        totalIntStyle.setFont(boldFont);
        totalIntStyle.setDataFormat(dataFormat.getFormat("#,##0"));
        applyThinBorders(totalIntStyle);

        CellStyle totalPercentStyle = workbook.createCellStyle();
        totalPercentStyle.setFont(boldFont);
        totalPercentStyle.setDataFormat(dataFormat.getFormat("0.0%"));
        applyThinBorders(totalPercentStyle);

        Row titleRow = statsSheet.createRow(0);
        Cell titleCell = titleRow.createCell(0);
        titleCell.setCellValue("Thống kê nhân sự đang làm theo phòng ban");
        titleCell.setCellStyle(titleStyle);

        Row headerRow = statsSheet.createRow(2);
        String[] statsHeaders = {"Phòng ban", "Nhân viên đang làm", "Tỷ lệ (%)"};
        for (int col = 0; col < statsHeaders.length; col++) {
            Cell cell = headerRow.createCell(col);
            cell.setCellValue(statsHeaders[col]);
            cell.setCellStyle(headerStyle);
        }

        int firstDataRow = 3;
        int rowIdx = firstDataRow;
        long totalActive = 0;
        for (DepartmentHeadcountResponse item : departmentStats) {
            Row row = statsSheet.createRow(rowIdx++);
            Cell nameCell = row.createCell(0);
            nameCell.setCellValue(sanitizeCellValue(item.departmentName()));
            nameCell.setCellStyle(bodyStyle);

            Cell countCell = row.createCell(1);
            countCell.setCellValue(item.activeCount());
            countCell.setCellStyle(intStyle);

            Cell pctCell = row.createCell(2);
            pctCell.setCellValue(item.percent() / 100.0);
            pctCell.setCellStyle(percentStyle);

            totalActive += item.activeCount();
        }

        Row totalRow = statsSheet.createRow(rowIdx);
        Cell totalLabelCell = totalRow.createCell(0);
        totalLabelCell.setCellValue("Tổng cộng");
        totalLabelCell.setCellStyle(totalLabelStyle);

        Cell totalCountCell = totalRow.createCell(1);
        totalCountCell.setCellValue(totalActive);
        totalCountCell.setCellStyle(totalIntStyle);

        Cell totalPctCell = totalRow.createCell(2);
        totalPctCell.setCellValue(totalActive > 0 ? 1.0 : 0.0);
        totalPctCell.setCellStyle(totalPercentStyle);

        if (!departmentStats.isEmpty()) {
            int lastDataRow = firstDataRow + departmentStats.size() - 1;
            XSSFDrawing drawing = statsSheet.createDrawingPatriarch();
            XSSFClientAnchor anchor = drawing.createAnchor(0, 0, 0, 0, 4, 2, 14, 20);
            XSSFChart chart = drawing.createChart(anchor);
            chart.setTitleText("Nhân sự đang làm theo phòng ban");
            chart.setTitleOverlay(false);

            XDDFCategoryAxis bottomAxis = chart.createCategoryAxis(AxisPosition.BOTTOM);
            bottomAxis.setTitle("Phòng ban");
            bottomAxis.setCrosses(AxisCrosses.AUTO_ZERO);

            XDDFValueAxis leftAxis = chart.createValueAxis(AxisPosition.LEFT);
            leftAxis.setTitle("Số nhân viên");
            leftAxis.setCrosses(AxisCrosses.AUTO_ZERO);
            leftAxis.setCrossBetween(AxisCrossBetween.BETWEEN);
            leftAxis.setMinimum(0.0);
            leftAxis.setNumberFormat("#,##0");

            XDDFDataSource<String> categories = XDDFDataSourcesFactory.fromStringCellRange(
                    statsSheet, new CellRangeAddress(firstDataRow, lastDataRow, 0, 0));
            XDDFNumericalDataSource<Double> values = XDDFDataSourcesFactory.fromNumericCellRange(
                    statsSheet, new CellRangeAddress(firstDataRow, lastDataRow, 1, 1));

            XDDFBarChartData barData = (XDDFBarChartData) chart.createData(ChartTypes.BAR, bottomAxis, leftAxis);
            barData.setBarDirection(BarDirection.COL);
            barData.setVaryColors(false);

            XDDFBarChartData.Series series = (XDDFBarChartData.Series) barData.addSeries(categories, values);
            series.setTitle("Nhân viên đang làm", null);
            XDDFSolidFillProperties fill = new XDDFSolidFillProperties(
                    XDDFColor.from(new byte[]{(byte) 0x25, (byte) 0x63, (byte) 0xEB}));
            XDDFShapeProperties shapeProps = new XDDFShapeProperties();
            shapeProps.setFillProperties(fill);
            series.setShapeProperties(shapeProps);

            chart.plot(barData);

            CTBarChart ctBarChart = chart.getCTChart().getPlotArea().getBarChartArray(0);
            CTDLbls dLbls = ctBarChart.isSetDLbls() ? ctBarChart.getDLbls() : ctBarChart.addNewDLbls();
            dLbls.addNewShowVal().setVal(true);
            dLbls.addNewShowCatName().setVal(false);
            dLbls.addNewShowSerName().setVal(false);
            dLbls.addNewShowLegendKey().setVal(false);
            dLbls.addNewShowPercent().setVal(false);
        }
    }

    private CellStyle createHeaderStyle(Workbook workbook) {
        Font font = workbook.createFont();
        font.setBold(true);

        CellStyle style = workbook.createCellStyle();
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        applyThinBorders(style);
        return style;
    }

    private CellStyle createBodyStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();
        applyThinBorders(style);
        return style;
    }

    private void applyThinBorders(CellStyle style) {
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
    }

    private String formatGender(Gender gender) {
        if (gender == null) {
            return "";
        }
        return switch (gender) {
            case MALE -> "Nam";
            case FEMALE -> "Nữ";
            case OTHER -> "Khác";
        };
    }

    private String formatStatus(EmployeeStatus status) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case ACTIVE -> "Đang làm";
            case RESIGNED -> "Nghỉ việc";
        };
    }

    private String sanitizeCellValue(String raw) {
        if (raw == null) {
            return "";
        }
        if (!raw.isEmpty()) {
            char first = raw.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@'
                    || first == '\t' || first == '\r') {
                return "'" + raw;
            }
        }
        return raw;
    }

    public record ExportFileResult(String filename, byte[] content) {
    }
}
