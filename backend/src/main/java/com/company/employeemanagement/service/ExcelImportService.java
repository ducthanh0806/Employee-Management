package com.company.employeemanagement.service;

import com.company.employeemanagement.dto.AttendanceManualRequest;
import com.company.employeemanagement.dto.DepartmentRequest;
import com.company.employeemanagement.dto.EmployeeRequest;
import com.company.employeemanagement.dto.ExcelImportError;
import com.company.employeemanagement.dto.ExcelImportResult;
import com.company.employeemanagement.dto.HolidayRequest;
import com.company.employeemanagement.dto.PayrollUpdateRequest;
import com.company.employeemanagement.dto.PositionRequest;
import com.company.employeemanagement.entity.AttendanceRecord;
import com.company.employeemanagement.entity.AttendanceStatus;
import com.company.employeemanagement.entity.Department;
import com.company.employeemanagement.entity.Employee;
import com.company.employeemanagement.entity.EmployeeStatus;
import com.company.employeemanagement.entity.Gender;
import com.company.employeemanagement.entity.Holiday;
import com.company.employeemanagement.entity.PayrollRecord;
import com.company.employeemanagement.entity.PayrollStatus;
import com.company.employeemanagement.entity.Position;
import com.company.employeemanagement.entity.Role;
import com.company.employeemanagement.exception.BadRequestException;
import com.company.employeemanagement.repository.AttendanceRecordRepository;
import com.company.employeemanagement.repository.DepartmentRepository;
import com.company.employeemanagement.repository.EmployeeRepository;
import com.company.employeemanagement.repository.HolidayRepository;
import com.company.employeemanagement.repository.PayrollRecordRepository;
import com.company.employeemanagement.repository.PositionRepository;
import com.company.employeemanagement.security.CustomUserDetails;
import com.company.employeemanagement.security.SecurityUtils;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ExcelImportService {

    private static final long MAX_FILE_SIZE_BYTES = 10L * 1024 * 1024;
    private static final int MAX_DATA_ROWS = 5000;
    private static final Pattern PHONE_PATTERN = Pattern.compile("^\\+?[0-9]{9,15}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final List<DateTimeFormatter> DATE_FORMATTERS = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("d/M/yyyy"),
            DateTimeFormatter.ofPattern("dd/MM/yyyy"),
            DateTimeFormatter.ofPattern("yyyy/M/d"));
    private static final List<DateTimeFormatter> TIME_FORMATTERS = List.of(
            DateTimeFormatter.ofPattern("H:mm"),
            DateTimeFormatter.ofPattern("HH:mm"),
            DateTimeFormatter.ofPattern("H:mm:ss"),
            DateTimeFormatter.ofPattern("HH:mm:ss"));

    public enum ImportType {
        EMPLOYEES("employees"),
        DEPARTMENTS("departments"),
        POSITIONS("positions"),
        HOLIDAYS("holidays"),
        ATTENDANCE("attendance"),
        PAYROLL("payroll");

        private final String key;

        ImportType(String key) {
            this.key = key;
        }

        public String getKey() {
            return key;
        }

        public static ImportType fromKey(String raw) {
            if (!StringUtils.hasText(raw)) {
                throw new BadRequestException("Loại dữ liệu import không hợp lệ");
            }
            String normalized = raw.trim().toLowerCase(Locale.ROOT);
            for (ImportType type : values()) {
                if (type.key.equals(normalized)) {
                    return type;
                }
            }
            throw new BadRequestException("Loại dữ liệu import không được hỗ trợ: " + raw);
        }
    }

    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final PositionRepository positionRepository;
    private final HolidayRepository holidayRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final PayrollRecordRepository payrollRecordRepository;
    private final EmployeeService employeeService;
    private final DepartmentService departmentService;
    private final PositionService positionService;
    private final HolidayService holidayService;
    private final AttendanceService attendanceService;
    private final PayrollService payrollService;
    private final Clock clock;

    public ExcelImportService(
            EmployeeRepository employeeRepository,
            DepartmentRepository departmentRepository,
            PositionRepository positionRepository,
            HolidayRepository holidayRepository,
            AttendanceRecordRepository attendanceRecordRepository,
            PayrollRecordRepository payrollRecordRepository,
            EmployeeService employeeService,
            DepartmentService departmentService,
            PositionService positionService,
            HolidayService holidayService,
            AttendanceService attendanceService,
            PayrollService payrollService,
            Clock clock) {
        this.employeeRepository = employeeRepository;
        this.departmentRepository = departmentRepository;
        this.positionRepository = positionRepository;
        this.holidayRepository = holidayRepository;
        this.attendanceRecordRepository = attendanceRecordRepository;
        this.payrollRecordRepository = payrollRecordRepository;
        this.employeeService = employeeService;
        this.departmentService = departmentService;
        this.positionService = positionService;
        this.holidayService = holidayService;
        this.attendanceService = attendanceService;
        this.payrollService = payrollService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public byte[] generateTemplate(String rawType) {
        ImportType type = ImportType.fromKey(rawType);
        enforcePermission(type);

        return switch (type) {
            case EMPLOYEES -> buildTemplateWorkbook(
                    "NhanVien",
                    new String[]{
                            "Mã NV*", "Họ và tên*", "Ngày sinh (yyyy-MM-dd)",
                            "Giới tính (MALE/FEMALE/OTHER)", "Số điện thoại", "Email", "Địa chỉ",
                            "Mã phòng ban*", "Mã chức vụ*", "Ngày vào làm* (yyyy-MM-dd)",
                            "Trạng thái (ACTIVE/RESIGNED)", "Lương cơ bản", "Vai trò (EMPLOYEE/MANAGER)"
                    },
                    List.of(
                            new String[]{
                                    "NV201", "Nguyễn Minh Anh", "1996-05-14", "FEMALE", "0901234567",
                                    "nv201@company.com", "Quận 1, TP. Hồ Chí Minh", "IT", "DEV",
                                    "2026-01-15", "ACTIVE", "22000000", "EMPLOYEE"
                            },
                            new String[]{
                                    "NV202", "Trần Quốc Bảo", "1992-11-02", "MALE", "0902345678",
                                    "nv202@company.com", "Quận Cầu Giấy, Hà Nội", "HR", "HR_SPEC",
                                    "2026-02-01", "ACTIVE", "18000000", "EMPLOYEE"
                            }
                    ));
            case DEPARTMENTS -> buildTemplateWorkbook(
                    "PhongBan",
                    new String[]{"Mã phòng ban*", "Tên phòng ban*", "Mô tả"},
                    List.of(
                            new String[]{"QA_DEPT", "Đảm bảo chất lượng", "Phòng kiểm thử và đảm bảo chất lượng"},
                            new String[]{"CSKH", "Chăm sóc khách hàng", "Phòng hỗ trợ và chăm sóc khách hàng"}
                    ));
            case POSITIONS -> buildTemplateWorkbook(
                    "ChucVu",
                    new String[]{"Mã chức vụ*", "Tên chức vụ*", "Mô tả"},
                    List.of(
                            new String[]{"BA", "Chuyên viên phân tích nghiệp vụ", "Phân tích yêu cầu và tài liệu hệ thống"},
                            new String[]{"TECH_LEAD", "Trưởng nhóm kỹ thuật", "Điều phối kỹ thuật dự án"}
                    ));
            case HOLIDAYS -> buildTemplateWorkbook(
                    "NgayLe",
                    new String[]{"Ngày lễ* (yyyy-MM-dd)", "Tên ngày lễ*"},
                    List.of(
                            new String[]{"2026-04-26", "Giỗ Tổ Hùng Vương"},
                            new String[]{"2026-09-03", "Nghỉ Lễ Quốc khánh bổ sung"}
                    ));
            case ATTENDANCE -> buildTemplateWorkbook(
                    "ChamCong",
                    new String[]{"Mã NV*", "Ngày làm việc* (yyyy-MM-dd)", "Giờ vào* (HH:mm)", "Giờ ra (HH:mm)", "Ghi chú"},
                    List.of(
                            new String[]{"EMP001", "2026-12-07", "08:25", "17:35", "Import chấm công"},
                            new String[]{"NV001", "2026-12-07", "08:30", "18:00", "Tăng ca nhẹ"}
                    ));
            case PAYROLL -> buildTemplateWorkbook(
                    "LuongDieuChinh",
                    new String[]{"Mã NV*", "Năm*", "Tháng* (1-12)", "Phụ cấp", "Thưởng", "Khấu trừ"},
                    List.of(
                            new String[]{"EMP001", "2026", "12", "1000000", "2000000", "0"},
                            new String[]{"NV001", "2026", "12", "500000", "1500000", "100000"}
                    ));
        };
    }

    @Transactional
    public ExcelImportResult importFile(String rawType, MultipartFile file) {
        ImportType type = ImportType.fromKey(rawType);
        enforcePermission(type);
        validateUploadedFile(file);

        try (InputStream is = file.getInputStream(); XSSFWorkbook workbook = new XSSFWorkbook(is)) {
            if (workbook.getNumberOfSheets() == 0) {
                throw new BadRequestException("File Excel không có sheet nào");
            }
            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter(Locale.ROOT);

            return switch (type) {
                case EMPLOYEES -> importEmployees(sheet, formatter);
                case DEPARTMENTS -> importDepartments(sheet, formatter);
                case POSITIONS -> importPositions(sheet, formatter);
                case HOLIDAYS -> importHolidays(sheet, formatter);
                case ATTENDANCE -> importAttendance(sheet, formatter);
                case PAYROLL -> importPayroll(sheet, formatter);
            };
        } catch (BadRequestException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new BadRequestException("Không thể đọc file Excel (.xlsx). Vui lòng kiểm tra định dạng file.");
        }
    }

    private void enforcePermission(ImportType type) {
        CustomUserDetails user = SecurityUtils.getCurrentUser();
        if (type == ImportType.ATTENDANCE) {
            if (user.getRole() != Role.ADMIN && user.getRole() != Role.MANAGER) {
                throw new AccessDeniedException("Chỉ Admin hoặc Quản lý mới có quyền import chấm công");
            }
            return;
        }
        if (user.getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Chỉ Admin mới có quyền import dữ liệu này");
        }
    }

    private void validateUploadedFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Vui lòng chọn file Excel (.xlsx) để import");
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new BadRequestException("Kích thước file vượt quá giới hạn 10MB");
        }
        String originalFilename = file.getOriginalFilename();
        if (!StringUtils.hasText(originalFilename)
                || !originalFilename.trim().toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            throw new BadRequestException("Chỉ hỗ trợ file Excel định dạng .xlsx");
        }
    }

    private ExcelImportResult importEmployees(Sheet sheet, DataFormatter formatter) {
        List<Row> rows = collectDataRows(sheet, 13, formatter);
        if (rows.isEmpty()) {
            throw new BadRequestException("File Excel không có dữ liệu nhân viên để import");
        }

        List<ExcelImportError> errors = new ArrayList<>();
        List<EmployeeImportItem> parsedItems = new ArrayList<>();
        Set<String> seenCodes = new HashSet<>();
        Map<String, Integer> seenEmails = new HashMap<>();
        LocalDate today = LocalDate.now(clock);

        for (Row row : rows) {
            int rowNum = row.getRowNum() + 1;
            String code = readString(row, 0, formatter);
            String fullName = readString(row, 1, formatter);
            String identifier = StringUtils.hasText(code) ? code : (StringUtils.hasText(fullName) ? fullName : "—");
            List<String> rowErrors = new ArrayList<>();

            if (!StringUtils.hasText(code)) {
                rowErrors.add("Mã NV không được để trống");
            } else if (code.length() > 50) {
                rowErrors.add("Mã NV tối đa 50 ký tự");
            } else if (!seenCodes.add(code.toLowerCase(Locale.ROOT))) {
                rowErrors.add("Mã NV '" + code + "' bị trùng lặp trong file");
            }

            if (!StringUtils.hasText(fullName)) {
                rowErrors.add("Họ và tên không được để trống");
            } else if (fullName.length() > 150) {
                rowErrors.add("Họ và tên tối đa 150 ký tự");
            }

            LocalDate dob = null;
            try {
                dob = readDate(row, 2, formatter);
                if (dob != null && !dob.isBefore(today)) {
                    rowErrors.add("Ngày sinh phải nhỏ hơn ngày hiện tại");
                }
            } catch (IllegalArgumentException ex) {
                rowErrors.add("Ngày sinh không hợp lệ (" + ex.getMessage() + ")");
            }

            Gender gender = null;
            try {
                gender = parseGender(readString(row, 3, formatter));
            } catch (IllegalArgumentException ex) {
                rowErrors.add(ex.getMessage());
            }

            String phone = readString(row, 4, formatter);
            if (phone != null && !PHONE_PATTERN.matcher(phone).matches()) {
                rowErrors.add("Số điện thoại không đúng định dạng (9-15 chữ số)");
            }

            String email = readString(row, 5, formatter);
            if (email != null) {
                if (email.length() > 150) {
                    rowErrors.add("Email tối đa 150 ký tự");
                } else if (!EMAIL_PATTERN.matcher(email).matches()) {
                    rowErrors.add("Email không đúng định dạng");
                } else {
                    String emailKey = email.toLowerCase(Locale.ROOT);
                    if (seenEmails.containsKey(emailKey)) {
                        rowErrors.add("Email '" + email + "' bị trùng với dòng " + seenEmails.get(emailKey));
                    } else {
                        seenEmails.put(emailKey, rowNum);
                    }
                }
            }

            String address = readString(row, 6, formatter);
            if (address != null && address.length() > 255) {
                rowErrors.add("Địa chỉ tối đa 255 ký tự");
            }

            String deptCode = readString(row, 7, formatter);
            Department dept = null;
            if (!StringUtils.hasText(deptCode)) {
                rowErrors.add("Mã phòng ban không được để trống");
            } else {
                Optional<Department> foundDept = departmentRepository.findByCodeIgnoreCase(deptCode);
                if (foundDept.isEmpty() || !foundDept.get().isActive()) {
                    rowErrors.add("Không tìm thấy phòng ban đang hoạt động với mã '" + deptCode + "'");
                } else {
                    dept = foundDept.get();
                }
            }

            String posCode = readString(row, 8, formatter);
            Position pos = null;
            if (!StringUtils.hasText(posCode)) {
                rowErrors.add("Mã chức vụ không được để trống");
            } else {
                Optional<Position> foundPos = positionRepository.findByCodeIgnoreCase(posCode);
                if (foundPos.isEmpty() || !foundPos.get().isActive()) {
                    rowErrors.add("Không tìm thấy chức vụ đang hoạt động với mã '" + posCode + "'");
                } else {
                    pos = foundPos.get();
                }
            }

            LocalDate hireDate = null;
            try {
                hireDate = readDate(row, 9, formatter);
                if (hireDate == null) {
                    rowErrors.add("Ngày vào làm không được để trống");
                }
            } catch (IllegalArgumentException ex) {
                rowErrors.add("Ngày vào làm không hợp lệ (" + ex.getMessage() + ")");
            }

            EmployeeStatus status = EmployeeStatus.ACTIVE;
            try {
                EmployeeStatus parsedStatus = parseEmployeeStatus(readString(row, 10, formatter));
                if (parsedStatus != null) {
                    status = parsedStatus;
                }
            } catch (IllegalArgumentException ex) {
                rowErrors.add(ex.getMessage());
            }

            BigDecimal baseSalary = null;
            try {
                baseSalary = readBigDecimal(row, 11, formatter);
                if (baseSalary != null && baseSalary.compareTo(BigDecimal.ZERO) < 0) {
                    rowErrors.add("Lương cơ bản phải lớn hơn hoặc bằng 0");
                }
            } catch (IllegalArgumentException ex) {
                rowErrors.add("Lương cơ bản không hợp lệ (" + ex.getMessage() + ")");
            }

            Role role = null;
            try {
                role = parseEmployeeRole(readString(row, 12, formatter));
                if (role == Role.ADMIN) {
                    rowErrors.add("Không thể gán vai trò ADMIN qua import nhân viên");
                }
            } catch (IllegalArgumentException ex) {
                rowErrors.add(ex.getMessage());
            }

            Employee existing = StringUtils.hasText(code)
                    ? employeeRepository.findByEmployeeCodeIgnoreCase(code).orElse(null)
                    : null;

            if (email != null) {
                boolean emailTaken = existing == null
                        ? employeeRepository.existsByEmail(email)
                        : employeeRepository.existsByEmailIgnoreCaseAndIdNot(email, existing.getId());
                if (emailTaken) {
                    rowErrors.add("Email '" + email + "' đã thuộc về nhân viên khác");
                }
            }

            if (!rowErrors.isEmpty()) {
                errors.add(new ExcelImportError(rowNum, identifier, String.join("; ", rowErrors)));
            } else {
                LocalDate resignedDate = (existing != null && status == EmployeeStatus.RESIGNED)
                        ? existing.getResignedDate()
                        : null;
                EmployeeRequest req = new EmployeeRequest(
                        existing != null ? existing.getEmployeeCode() : code,
                        fullName,
                        dob,
                        gender,
                        phone,
                        email,
                        address,
                        dept.getId(),
                        pos.getId(),
                        hireDate,
                        status,
                        role,
                        baseSalary,
                        resignedDate);
                parsedItems.add(new EmployeeImportItem(rowNum, identifier, existing != null ? existing.getId() : null, req));
            }
        }

        if (!errors.isEmpty()) {
            return failureResult(rows.size(), errors);
        }

        int createdCount = 0;
        int updatedCount = 0;
        for (EmployeeImportItem item : parsedItems) {
            try {
                if (item.existingId() != null) {
                    employeeService.update(item.existingId(), item.request());
                    updatedCount++;
                } else {
                    employeeService.create(item.request());
                    createdCount++;
                }
            } catch (RuntimeException ex) {
                errors.add(new ExcelImportError(item.rowNumber(), item.identifier(), extractMessage(ex)));
                markRollback();
                return failureResult(rows.size(), errors);
            }
        }

        return new ExcelImportResult(true, rows.size(), createdCount, updatedCount, 0, List.of());
    }

    private ExcelImportResult importDepartments(Sheet sheet, DataFormatter formatter) {
        List<Row> rows = collectDataRows(sheet, 3, formatter);
        if (rows.isEmpty()) {
            throw new BadRequestException("File Excel không có dữ liệu phòng ban để import");
        }

        List<ExcelImportError> errors = new ArrayList<>();
        List<DepartmentImportItem> parsedItems = new ArrayList<>();
        Set<String> seenCodes = new HashSet<>();
        Map<String, Integer> seenNames = new HashMap<>();

        for (Row row : rows) {
            int rowNum = row.getRowNum() + 1;
            String code = readString(row, 0, formatter);
            String name = readString(row, 1, formatter);
            String description = readString(row, 2, formatter);
            String identifier = StringUtils.hasText(code) ? code : (StringUtils.hasText(name) ? name : "—");
            List<String> rowErrors = new ArrayList<>();

            if (!StringUtils.hasText(code)) {
                rowErrors.add("Mã phòng ban không được để trống");
            } else if (code.length() > 50) {
                rowErrors.add("Mã phòng ban tối đa 50 ký tự");
            } else if (!seenCodes.add(code.toLowerCase(Locale.ROOT))) {
                rowErrors.add("Mã phòng ban '" + code + "' bị trùng lặp trong file");
            }

            if (!StringUtils.hasText(name)) {
                rowErrors.add("Tên phòng ban không được để trống");
            } else if (name.length() > 100) {
                rowErrors.add("Tên phòng ban tối đa 100 ký tự");
            } else {
                String nameKey = name.toLowerCase(Locale.ROOT);
                if (seenNames.containsKey(nameKey)) {
                    rowErrors.add("Tên phòng ban '" + name + "' bị trùng với dòng " + seenNames.get(nameKey));
                } else {
                    seenNames.put(nameKey, rowNum);
                }
            }

            if (description != null && description.length() > 255) {
                rowErrors.add("Mô tả tối đa 255 ký tự");
            }

            Department existing = StringUtils.hasText(code)
                    ? departmentRepository.findByCodeIgnoreCase(code).orElse(null)
                    : null;
            if (StringUtils.hasText(name)) {
                boolean nameTaken = existing == null
                        ? departmentRepository.existsByNameIgnoreCase(name)
                        : departmentRepository.existsByNameIgnoreCaseAndIdNot(name, existing.getId());
                if (nameTaken) {
                    rowErrors.add("Tên phòng ban '" + name + "' đã tồn tại");
                }
            }

            if (!rowErrors.isEmpty()) {
                errors.add(new ExcelImportError(rowNum, identifier, String.join("; ", rowErrors)));
            } else {
                parsedItems.add(new DepartmentImportItem(rowNum, identifier, existing, new DepartmentRequest(code, name, description)));
            }
        }

        if (!errors.isEmpty()) {
            return failureResult(rows.size(), errors);
        }

        int createdCount = 0;
        int updatedCount = 0;
        for (DepartmentImportItem item : parsedItems) {
            try {
                if (item.existing() != null) {
                    Department existing = item.existing();
                    if (!existing.isActive()) {
                        existing.setActive(true);
                        departmentRepository.save(existing);
                    }
                    departmentService.update(existing.getId(), item.request());
                    updatedCount++;
                } else {
                    departmentService.create(item.request());
                    createdCount++;
                }
            } catch (RuntimeException ex) {
                errors.add(new ExcelImportError(item.rowNumber(), item.identifier(), extractMessage(ex)));
                markRollback();
                return failureResult(rows.size(), errors);
            }
        }

        return new ExcelImportResult(true, rows.size(), createdCount, updatedCount, 0, List.of());
    }

    private ExcelImportResult importPositions(Sheet sheet, DataFormatter formatter) {
        List<Row> rows = collectDataRows(sheet, 3, formatter);
        if (rows.isEmpty()) {
            throw new BadRequestException("File Excel không có dữ liệu chức vụ để import");
        }

        List<ExcelImportError> errors = new ArrayList<>();
        List<PositionImportItem> parsedItems = new ArrayList<>();
        Set<String> seenCodes = new HashSet<>();
        Map<String, Integer> seenNames = new HashMap<>();

        for (Row row : rows) {
            int rowNum = row.getRowNum() + 1;
            String code = readString(row, 0, formatter);
            String name = readString(row, 1, formatter);
            String description = readString(row, 2, formatter);
            String identifier = StringUtils.hasText(code) ? code : (StringUtils.hasText(name) ? name : "—");
            List<String> rowErrors = new ArrayList<>();

            if (!StringUtils.hasText(code)) {
                rowErrors.add("Mã chức vụ không được để trống");
            } else if (code.length() > 50) {
                rowErrors.add("Mã chức vụ tối đa 50 ký tự");
            } else if (!seenCodes.add(code.toLowerCase(Locale.ROOT))) {
                rowErrors.add("Mã chức vụ '" + code + "' bị trùng lặp trong file");
            }

            if (!StringUtils.hasText(name)) {
                rowErrors.add("Tên chức vụ không được để trống");
            } else if (name.length() > 100) {
                rowErrors.add("Tên chức vụ tối đa 100 ký tự");
            } else {
                String nameKey = name.toLowerCase(Locale.ROOT);
                if (seenNames.containsKey(nameKey)) {
                    rowErrors.add("Tên chức vụ '" + name + "' bị trùng với dòng " + seenNames.get(nameKey));
                } else {
                    seenNames.put(nameKey, rowNum);
                }
            }

            if (description != null && description.length() > 255) {
                rowErrors.add("Mô tả tối đa 255 ký tự");
            }

            Position existing = StringUtils.hasText(code)
                    ? positionRepository.findByCodeIgnoreCase(code).orElse(null)
                    : null;
            if (StringUtils.hasText(name)) {
                boolean nameTaken = existing == null
                        ? positionRepository.existsByNameIgnoreCase(name)
                        : positionRepository.existsByNameIgnoreCaseAndIdNot(name, existing.getId());
                if (nameTaken) {
                    rowErrors.add("Tên chức vụ '" + name + "' đã tồn tại");
                }
            }

            if (!rowErrors.isEmpty()) {
                errors.add(new ExcelImportError(rowNum, identifier, String.join("; ", rowErrors)));
            } else {
                parsedItems.add(new PositionImportItem(rowNum, identifier, existing, new PositionRequest(code, name, description)));
            }
        }

        if (!errors.isEmpty()) {
            return failureResult(rows.size(), errors);
        }

        int createdCount = 0;
        int updatedCount = 0;
        for (PositionImportItem item : parsedItems) {
            try {
                if (item.existing() != null) {
                    Position existing = item.existing();
                    if (!existing.isActive()) {
                        existing.setActive(true);
                        positionRepository.save(existing);
                    }
                    positionService.update(existing.getId(), item.request());
                    updatedCount++;
                } else {
                    positionService.create(item.request());
                    createdCount++;
                }
            } catch (RuntimeException ex) {
                errors.add(new ExcelImportError(item.rowNumber(), item.identifier(), extractMessage(ex)));
                markRollback();
                return failureResult(rows.size(), errors);
            }
        }

        return new ExcelImportResult(true, rows.size(), createdCount, updatedCount, 0, List.of());
    }

    private ExcelImportResult importHolidays(Sheet sheet, DataFormatter formatter) {
        List<Row> rows = collectDataRows(sheet, 2, formatter);
        if (rows.isEmpty()) {
            throw new BadRequestException("File Excel không có dữ liệu ngày lễ để import");
        }

        List<ExcelImportError> errors = new ArrayList<>();
        List<HolidayImportItem> parsedItems = new ArrayList<>();
        Set<LocalDate> seenDates = new HashSet<>();

        for (Row row : rows) {
            int rowNum = row.getRowNum() + 1;
            LocalDate holidayDate = null;
            List<String> rowErrors = new ArrayList<>();
            try {
                holidayDate = readDate(row, 0, formatter);
                if (holidayDate == null) {
                    rowErrors.add("Ngày lễ không được để trống");
                } else if (!seenDates.add(holidayDate)) {
                    rowErrors.add("Ngày lễ " + holidayDate + " bị trùng lặp trong file");
                }
            } catch (IllegalArgumentException ex) {
                rowErrors.add("Ngày lễ không hợp lệ (" + ex.getMessage() + ")");
            }

            String name = readString(row, 1, formatter);
            if (!StringUtils.hasText(name)) {
                rowErrors.add("Tên ngày lễ không được để trống");
            } else if (name.length() > 150) {
                rowErrors.add("Tên ngày lễ tối đa 150 ký tự");
            }

            String identifier = holidayDate != null ? holidayDate.toString() : (StringUtils.hasText(name) ? name : "—");
            if (!rowErrors.isEmpty()) {
                errors.add(new ExcelImportError(rowNum, identifier, String.join("; ", rowErrors)));
            } else {
                Holiday existing = holidayRepository.findByHolidayDate(holidayDate).orElse(null);
                parsedItems.add(new HolidayImportItem(rowNum, identifier, existing, new HolidayRequest(holidayDate, name)));
            }
        }

        if (!errors.isEmpty()) {
            return failureResult(rows.size(), errors);
        }

        int createdCount = 0;
        int updatedCount = 0;
        for (HolidayImportItem item : parsedItems) {
            try {
                if (item.existing() != null) {
                    Holiday existing = item.existing();
                    existing.setName(item.request().name().trim());
                    holidayRepository.save(existing);
                    updatedCount++;
                } else {
                    holidayService.create(item.request());
                    createdCount++;
                }
            } catch (RuntimeException ex) {
                errors.add(new ExcelImportError(item.rowNumber(), item.identifier(), extractMessage(ex)));
                markRollback();
                return failureResult(rows.size(), errors);
            }
        }

        return new ExcelImportResult(true, rows.size(), createdCount, updatedCount, 0, List.of());
    }

    private ExcelImportResult importAttendance(Sheet sheet, DataFormatter formatter) {
        List<Row> rows = collectDataRows(sheet, 5, formatter);
        if (rows.isEmpty()) {
            throw new BadRequestException("File Excel không có dữ liệu chấm công để import");
        }

        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        LocalDate today = LocalDate.now(clock);
        List<ExcelImportError> errors = new ArrayList<>();
        List<AttendanceImportItem> parsedItems = new ArrayList<>();
        Set<String> seenEmpDateKeys = new HashSet<>();

        for (Row row : rows) {
            int rowNum = row.getRowNum() + 1;
            String empCode = readString(row, 0, formatter);
            List<String> rowErrors = new ArrayList<>();

            Employee emp = null;
            if (!StringUtils.hasText(empCode)) {
                rowErrors.add("Mã NV không được để trống");
            } else {
                Optional<Employee> foundEmp = employeeRepository.findByEmployeeCodeIgnoreCase(empCode);
                if (foundEmp.isEmpty()) {
                    rowErrors.add("Không tìm thấy nhân viên với mã '" + empCode + "'");
                } else {
                    emp = foundEmp.get();
                    if (currentUser.getRole() == Role.MANAGER) {
                        if (!emp.getDepartment().getId().equals(currentUser.getDepartmentId())) {
                            rowErrors.add("Quản lý chỉ được import chấm công cho nhân viên thuộc phòng ban của mình");
                        }
                        Role targetRole = emp.getUser() != null ? emp.getUser().getRole() : Role.EMPLOYEE;
                        if (targetRole != Role.EMPLOYEE) {
                            rowErrors.add("Quản lý chỉ được chỉnh công cho nhân viên (EMPLOYEE)");
                        }
                        if (emp.getStatus() != EmployeeStatus.ACTIVE) {
                            rowErrors.add("Quản lý chỉ được sửa công cho nhân viên đang làm việc");
                        }
                    }
                }
            }

            LocalDate workDate = null;
            try {
                workDate = readDate(row, 1, formatter);
                if (workDate == null) {
                    rowErrors.add("Ngày làm việc không được để trống");
                } else {
                    if (workDate.isAfter(today)) {
                        rowErrors.add("Ngày làm việc không được ở tương lai");
                    }
                    if (emp != null && workDate.isBefore(emp.getHireDate())) {
                        rowErrors.add("Ngày làm việc trước ngày vào làm (" + emp.getHireDate() + ")");
                    }
                }
            } catch (IllegalArgumentException ex) {
                rowErrors.add("Ngày làm việc không hợp lệ (" + ex.getMessage() + ")");
            }

            if (emp != null && workDate != null) {
                String dedupKey = emp.getEmployeeCode().toUpperCase(Locale.ROOT) + "|" + workDate;
                if (!seenEmpDateKeys.add(dedupKey)) {
                    rowErrors.add("Trùng chấm công (" + emp.getEmployeeCode() + ", " + workDate + ") trong file");
                }
            }

            LocalTime checkInTime = null;
            try {
                checkInTime = readTime(row, 2, formatter);
                if (checkInTime == null) {
                    rowErrors.add("Giờ vào không được để trống");
                }
            } catch (IllegalArgumentException ex) {
                rowErrors.add("Giờ vào không hợp lệ (" + ex.getMessage() + ")");
            }

            LocalTime checkOutTime = null;
            try {
                checkOutTime = readTime(row, 3, formatter);
                if (checkInTime != null && checkOutTime != null && checkOutTime.isBefore(checkInTime)) {
                    rowErrors.add("Giờ ra không được nhỏ hơn giờ vào");
                }
            } catch (IllegalArgumentException ex) {
                rowErrors.add("Giờ ra không hợp lệ (" + ex.getMessage() + ")");
            }

            String note = readString(row, 4, formatter);
            if (note != null && note.length() > 255) {
                rowErrors.add("Ghi chú tối đa 255 ký tự");
            }

            boolean isExisting = false;
            if (emp != null && workDate != null) {
                Optional<AttendanceRecord> existingRec = attendanceRecordRepository
                        .findByEmployeeIdAndWorkDate(emp.getId(), workDate);
                if (existingRec.isPresent()) {
                    isExisting = true;
                    if (existingRec.get().getStatus() == AttendanceStatus.ON_LEAVE) {
                        rowErrors.add("Ngày " + workDate + " nhân viên đang ở trạng thái nghỉ phép (ON_LEAVE)");
                    }
                }
            }

            String identifier = (StringUtils.hasText(empCode) ? empCode : "—")
                    + (workDate != null ? " / " + workDate : "");
            if (!rowErrors.isEmpty()) {
                errors.add(new ExcelImportError(rowNum, identifier, String.join("; ", rowErrors)));
            } else {
                parsedItems.add(new AttendanceImportItem(
                        rowNum,
                        identifier,
                        isExisting,
                        new AttendanceManualRequest(emp.getId(), workDate, checkInTime, checkOutTime, null, note)));
            }
        }

        if (!errors.isEmpty()) {
            return failureResult(rows.size(), errors);
        }

        int createdCount = 0;
        int updatedCount = 0;
        for (AttendanceImportItem item : parsedItems) {
            try {
                attendanceService.adjustAttendance(item.request());
                if (item.existing()) {
                    updatedCount++;
                } else {
                    createdCount++;
                }
            } catch (RuntimeException ex) {
                errors.add(new ExcelImportError(item.rowNumber(), item.identifier(), extractMessage(ex)));
                markRollback();
                return failureResult(rows.size(), errors);
            }
        }

        return new ExcelImportResult(true, rows.size(), createdCount, updatedCount, 0, List.of());
    }

    private ExcelImportResult importPayroll(Sheet sheet, DataFormatter formatter) {
        List<Row> rows = collectDataRows(sheet, 6, formatter);
        if (rows.isEmpty()) {
            throw new BadRequestException("File Excel không có dữ liệu điều chỉnh lương để import");
        }

        List<ExcelImportError> errors = new ArrayList<>();
        List<PayrollImportItem> parsedItems = new ArrayList<>();
        Set<String> seenKeys = new HashSet<>();

        for (Row row : rows) {
            int rowNum = row.getRowNum() + 1;
            String empCode = readString(row, 0, formatter);
            List<String> rowErrors = new ArrayList<>();

            Employee emp = null;
            if (!StringUtils.hasText(empCode)) {
                rowErrors.add("Mã NV không được để trống");
            } else {
                Optional<Employee> foundEmp = employeeRepository.findByEmployeeCodeIgnoreCase(empCode);
                if (foundEmp.isEmpty()) {
                    rowErrors.add("Không tìm thấy nhân viên với mã '" + empCode + "'");
                } else {
                    emp = foundEmp.get();
                }
            }

            Integer year = null;
            try {
                year = readInteger(row, 1, formatter);
                if (year == null) {
                    rowErrors.add("Năm không được để trống");
                } else if (year < 2000 || year > 2100) {
                    rowErrors.add("Năm phải từ 2000 đến 2100");
                }
            } catch (IllegalArgumentException ex) {
                rowErrors.add("Năm không hợp lệ (" + ex.getMessage() + ")");
            }

            Integer month = null;
            try {
                month = readInteger(row, 2, formatter);
                if (month == null) {
                    rowErrors.add("Tháng không được để trống");
                } else if (month < 1 || month > 12) {
                    rowErrors.add("Tháng phải từ 1 đến 12");
                }
            } catch (IllegalArgumentException ex) {
                rowErrors.add("Tháng không hợp lệ (" + ex.getMessage() + ")");
            }

            BigDecimal allowance = null;
            try {
                allowance = readBigDecimal(row, 3, formatter);
                if (allowance != null && allowance.compareTo(BigDecimal.ZERO) < 0) {
                    rowErrors.add("Phụ cấp không được âm");
                }
            } catch (IllegalArgumentException ex) {
                rowErrors.add("Phụ cấp không hợp lệ (" + ex.getMessage() + ")");
            }

            BigDecimal bonus = null;
            try {
                bonus = readBigDecimal(row, 4, formatter);
                if (bonus != null && bonus.compareTo(BigDecimal.ZERO) < 0) {
                    rowErrors.add("Thưởng không được âm");
                }
            } catch (IllegalArgumentException ex) {
                rowErrors.add("Thưởng không hợp lệ (" + ex.getMessage() + ")");
            }

            BigDecimal deduction = null;
            try {
                deduction = readBigDecimal(row, 5, formatter);
                if (deduction != null && deduction.compareTo(BigDecimal.ZERO) < 0) {
                    rowErrors.add("Khấu trừ không được âm");
                }
            } catch (IllegalArgumentException ex) {
                rowErrors.add("Khấu trừ không hợp lệ (" + ex.getMessage() + ")");
            }

            if (emp != null && year != null && month != null) {
                String key = emp.getEmployeeCode().toUpperCase(Locale.ROOT) + "|" + year + "|" + month;
                if (!seenKeys.add(key)) {
                    rowErrors.add("Trùng bảng lương (" + emp.getEmployeeCode() + ", " + month + "/" + year + ") trong file");
                }
            }

            PayrollRecord record = null;
            if (emp != null && year != null && month != null) {
                Optional<PayrollRecord> found = payrollRecordRepository.findByEmployeeIdAndYearAndMonth(emp.getId(), year, month);
                if (found.isEmpty()) {
                    rowErrors.add("Chưa có bảng lương tháng " + month + "/" + year + " (hãy tính lương trước)");
                } else {
                    record = found.get();
                    if (record.getStatus() == PayrollStatus.FINALIZED) {
                        rowErrors.add("Bảng lương tháng " + month + "/" + year + " đã được chốt (FINALIZED), không thể sửa");
                    } else {
                        BigDecimal nextAllowance = allowance != null ? allowance.setScale(0, RoundingMode.HALF_UP) : record.getAllowance();
                        BigDecimal nextBonus = bonus != null ? bonus.setScale(0, RoundingMode.HALF_UP) : record.getBonus();
                        BigDecimal nextDeduction = deduction != null ? deduction.setScale(0, RoundingMode.HALF_UP) : record.getDeduction();
                        BigDecimal overtimePay = record.getOvertimePay() != null ? record.getOvertimePay() : BigDecimal.ZERO;
                        BigDecimal netPay = record.getGrossPay()
                                .add(overtimePay)
                                .add(nextAllowance)
                                .add(nextBonus)
                                .subtract(nextDeduction);
                        if (netPay.compareTo(BigDecimal.ZERO) < 0) {
                            rowErrors.add("Khấu trừ vượt quá tổng thu nhập (lương thực nhận bị âm)");
                        }
                    }
                }
            }

            String identifier = (StringUtils.hasText(empCode) ? empCode : "—")
                    + (month != null && year != null ? " (" + month + "/" + year + ")" : "");
            if (!rowErrors.isEmpty()) {
                errors.add(new ExcelImportError(rowNum, identifier, String.join("; ", rowErrors)));
            } else {
                parsedItems.add(new PayrollImportItem(
                        rowNum,
                        identifier,
                        record.getId(),
                        new PayrollUpdateRequest(allowance, bonus, deduction)));
            }
        }

        if (!errors.isEmpty()) {
            return failureResult(rows.size(), errors);
        }

        int updatedCount = 0;
        for (PayrollImportItem item : parsedItems) {
            try {
                payrollService.update(item.payrollId(), item.request());
                updatedCount++;
            } catch (RuntimeException ex) {
                errors.add(new ExcelImportError(item.rowNumber(), item.identifier(), extractMessage(ex)));
                markRollback();
                return failureResult(rows.size(), errors);
            }
        }

        return new ExcelImportResult(true, rows.size(), 0, updatedCount, 0, List.of());
    }

    private List<Row> collectDataRows(Sheet sheet, int columnCount, DataFormatter formatter) {
        List<Row> result = new ArrayList<>();
        int lastRow = sheet.getLastRowNum();
        for (int r = 1; r <= lastRow; r++) {
            Row row = sheet.getRow(r);
            if (row == null || isRowBlank(row, columnCount, formatter)) {
                continue;
            }
            result.add(row);
            if (result.size() > MAX_DATA_ROWS) {
                throw new BadRequestException("Số dòng dữ liệu vượt quá giới hạn " + MAX_DATA_ROWS + " dòng mỗi lần import");
            }
        }
        return result;
    }

    private boolean isRowBlank(Row row, int columnCount, DataFormatter formatter) {
        for (int c = 0; c < columnCount; c++) {
            if (StringUtils.hasText(readString(row, c, formatter))) {
                return false;
            }
        }
        return true;
    }

    private String readString(Row row, int col, DataFormatter formatter) {
        Cell cell = row.getCell(col);
        if (cell == null || cell.getCellType() == CellType.BLANK) {
            return null;
        }
        String raw = formatter.formatCellValue(cell);
        return StringUtils.hasText(raw) ? raw.trim() : null;
    }

    private LocalDate readDate(Row row, int col, DataFormatter formatter) {
        Cell cell = row.getCell(col);
        if (cell == null || cell.getCellType() == CellType.BLANK) {
            return null;
        }
        if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            return cell.getLocalDateTimeCellValue().toLocalDate();
        }
        String raw = readString(row, col, formatter);
        if (raw == null) {
            return null;
        }
        for (DateTimeFormatter fmt : DATE_FORMATTERS) {
            try {
                return LocalDate.parse(raw, fmt);
            } catch (DateTimeParseException ignored) {
                // try next formatter
            }
        }
        throw new IllegalArgumentException("'" + raw + "' không đúng định dạng yyyy-MM-dd hoặc dd/MM/yyyy");
    }

    private LocalTime readTime(Row row, int col, DataFormatter formatter) {
        Cell cell = row.getCell(col);
        if (cell == null || cell.getCellType() == CellType.BLANK) {
            return null;
        }
        if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            return cell.getLocalDateTimeCellValue().toLocalTime();
        }
        String raw = readString(row, col, formatter);
        if (raw == null) {
            return null;
        }
        for (DateTimeFormatter fmt : TIME_FORMATTERS) {
            try {
                return LocalTime.parse(raw, fmt);
            } catch (DateTimeParseException ignored) {
                // try next formatter
            }
        }
        throw new IllegalArgumentException("'" + raw + "' không đúng định dạng HH:mm");
    }

    private BigDecimal readBigDecimal(Row row, int col, DataFormatter formatter) {
        Cell cell = row.getCell(col);
        if (cell == null || cell.getCellType() == CellType.BLANK) {
            return null;
        }
        if (cell.getCellType() == CellType.NUMERIC && !DateUtil.isCellDateFormatted(cell)) {
            return BigDecimal.valueOf(cell.getNumericCellValue()).setScale(0, RoundingMode.HALF_UP);
        }
        String raw = readString(row, col, formatter);
        if (raw == null) {
            return null;
        }
        String normalized = raw.replace(",", "").replace(" ", "");
        try {
            return new BigDecimal(normalized).setScale(0, RoundingMode.HALF_UP);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("'" + raw + "' không phải số hợp lệ");
        }
    }

    private Integer readInteger(Row row, int col, DataFormatter formatter) {
        Cell cell = row.getCell(col);
        if (cell == null || cell.getCellType() == CellType.BLANK) {
            return null;
        }
        if (cell.getCellType() == CellType.NUMERIC && !DateUtil.isCellDateFormatted(cell)) {
            double val = cell.getNumericCellValue();
            if (val != Math.rint(val)) {
                throw new IllegalArgumentException("'" + val + "' không phải số nguyên");
            }
            return (int) val;
        }
        String raw = readString(row, col, formatter);
        if (raw == null) {
            return null;
        }
        try {
            return Integer.parseInt(raw.replace(",", "").trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("'" + raw + "' không phải số nguyên");
        }
    }

    private Gender parseGender(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "MALE", "NAM" -> Gender.MALE;
            case "FEMALE", "NỮ", "NU" -> Gender.FEMALE;
            case "OTHER", "KHÁC", "KHAC" -> Gender.OTHER;
            default -> throw new IllegalArgumentException("Giới tính phải là MALE, FEMALE hoặc OTHER");
        };
    }

    private EmployeeStatus parseEmployeeStatus(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "ACTIVE", "ĐANG LÀM", "DANG LAM" -> EmployeeStatus.ACTIVE;
            case "RESIGNED", "NGHỈ VIỆC", "NGHI VIEC" -> EmployeeStatus.RESIGNED;
            default -> throw new IllegalArgumentException("Trạng thái phải là ACTIVE hoặc RESIGNED");
        };
    }

    private Role parseEmployeeRole(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "EMPLOYEE", "NHÂN VIÊN", "NHAN VIEN" -> Role.EMPLOYEE;
            case "MANAGER", "QUẢN LÝ", "QUAN LY" -> Role.MANAGER;
            case "ADMIN" -> Role.ADMIN;
            default -> throw new IllegalArgumentException("Vai trò phải là EMPLOYEE hoặc MANAGER");
        };
    }

    private byte[] buildTemplateWorkbook(String sheetName, String[] headers, List<String[]> sampleRows) {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet(sheetName);
            CellStyle headerStyle = createHeaderStyle(workbook);
            CellStyle textStyle = createBodyStyle(workbook);
            textStyle.setDataFormat(workbook.createDataFormat().getFormat("@"));

            Row headerRow = sheet.createRow(0);
            for (int c = 0; c < headers.length; c++) {
                Cell cell = headerRow.createCell(c);
                cell.setCellValue(headers[c]);
                cell.setCellStyle(headerStyle);
            }

            int r = 1;
            for (String[] rowValues : sampleRows) {
                Row row = sheet.createRow(r++);
                for (int c = 0; c < headers.length; c++) {
                    Cell cell = row.createCell(c);
                    String val = c < rowValues.length && rowValues[c] != null ? rowValues[c] : "";
                    cell.setCellValue(val);
                    cell.setCellStyle(textStyle);
                }
            }

            for (int c = 0; c < headers.length; c++) {
                sheet.autoSizeColumn(c);
                int width = Math.min(Math.max(sheet.getColumnWidth(c) + 1024, 3800), 12000);
                sheet.setColumnWidth(c, width);
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Không thể tạo file Excel mẫu", ex);
        }
    }

    private CellStyle createHeaderStyle(XSSFWorkbook workbook) {
        Font font = workbook.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        CellStyle style = workbook.createCellStyle();
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.ROYAL_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(HorizontalAlignment.LEFT);
        setThinBorders(style);
        return style;
    }

    private CellStyle createBodyStyle(XSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        setThinBorders(style);
        return style;
    }

    private void setThinBorders(CellStyle style) {
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
    }

    private ExcelImportResult failureResult(int totalRows, List<ExcelImportError> errors) {
        return new ExcelImportResult(false, totalRows, 0, 0, errors.size(), errors);
    }

    private void markRollback() {
        TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
    }

    private String extractMessage(RuntimeException ex) {
        return StringUtils.hasText(ex.getMessage()) ? ex.getMessage() : "Lỗi dữ liệu không hợp lệ";
    }

    private record EmployeeImportItem(int rowNumber, String identifier, Long existingId, EmployeeRequest request) {}

    private record DepartmentImportItem(int rowNumber, String identifier, Department existing, DepartmentRequest request) {}

    private record PositionImportItem(int rowNumber, String identifier, Position existing, PositionRequest request) {}

    private record HolidayImportItem(int rowNumber, String identifier, Holiday existing, HolidayRequest request) {}

    private record AttendanceImportItem(int rowNumber, String identifier, boolean existing, AttendanceManualRequest request) {}

    private record PayrollImportItem(int rowNumber, String identifier, Long payrollId, PayrollUpdateRequest request) {}
}
