package com.company.employeemanagement.service;

import com.company.employeemanagement.config.AttendanceConfig.AttendanceProperties;
import com.company.employeemanagement.dto.AttendanceCalendarNoteRequest;
import com.company.employeemanagement.dto.AttendanceCalendarNoteResponse;
import com.company.employeemanagement.dto.AttendanceDayDetailResponse;
import com.company.employeemanagement.dto.AttendanceManualRequest;
import com.company.employeemanagement.dto.AttendanceMonthlySummaryResponse;
import com.company.employeemanagement.dto.AttendanceNoteRequest;
import com.company.employeemanagement.dto.AttendanceRecordResponse;
import com.company.employeemanagement.dto.AttendanceTodayResponse;
import com.company.employeemanagement.dto.EmployeeAttendanceOverviewResponse;
import com.company.employeemanagement.dto.EmployeeMonthlyAttendanceResponse;
import com.company.employeemanagement.entity.AppUser;
import com.company.employeemanagement.entity.AttendancePersonalNote;
import com.company.employeemanagement.entity.AttendanceRecord;
import com.company.employeemanagement.entity.AttendanceStatus;
import com.company.employeemanagement.entity.Employee;
import com.company.employeemanagement.entity.EmployeeStatus;
import com.company.employeemanagement.entity.Holiday;
import com.company.employeemanagement.entity.LeaveRequest;
import com.company.employeemanagement.entity.LeaveStatus;
import com.company.employeemanagement.entity.LeaveType;
import com.company.employeemanagement.entity.NotificationType;
import com.company.employeemanagement.entity.Role;
import com.company.employeemanagement.exception.BadRequestException;
import com.company.employeemanagement.exception.DuplicateResourceException;
import com.company.employeemanagement.exception.ResourceNotFoundException;
import com.company.employeemanagement.repository.AppUserRepository;
import com.company.employeemanagement.repository.AttendancePersonalNoteRepository;
import com.company.employeemanagement.repository.AttendanceRecordRepository;
import com.company.employeemanagement.repository.EmployeeRepository;
import com.company.employeemanagement.repository.HolidayRepository;
import com.company.employeemanagement.repository.LeaveRequestRepository;
import com.company.employeemanagement.security.CustomUserDetails;
import com.company.employeemanagement.security.SecurityUtils;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@Transactional
public class AttendanceService {

    private static final Set<String> SUMMARY_SORT_PROPERTIES = Set.of(
            "workedDays",
            "presentOnTimeDays",
            "lateDays",
            "earlyLeaveDays",
            "absentDays",
            "weekendWorkDays",
            "totalWorkMinutes",
            "totalRegularMinutes",
            "totalOvertimeMinutes");

    private final AttendanceRecordRepository attendanceRecordRepository;
    private final AttendancePersonalNoteRepository attendancePersonalNoteRepository;
    private final EmployeeRepository employeeRepository;
    private final HolidayRepository holidayRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final AppUserRepository appUserRepository;
    private final NotificationService notificationService;
    private final AttendanceProperties properties;
    private final Clock clock;

    public AttendanceService(
            AttendanceRecordRepository attendanceRecordRepository,
            AttendancePersonalNoteRepository attendancePersonalNoteRepository,
            EmployeeRepository employeeRepository,
            HolidayRepository holidayRepository,
            LeaveRequestRepository leaveRequestRepository,
            AppUserRepository appUserRepository,
            NotificationService notificationService,
            AttendanceProperties properties,
            Clock clock) {
        this.attendanceRecordRepository = attendanceRecordRepository;
        this.attendancePersonalNoteRepository = attendancePersonalNoteRepository;
        this.employeeRepository = employeeRepository;
        this.holidayRepository = holidayRepository;
        this.leaveRequestRepository = leaveRequestRepository;
        this.appUserRepository = appUserRepository;
        this.notificationService = notificationService;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AttendanceTodayResponse getTodayStatus() {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        Employee employee = getEmployeeOrThrow(requireEmployeeId(currentUser));
        LocalDate today = currentDate();

        AttendanceRecord record = attendanceRecordRepository
                .findByEmployeeIdAndWorkDate(employee.getId(), today)
                .orElse(null);

        Holiday todayHoliday = holidayRepository.findByHolidayDate(today).orElse(null);

        boolean active = employee.getStatus() == EmployeeStatus.ACTIVE;
        boolean eligibleDate = !today.isBefore(employee.getHireDate());
        boolean canCheckIn = active && eligibleDate && record == null;
        boolean canCheckOut = active
                && record != null
                && record.getCheckOutTime() == null
                && record.getStatus() != AttendanceStatus.ON_LEAVE;

        return new AttendanceTodayResponse(
                today,
                isWeekend(today),
                todayHoliday != null,
                todayHoliday != null ? todayHoliday.getName() : null,
                properties.getWorkStart(),
                properties.getWorkEnd(),
                properties.getGraceMinutes(),
                canCheckIn,
                canCheckOut,
                record != null ? toRecordResponse(record) : null
        );
    }

    public AttendanceRecordResponse checkIn(AttendanceNoteRequest request) {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        Employee employee = getEmployeeOrThrow(requireEmployeeId(currentUser));
        if (employee.getStatus() != EmployeeStatus.ACTIVE) {
            throw new AccessDeniedException("Nhân viên đã nghỉ việc không thể chấm công");
        }

        ZonedDateTime now = ZonedDateTime.now(clock);
        LocalDate today = now.toLocalDate();
        if (today.isBefore(employee.getHireDate())) {
            throw new BadRequestException("Chưa đến ngày vào làm của nhân viên");
        }

        attendanceRecordRepository.findByEmployeeIdAndWorkDate(employee.getId(), today)
                .ifPresent(existing -> {
                    if (existing.getStatus() == AttendanceStatus.ON_LEAVE) {
                        throw new BadRequestException("Hôm nay bạn đang nghỉ phép");
                    }
                    throw new DuplicateResourceException("Hôm nay bạn đã check-in rồi");
                });

        LocalTime checkInTime = now.toLocalTime().truncatedTo(ChronoUnit.SECONDS);
        AttendanceRecord record = new AttendanceRecord();
        record.setEmployee(employee);
        record.setWorkDate(today);
        record.setCheckInTime(checkInTime);
        record.setManualAdjusted(false);
        if (request != null) {
            record.setNote(normalizeNullable(request.note()));
        }

        applyCalculatedMetrics(record, today, checkInTime, null);
        AttendanceRecord saved = attendanceRecordRepository.save(record);
        notificationService.markAttendanceReminderRead(
                employee.getId(), NotificationType.MISSING_CHECK_IN, today);
        return toRecordResponse(saved);
    }

    public AttendanceRecordResponse checkOut(AttendanceNoteRequest request) {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        Employee employee = getEmployeeOrThrow(requireEmployeeId(currentUser));
        if (employee.getStatus() != EmployeeStatus.ACTIVE) {
            throw new AccessDeniedException("Nhân viên đã nghỉ việc không thể chấm công");
        }

        ZonedDateTime now = ZonedDateTime.now(clock);
        LocalDate today = now.toLocalDate();

        AttendanceRecord record = attendanceRecordRepository
                .findByEmployeeIdAndWorkDate(employee.getId(), today)
                .orElseThrow(() -> new BadRequestException("Bạn chưa check-in hôm nay"));

        if (record.getStatus() == AttendanceStatus.ON_LEAVE) {
            throw new BadRequestException("Hôm nay bạn đang ở trạng thái nghỉ phép");
        }
        if (record.getCheckOutTime() != null) {
            throw new DuplicateResourceException("Hôm nay bạn đã check-out rồi");
        }

        LocalTime checkOutTime = now.toLocalTime().truncatedTo(ChronoUnit.SECONDS);
        if (record.getCheckInTime() != null && checkOutTime.isBefore(record.getCheckInTime())) {
            throw new BadRequestException("Giờ check-out không hợp lệ so với giờ check-in");
        }

        record.setCheckOutTime(checkOutTime);
        if (request != null && StringUtils.hasText(request.note())) {
            record.setNote(normalizeNullable(request.note()));
        }

        applyCalculatedMetrics(record, today, record.getCheckInTime(), checkOutTime);
        AttendanceRecord saved = attendanceRecordRepository.save(record);
        notificationService.markAttendanceReminderRead(
                employee.getId(), NotificationType.MISSING_CHECK_OUT, today);
        return toRecordResponse(saved);
    }

    public AttendanceCalendarNoteResponse saveMyPersonalNote(
            LocalDate workDate, AttendanceCalendarNoteRequest request) {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        Employee employee = getEmployeeOrThrow(requireEmployeeId(currentUser));
        if (employee.getStatus() != EmployeeStatus.ACTIVE) {
            throw new AccessDeniedException("Nhân viên đã nghỉ việc không thể cập nhật ghi chú chấm công");
        }
        String normalized = normalizeNullable(request != null ? request.note() : null);
        if (normalized == null) {
            attendancePersonalNoteRepository
                    .findByEmployeeIdAndWorkDate(employee.getId(), workDate)
                    .ifPresent(attendancePersonalNoteRepository::delete);
            notificationService.deleteCalendarNoteNotification(currentUser.getUserId(), workDate);
            return new AttendanceCalendarNoteResponse(workDate, null, null);
        }

        AttendancePersonalNote entity = attendancePersonalNoteRepository
                .findByEmployeeIdAndWorkDate(employee.getId(), workDate)
                .orElseGet(() -> {
                    AttendancePersonalNote created = new AttendancePersonalNote();
                    created.setEmployee(employee);
                    created.setWorkDate(workDate);
                    return created;
                });
        entity.setNote(normalized);
        AttendancePersonalNote saved = attendancePersonalNoteRepository.save(entity);
        notificationService.upsertCalendarNoteNotification(
                currentUser.getUserId(), workDate, saved.getNote());
        return new AttendanceCalendarNoteResponse(workDate, saved.getNote(), saved.getUpdatedAt());
    }

    @Transactional(readOnly = true)
    public EmployeeMonthlyAttendanceResponse getMonthlyForCurrentUser(Integer year, Integer month) {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        return getMonthlyForEmployee(requireEmployeeId(currentUser), year, month);
    }

    @Transactional(readOnly = true)
    public EmployeeMonthlyAttendanceResponse getMonthlyForEmployee(
            Long employeeId, Integer year, Integer month) {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        if (currentUser.getRole() == Role.EMPLOYEE && !employeeId.equals(currentUser.getEmployeeId())) {
            throw new AccessDeniedException("Nhân viên chỉ được xem bảng công của chính mình");
        }

        Employee employee = getEmployeeOrThrow(employeeId);
        if (currentUser.getRole() == Role.MANAGER
                && !employee.getDepartment().getId().equals(currentUser.getDepartmentId())) {
            throw new AccessDeniedException("Quản lý chỉ được xem bảng công nhân viên thuộc phòng ban của mình");
        }

        YearMonth yearMonth = resolveYearMonth(year, month);
        LocalDate monthStart = yearMonth.atDay(1);
        LocalDate monthEnd = yearMonth.atEndOfMonth();

        List<AttendanceRecord> records = attendanceRecordRepository
                .findByEmployeeIdAndWorkDateBetweenOrderByWorkDateAsc(employeeId, monthStart, monthEnd);
        Map<LocalDate, Holiday> holidaysByDate = loadHolidaysByDate(monthStart, monthEnd);
        boolean isSelf = employeeId.equals(currentUser.getEmployeeId());
        Map<LocalDate, AttendancePersonalNote> personalNotesByDate = isSelf
                ? attendancePersonalNoteRepository
                        .findByEmployeeIdAndWorkDateBetween(employeeId, monthStart, monthEnd)
                        .stream()
                        .collect(Collectors.toMap(
                                AttendancePersonalNote::getWorkDate,
                                Function.identity(),
                                (a, b) -> a))
                : Map.of();

        ZonedDateTime now = ZonedDateTime.now(clock);
        MonthlyComputation computed = computeMonthly(
                employee,
                yearMonth,
                records,
                now.toLocalDate(),
                now.toLocalTime(),
                holidaysByDate,
                personalNotesByDate);
        return new EmployeeMonthlyAttendanceResponse(
                employee.getId(),
                employee.getEmployeeCode(),
                employee.getFullName(),
                employee.getDepartment().getId(),
                employee.getDepartment().getName(),
                employee.getPosition().getName(),
                employee.getHireDate(),
                employee.getStatus(),
                employee.getUser() != null ? employee.getUser().getRole() : null,
                yearMonth.getYear(),
                yearMonth.getMonthValue(),
                computed.summary(),
                computed.days()
        );
    }

    @Transactional(readOnly = true)
    public Page<EmployeeAttendanceOverviewResponse> getMonthlySummary(
            Integer year,
            Integer month,
            String keyword,
            Long departmentId,
            EmployeeStatus status,
            Pageable pageable) {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        if (currentUser.getRole() == Role.EMPLOYEE) {
            throw new AccessDeniedException("Nhân viên không có quyền xem bảng công tổng hợp");
        }

        Long effectiveDepartmentId = departmentId;
        if (currentUser.getRole() == Role.MANAGER) {
            if (departmentId != null && !departmentId.equals(currentUser.getDepartmentId())) {
                throw new AccessDeniedException("Quản lý chỉ được xem bảng công của phòng ban mình");
            }
            effectiveDepartmentId = currentUser.getDepartmentId();
        }

        YearMonth yearMonth = resolveYearMonth(year, month);
        LocalDate monthStart = yearMonth.atDay(1);
        LocalDate monthEnd = yearMonth.atEndOfMonth();
        ZonedDateTime now = ZonedDateTime.now(clock);
        LocalDate today = now.toLocalDate();
        LocalTime currentTime = now.toLocalTime();
        Map<LocalDate, Holiday> holidaysByDate = loadHolidaysByDate(monthStart, monthEnd);

        String normalizedKeyword = StringUtils.hasText(keyword) ? keyword.trim() : null;
        boolean hasSummarySort = pageable != null
                && pageable.getSort().stream()
                        .anyMatch(order -> SUMMARY_SORT_PROPERTIES.contains(order.getProperty()));

        if (!hasSummarySort) {
            Page<Employee> employeePage = employeeRepository.search(
                    normalizedKeyword, effectiveDepartmentId, status, pageable);

            List<Long> employeeIds = employeePage.getContent().stream()
                    .map(Employee::getId)
                    .toList();

            Map<Long, List<AttendanceRecord>> recordsByEmployee = employeeIds.isEmpty()
                    ? Map.of()
                    : attendanceRecordRepository
                            .findByEmployeeIdInAndWorkDateBetween(employeeIds, monthStart, monthEnd)
                            .stream()
                            .collect(Collectors.groupingBy(r -> r.getEmployee().getId()));

            return employeePage.map(
                    emp -> toOverviewResponse(emp, yearMonth, recordsByEmployee, today, currentTime, holidaysByDate));
        }

        List<Employee> allMatching = employeeRepository.search(
                normalizedKeyword, effectiveDepartmentId, status, Pageable.unpaged()).getContent();
        List<Long> employeeIds = allMatching.stream()
                .map(Employee::getId)
                .toList();

        Map<Long, List<AttendanceRecord>> recordsByEmployee = employeeIds.isEmpty()
                ? Map.of()
                : attendanceRecordRepository
                        .findByEmployeeIdInAndWorkDateBetween(employeeIds, monthStart, monthEnd)
                        .stream()
                        .collect(Collectors.groupingBy(r -> r.getEmployee().getId()));

        List<EmployeeAttendanceOverviewResponse> items = new ArrayList<>(allMatching.size());
        for (Employee emp : allMatching) {
            items.add(toOverviewResponse(emp, yearMonth, recordsByEmployee, today, currentTime, holidaysByDate));
        }
        items.sort(buildOverviewComparator(pageable.getSort()));

        if (pageable.isPaged()) {
            int start = (int) Math.min(pageable.getOffset(), items.size());
            int end = Math.min(start + pageable.getPageSize(), items.size());
            return new PageImpl<>(items.subList(start, end), pageable, items.size());
        }
        return new PageImpl<>(items);
    }

    private EmployeeAttendanceOverviewResponse toOverviewResponse(
            Employee emp,
            YearMonth yearMonth,
            Map<Long, List<AttendanceRecord>> recordsByEmployee,
            LocalDate today,
            LocalTime currentTime,
            Map<LocalDate, Holiday> holidaysByDate) {
        List<AttendanceRecord> empRecords = recordsByEmployee.getOrDefault(emp.getId(), List.of());
        AttendanceMonthlySummaryResponse summary =
                computeMonthly(emp, yearMonth, empRecords, today, currentTime, holidaysByDate, Map.of()).summary();
        return new EmployeeAttendanceOverviewResponse(
                emp.getId(),
                emp.getEmployeeCode(),
                emp.getFullName(),
                emp.getDepartment().getId(),
                emp.getDepartment().getName(),
                emp.getPosition().getName(),
                emp.getHireDate(),
                emp.getStatus(),
                yearMonth.getYear(),
                yearMonth.getMonthValue(),
                summary
        );
    }

    private Comparator<EmployeeAttendanceOverviewResponse> buildOverviewComparator(Sort sort) {
        Comparator<EmployeeAttendanceOverviewResponse> comparator = null;
        for (Sort.Order order : sort) {
            Comparator<EmployeeAttendanceOverviewResponse> orderComp = switch (order.getProperty()) {
                case "workedDays" -> Comparator.comparingInt(r -> r.summary().workedDays());
                case "presentOnTimeDays" -> Comparator.comparingInt(r -> r.summary().presentOnTimeDays());
                case "lateDays" -> Comparator.comparingInt((EmployeeAttendanceOverviewResponse r) -> r.summary().lateDays())
                        .thenComparingInt(r -> r.summary().totalLateMinutes());
                case "earlyLeaveDays" -> Comparator.comparingInt((EmployeeAttendanceOverviewResponse r) -> r.summary().earlyLeaveDays())
                        .thenComparingInt(r -> r.summary().totalEarlyLeaveMinutes());
                case "absentDays" -> Comparator.comparingInt(r -> r.summary().absentDays());
                case "weekendWorkDays" -> Comparator.comparingInt(r -> r.summary().weekendWorkDays());
                case "totalWorkMinutes" -> Comparator.comparingInt(r -> r.summary().totalWorkMinutes());
                case "totalRegularMinutes" -> Comparator.comparingInt(r -> r.summary().totalRegularMinutes());
                case "totalOvertimeMinutes" -> Comparator.comparingInt(r -> r.summary().totalOvertimeMinutes());
                case "employeeCode" -> Comparator.comparing(
                        EmployeeAttendanceOverviewResponse::employeeCode,
                        Comparator.nullsLast(String::compareToIgnoreCase));
                case "fullName" -> Comparator.comparing(
                        EmployeeAttendanceOverviewResponse::fullName,
                        Comparator.nullsLast(String::compareToIgnoreCase));
                case "department.name" -> Comparator.comparing(
                        EmployeeAttendanceOverviewResponse::departmentName,
                        Comparator.nullsLast(String::compareToIgnoreCase));
                case "status" -> Comparator.comparing(
                        r -> r.employeeStatus() != null ? r.employeeStatus().name() : null,
                        Comparator.nullsLast(String::compareTo));
                default -> throw new BadRequestException("Trường sắp xếp không hợp lệ: " + order.getProperty());
            };
            if (order.isDescending()) {
                orderComp = orderComp.reversed();
            }
            comparator = (comparator == null) ? orderComp : comparator.thenComparing(orderComp);
        }

        Comparator<EmployeeAttendanceOverviewResponse> tieBreaker = Comparator.comparing(
                EmployeeAttendanceOverviewResponse::employeeCode,
                Comparator.nullsLast(String::compareToIgnoreCase));
        return comparator == null ? tieBreaker : comparator.thenComparing(tieBreaker);
    }

    public AttendanceRecordResponse adjustAttendance(AttendanceManualRequest request) {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        if (currentUser.getRole() == Role.EMPLOYEE) {
            throw new AccessDeniedException("Nhân viên không có quyền chỉnh sửa công thủ công");
        }

        Employee targetEmployee = getEmployeeOrThrow(request.employeeId());
        if (currentUser.getRole() == Role.MANAGER) {
            if (!targetEmployee.getDepartment().getId().equals(currentUser.getDepartmentId())) {
                throw new AccessDeniedException("Quản lý chỉ được sửa công nhân viên thuộc phòng ban của mình");
            }
            Role targetRole = targetEmployee.getUser() != null ? targetEmployee.getUser().getRole() : Role.EMPLOYEE;
            if (targetRole != Role.EMPLOYEE) {
                throw new AccessDeniedException("Quản lý chỉ được chỉnh công cho nhân viên (EMPLOYEE)");
            }
            if (targetEmployee.getStatus() != EmployeeStatus.ACTIVE) {
                throw new AccessDeniedException("Quản lý chỉ được sửa công cho nhân viên đang làm việc");
            }
        }

        LocalDate today = currentDate();
        LocalDate workDate = request.workDate();
        if (workDate.isAfter(today)) {
            throw new BadRequestException("Không thể chỉnh sửa công cho ngày trong tương lai");
        }
        if (workDate.isBefore(targetEmployee.getHireDate())) {
            throw new BadRequestException("Ngày chấm công không được trước ngày vào làm của nhân viên");
        }

        AttendanceRecord existingRecord = attendanceRecordRepository
                .findByEmployeeIdAndWorkDate(targetEmployee.getId(), workDate)
                .orElse(null);
        if (existingRecord != null
                && existingRecord.getStatus() == AttendanceStatus.ON_LEAVE
                && leaveRequestRepository.existsOverlapping(
                        targetEmployee.getId(),
                        List.of(LeaveStatus.APPROVED),
                        workDate,
                        workDate,
                        null)) {
            throw new BadRequestException(
                    "Ngày này đang gắn với đơn nghỉ phép đã duyệt, vui lòng hủy đơn trước khi chỉnh công");
        }

        AttendanceRecord record = existingRecord != null ? existingRecord : new AttendanceRecord();
        if (existingRecord == null) {
            record.setEmployee(targetEmployee);
            record.setWorkDate(workDate);
        }

        Employee adjuster = currentUser.getEmployeeId() != null
                ? getEmployeeOrThrow(currentUser.getEmployeeId())
                : null;
        AppUser adjusterUser = currentUser.getUserId() != null
                ? appUserRepository.findById(currentUser.getUserId()).orElse(null)
                : null;
        record.setManualAdjusted(true);
        record.setAdjustedBy(adjuster);
        record.setAdjustedByUser(adjusterUser);
        record.setNote(normalizeNullable(request.note()));

        if (request.status() == AttendanceStatus.ON_LEAVE) {
            record.setCheckInTime(null);
            record.setCheckOutTime(null);
            record.setStatus(AttendanceStatus.ON_LEAVE);
            record.setLateMinutes(0);
            record.setEarlyLeaveMinutes(0);
            record.setWorkMinutes(0);
            record.setRegularMinutes(0);
            record.setOvertimeMinutes(0);
        } else {
            if (request.checkInTime() == null) {
                throw new BadRequestException("Giờ check-in không được để trống");
            }
            if (request.checkOutTime() != null && request.checkOutTime().isBefore(request.checkInTime())) {
                throw new BadRequestException("Giờ check-out không được nhỏ hơn giờ check-in");
            }
            LocalTime checkIn = request.checkInTime().truncatedTo(ChronoUnit.SECONDS);
            LocalTime checkOut = request.checkOutTime() != null
                    ? request.checkOutTime().truncatedTo(ChronoUnit.SECONDS)
                    : null;
            record.setCheckInTime(checkIn);
            record.setCheckOutTime(checkOut);
            applyCalculatedMetrics(record, workDate, checkIn, checkOut);
        }

        AttendanceRecord saved = attendanceRecordRepository.save(record);
        if (saved.getStatus() == AttendanceStatus.ON_LEAVE) {
            notificationService.markAttendanceReminderRead(
                    targetEmployee.getId(), NotificationType.MISSING_CHECK_IN, workDate);
            notificationService.markAttendanceReminderRead(
                    targetEmployee.getId(), NotificationType.MISSING_CHECK_OUT, workDate);
        } else {
            if (saved.getCheckInTime() != null) {
                notificationService.markAttendanceReminderRead(
                        targetEmployee.getId(), NotificationType.MISSING_CHECK_IN, workDate);
            }
            if (saved.getCheckOutTime() != null) {
                notificationService.markAttendanceReminderRead(
                        targetEmployee.getId(), NotificationType.MISSING_CHECK_OUT, workDate);
            }
        }
        return toRecordResponse(saved);
    }

    public void recalculateAttendanceForDate(Long employeeId, LocalDate workDate) {
        attendanceRecordRepository.findByEmployeeIdAndWorkDate(employeeId, workDate)
                .ifPresent(record -> {
                    if (record.getStatus() != AttendanceStatus.ON_LEAVE) {
                        applyCalculatedMetrics(record, workDate, record.getCheckInTime(), record.getCheckOutTime());
                        attendanceRecordRepository.save(record);
                    }
                });
    }

    private void applyCalculatedMetrics(
            AttendanceRecord record,
            LocalDate workDate,
            LocalTime checkInTime,
            LocalTime checkOutTime) {
        if (isWeekend(workDate)) {
            int workMinutes = calculateNetWorkMinutes(checkInTime, checkOutTime, List.of());
            record.setWorkMinutes(workMinutes);
            record.setStatus(AttendanceStatus.WEEKEND_WORK);
            record.setLateMinutes(0);
            record.setEarlyLeaveMinutes(0);
            record.setRegularMinutes(0);
            record.setOvertimeMinutes(workMinutes);
            return;
        }
        if (holidayRepository.existsByHolidayDate(workDate)) {
            int workMinutes = calculateNetWorkMinutes(checkInTime, checkOutTime, List.of());
            record.setWorkMinutes(workMinutes);
            record.setStatus(AttendanceStatus.HOLIDAY_WORK);
            record.setLateMinutes(0);
            record.setEarlyLeaveMinutes(0);
            record.setRegularMinutes(0);
            record.setOvertimeMinutes(workMinutes);
            return;
        }

        int standardMinutes = properties.getStandardMinutesPerDay();
        List<LeaveRequest> approvedHourlyLeaves = leaveRequestRepository
                .findApprovedHourlyByEmployeeAndDate(record.getEmployee().getId(), workDate);

        int workMinutes = calculateNetWorkMinutes(checkInTime, checkOutTime, approvedHourlyLeaves);
        record.setWorkMinutes(workMinutes);

        int paidLeaveMinutes = Math.min(standardMinutes, approvedHourlyLeaves.stream()
                .filter(lr -> lr.getLeaveType() == LeaveType.EMERGENCY)
                .mapToInt(LeaveRequest::getLeaveMinutes)
                .sum());

        if (workMinutes > 0) {
            int overtimeMinutes = Math.max(0, workMinutes + paidLeaveMinutes - standardMinutes);
            int regularMinutes = Math.max(0, workMinutes - overtimeMinutes);
            record.setRegularMinutes(regularMinutes);
            record.setOvertimeMinutes(overtimeMinutes);
        } else {
            record.setRegularMinutes(0);
            record.setOvertimeMinutes(0);
        }

        LocalTime effectiveWorkStart = resolveEffectiveWorkStart(approvedHourlyLeaves);
        LocalTime effectiveWorkEnd = resolveEffectiveWorkEnd(approvedHourlyLeaves);

        boolean isLate = checkInTime != null
                && effectiveWorkStart.isBefore(properties.getWorkEnd())
                && checkInTime.isAfter(effectiveWorkStart.plusMinutes(properties.getGraceMinutes()));
        boolean isEarly = checkOutTime != null
                && effectiveWorkEnd.isAfter(properties.getWorkStart())
                && checkOutTime.isBefore(effectiveWorkEnd.minusMinutes(properties.getGraceMinutes()));

        int lateMinutes = isLate
                ? (int) Math.max(0, Duration.between(effectiveWorkStart, checkInTime).toMinutes())
                : 0;
        int earlyLeaveMinutes = isEarly
                ? (int) Math.max(0, Duration.between(checkOutTime, effectiveWorkEnd).toMinutes())
                : 0;

        AttendanceStatus status;
        if (isLate && isEarly) {
            status = AttendanceStatus.LATE_AND_EARLY;
        } else if (isLate) {
            status = AttendanceStatus.LATE;
        } else if (isEarly) {
            status = AttendanceStatus.EARLY_LEAVE;
        } else {
            status = AttendanceStatus.PRESENT;
        }

        record.setStatus(status);
        record.setLateMinutes(lateMinutes);
        record.setEarlyLeaveMinutes(earlyLeaveMinutes);
    }

    private LocalTime resolveEffectiveWorkStart(List<LeaveRequest> approvedHourlyLeaves) {
        LocalTime effectiveStart = properties.getWorkStart();
        LocalTime workEnd = properties.getWorkEnd();
        LocalTime lunchStart = properties.getLunchStart();
        LocalTime lunchEnd = properties.getLunchEnd();
        boolean changed;
        do {
            changed = false;
            if (lunchStart != null && lunchEnd != null
                    && !effectiveStart.isBefore(lunchStart) && effectiveStart.isBefore(lunchEnd)) {
                effectiveStart = lunchEnd;
                changed = true;
            }
            for (LeaveRequest lr : approvedHourlyLeaves) {
                if (lr.getStartTime() != null && lr.getEndTime() != null
                        && !lr.getStartTime().isAfter(effectiveStart)
                        && lr.getEndTime().isAfter(effectiveStart)) {
                    effectiveStart = lr.getEndTime();
                    changed = true;
                }
            }
        } while (changed && effectiveStart.isBefore(workEnd));
        return effectiveStart;
    }

    private LocalTime resolveEffectiveWorkEnd(List<LeaveRequest> approvedHourlyLeaves) {
        LocalTime effectiveEnd = properties.getWorkEnd();
        LocalTime workStart = properties.getWorkStart();
        LocalTime lunchStart = properties.getLunchStart();
        LocalTime lunchEnd = properties.getLunchEnd();
        boolean changed;
        do {
            changed = false;
            if (lunchStart != null && lunchEnd != null
                    && effectiveEnd.isAfter(lunchStart) && !effectiveEnd.isAfter(lunchEnd)) {
                effectiveEnd = lunchStart;
                changed = true;
            }
            for (LeaveRequest lr : approvedHourlyLeaves) {
                if (lr.getStartTime() != null && lr.getEndTime() != null
                        && lr.getStartTime().isBefore(effectiveEnd)
                        && !lr.getEndTime().isBefore(effectiveEnd)) {
                    effectiveEnd = lr.getStartTime();
                    changed = true;
                }
            }
        } while (changed && effectiveEnd.isAfter(workStart));
        return effectiveEnd;
    }

    private MonthlyComputation computeMonthly(
            Employee employee,
            YearMonth yearMonth,
            List<AttendanceRecord> records,
            LocalDate today,
            LocalTime currentTime,
            Map<LocalDate, Holiday> holidaysByDate,
            Map<LocalDate, AttendancePersonalNote> personalNotesByDate) {
        Map<LocalDate, AttendanceRecord> byDate = records.stream()
                .collect(Collectors.toMap(
                        AttendanceRecord::getWorkDate,
                        Function.identity(),
                        (a, b) -> a));

        LocalDate eligibleEnd;
        if (employee.getStatus() == EmployeeStatus.ACTIVE) {
            eligibleEnd = today;
        } else if (employee.getResignedDate() != null) {
            eligibleEnd = employee.getResignedDate().isBefore(today)
                    ? employee.getResignedDate()
                    : today;
        } else {
            eligibleEnd = null;
        }
        int standardWorkingDays = 0;
        int workedDays = 0;
        int presentOnTimeDays = 0;
        int lateDays = 0;
        int earlyLeaveDays = 0;
        int lateAndEarlyDays = 0;
        int weekendWorkDays = 0;
        int absentDays = 0;
        int onLeaveDays = 0;
        int holidayDays = 0;
        int totalLateMinutes = 0;
        int totalEarlyLeaveMinutes = 0;
        int totalWorkMinutes = 0;
        int totalRegularMinutes = 0;
        int totalOvertimeMinutes = 0;

        List<AttendanceDayDetailResponse> days = new ArrayList<>(yearMonth.lengthOfMonth());
        for (int day = 1; day <= yearMonth.lengthOfMonth(); day++) {
            LocalDate date = yearMonth.atDay(day);
            boolean weekend = isWeekend(date);
            Holiday holiday = holidaysByDate.get(date);
            boolean isHoliday = holiday != null;
            AttendanceRecord rec = byDate.get(date);
            boolean isWithinEmploymentRange = eligibleEnd != null
                    && !date.isBefore(employee.getHireDate())
                    && !date.isAfter(eligibleEnd);
            boolean isEligibleStandardDay = isWithinEmploymentRange && !weekend;

            if (isEligibleStandardDay) {
                standardWorkingDays++;
            }

            String dayState;
            if (rec != null && isWithinEmploymentRange) {
                AttendanceStatus st = rec.getStatus();
                dayState = st.name();
                if (st == AttendanceStatus.ON_LEAVE) {
                    onLeaveDays++;
                } else {
                    workedDays++;
                    totalLateMinutes += rec.getLateMinutes();
                    totalEarlyLeaveMinutes += rec.getEarlyLeaveMinutes();
                    totalWorkMinutes += rec.getWorkMinutes();
                    totalRegularMinutes += rec.getRegularMinutes();
                    totalOvertimeMinutes += rec.getOvertimeMinutes();
                    switch (st) {
                        case PRESENT -> presentOnTimeDays++;
                        case LATE -> lateDays++;
                        case EARLY_LEAVE -> earlyLeaveDays++;
                        case LATE_AND_EARLY -> {
                            lateDays++;
                            earlyLeaveDays++;
                            lateAndEarlyDays++;
                        }
                        case WEEKEND_WORK -> weekendWorkDays++;
                        case HOLIDAY_WORK, ON_LEAVE -> {
                        }
                    }
                }
            } else if (isHoliday) {
                dayState = "HOLIDAY";
                if (isEligibleStandardDay) {
                    holidayDays++;
                }
            } else if (weekend) {
                dayState = "WEEKEND_OFF";
            } else if (isEligibleStandardDay) {
                if (date.equals(today) && currentTime.isBefore(properties.getWorkEnd())) {
                    dayState = "PENDING";
                } else {
                    dayState = "ABSENT";
                    absentDays++;
                }
            } else {
                dayState = "NOT_APPLICABLE";
            }

            AttendancePersonalNote personalNote = personalNotesByDate.get(date);
            days.add(new AttendanceDayDetailResponse(
                    date,
                    date.getDayOfWeek(),
                    weekend,
                    isHoliday,
                    isHoliday ? holiday.getName() : null,
                    dayState,
                    rec != null ? toRecordResponse(rec) : null,
                    personalNote != null ? personalNote.getNote() : null));
        }

        AttendanceMonthlySummaryResponse summary = new AttendanceMonthlySummaryResponse(
                standardWorkingDays,
                workedDays,
                presentOnTimeDays,
                lateDays,
                earlyLeaveDays,
                lateAndEarlyDays,
                weekendWorkDays,
                absentDays,
                onLeaveDays,
                holidayDays,
                totalLateMinutes,
                totalEarlyLeaveMinutes,
                totalWorkMinutes,
                totalRegularMinutes,
                totalOvertimeMinutes);

        return new MonthlyComputation(summary, days);
    }

    private int calculateNetWorkMinutes(
            LocalTime checkInTime,
            LocalTime checkOutTime,
            List<LeaveRequest> approvedHourlyLeaves) {
        if (checkInTime == null || checkOutTime == null || !checkOutTime.isAfter(checkInTime)) {
            return 0;
        }
        long totalSeconds = Duration.between(checkInTime, checkOutTime).getSeconds();
        List<LocalTime[]> excluded = new ArrayList<>();

        LocalTime lunchStart = properties.getLunchStart();
        LocalTime lunchEnd = properties.getLunchEnd();
        if (lunchStart != null && lunchEnd != null && lunchEnd.isAfter(lunchStart)) {
            LocalTime clampedStart = checkInTime.isAfter(lunchStart) ? checkInTime : lunchStart;
            LocalTime clampedEnd = checkOutTime.isBefore(lunchEnd) ? checkOutTime : lunchEnd;
            if (clampedEnd.isAfter(clampedStart)) {
                excluded.add(new LocalTime[] {clampedStart, clampedEnd});
            }
        }

        for (LeaveRequest lr : approvedHourlyLeaves) {
            if (lr.getLeaveType() == LeaveType.EMERGENCY
                    && lr.getStartTime() != null
                    && lr.getEndTime() != null
                    && lr.getEndTime().isAfter(lr.getStartTime())) {
                LocalTime clampedStart = checkInTime.isAfter(lr.getStartTime()) ? checkInTime : lr.getStartTime();
                LocalTime clampedEnd = checkOutTime.isBefore(lr.getEndTime()) ? checkOutTime : lr.getEndTime();
                if (clampedEnd.isAfter(clampedStart)) {
                    excluded.add(new LocalTime[] {clampedStart, clampedEnd});
                }
            }
        }

        if (excluded.isEmpty()) {
            return (int) Math.max(0, totalSeconds / 60);
        }

        excluded.sort(Comparator.comparing((LocalTime[] a) -> a[0]).thenComparing(a -> a[1]));
        long excludedSeconds = 0;
        LocalTime mergedStart = excluded.get(0)[0];
        LocalTime mergedEnd = excluded.get(0)[1];
        for (int i = 1; i < excluded.size(); i++) {
            LocalTime nextStart = excluded.get(i)[0];
            LocalTime nextEnd = excluded.get(i)[1];
            if (!nextStart.isAfter(mergedEnd)) {
                if (nextEnd.isAfter(mergedEnd)) {
                    mergedEnd = nextEnd;
                }
            } else {
                excludedSeconds += Duration.between(mergedStart, mergedEnd).getSeconds();
                mergedStart = nextStart;
                mergedEnd = nextEnd;
            }
        }
        excludedSeconds += Duration.between(mergedStart, mergedEnd).getSeconds();
        return (int) Math.max(0, (totalSeconds - excludedSeconds) / 60);
    }

    private Map<LocalDate, Holiday> loadHolidaysByDate(LocalDate startDate, LocalDate endDate) {
        return holidayRepository
                .findByHolidayDateBetweenOrderByHolidayDateAsc(startDate, endDate)
                .stream()
                .collect(Collectors.toMap(
                        Holiday::getHolidayDate,
                        Function.identity(),
                        (a, b) -> a));
    }

    private YearMonth resolveYearMonth(Integer year, Integer month) {
        LocalDate today = currentDate();
        int targetYear = year != null ? year : today.getYear();
        int targetMonth = month != null ? month : today.getMonthValue();
        if (targetYear < 2000 || targetYear > 2100) {
            throw new BadRequestException("Năm không hợp lệ (2000 - 2100)");
        }
        if (targetMonth < 1 || targetMonth > 12) {
            throw new BadRequestException("Tháng không hợp lệ (1 - 12)");
        }
        return YearMonth.of(targetYear, targetMonth);
    }

    private LocalDate currentDate() {
        return ZonedDateTime.now(clock).toLocalDate();
    }

    private boolean isWeekend(LocalDate date) {
        DayOfWeek dow = date.getDayOfWeek();
        return dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY;
    }

    private Long requireEmployeeId(CustomUserDetails user) {
        if (user.getEmployeeId() == null) {
            throw new BadRequestException("Tài khoản quản trị hệ thống không sử dụng chức năng chấm công cá nhân");
        }
        return user.getEmployeeId();
    }

    private Employee getEmployeeOrThrow(Long id) {
        return employeeRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy nhân viên với id: " + id));
    }

    private String normalizeNullable(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private AttendanceRecordResponse toRecordResponse(AttendanceRecord record) {
        Employee emp = record.getEmployee();
        Employee adjuster = record.getAdjustedBy();
        AppUser adjusterUser = record.getAdjustedByUser();
        String adjustedByName = adjuster != null
                ? adjuster.getFullName()
                : (adjusterUser != null ? adjusterUser.resolveDisplayName() : null);
        return new AttendanceRecordResponse(
                record.getId(),
                emp.getId(),
                emp.getEmployeeCode(),
                emp.getFullName(),
                emp.getDepartment().getId(),
                emp.getDepartment().getName(),
                record.getWorkDate(),
                record.getCheckInTime(),
                record.getCheckOutTime(),
                record.getStatus(),
                record.getLateMinutes(),
                record.getEarlyLeaveMinutes(),
                record.getWorkMinutes(),
                record.getRegularMinutes(),
                record.getOvertimeMinutes(),
                record.isManualAdjusted(),
                adjuster != null ? adjuster.getId() : null,
                adjustedByName,
                record.getNote(),
                record.getCreatedAt(),
                record.getUpdatedAt()
        );
    }

    private record MonthlyComputation(
            AttendanceMonthlySummaryResponse summary,
            List<AttendanceDayDetailResponse> days) {
    }
}
