package com.company.employeemanagement.service;

import com.company.employeemanagement.config.AttendanceConfig.AttendanceProperties;
import com.company.employeemanagement.dto.PayrollCalculateResponse;
import com.company.employeemanagement.dto.PayrollResponse;
import com.company.employeemanagement.dto.PayrollUpdateRequest;
import com.company.employeemanagement.entity.AppUser;
import com.company.employeemanagement.entity.AttendanceRecord;
import com.company.employeemanagement.entity.AttendanceStatus;
import com.company.employeemanagement.entity.Employee;
import com.company.employeemanagement.entity.EmployeeStatus;
import com.company.employeemanagement.entity.Holiday;
import com.company.employeemanagement.entity.LeaveDurationType;
import com.company.employeemanagement.entity.LeaveRequest;
import com.company.employeemanagement.entity.LeaveStatus;
import com.company.employeemanagement.entity.LeaveType;
import com.company.employeemanagement.entity.PayrollRecord;
import com.company.employeemanagement.entity.PayrollStatus;
import com.company.employeemanagement.entity.Role;
import com.company.employeemanagement.exception.BadRequestException;
import com.company.employeemanagement.exception.ConflictException;
import com.company.employeemanagement.exception.ResourceNotFoundException;
import com.company.employeemanagement.repository.AppUserRepository;
import com.company.employeemanagement.repository.AttendanceRecordRepository;
import com.company.employeemanagement.repository.EmployeeRepository;
import com.company.employeemanagement.repository.HolidayRepository;
import com.company.employeemanagement.repository.PayrollRecordRepository;
import com.company.employeemanagement.security.CustomUserDetails;
import com.company.employeemanagement.security.SecurityUtils;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@Transactional
public class PayrollService {

    private static final EnumSet<AttendanceStatus> WORKED_STATUSES = EnumSet.of(
            AttendanceStatus.PRESENT,
            AttendanceStatus.LATE,
            AttendanceStatus.EARLY_LEAVE,
            AttendanceStatus.LATE_AND_EARLY,
            AttendanceStatus.HOLIDAY_WORK);

    private final PayrollRecordRepository payrollRecordRepository;
    private final EmployeeRepository employeeRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final HolidayRepository holidayRepository;
    private final AppUserRepository appUserRepository;
    private final AttendanceProperties attendanceProperties;
    private final NotificationService notificationService;
    private final EntityManager entityManager;
    private final Clock clock;

    public PayrollService(
            PayrollRecordRepository payrollRecordRepository,
            EmployeeRepository employeeRepository,
            AttendanceRecordRepository attendanceRecordRepository,
            HolidayRepository holidayRepository,
            AppUserRepository appUserRepository,
            AttendanceProperties attendanceProperties,
            NotificationService notificationService,
            EntityManager entityManager,
            Clock clock) {
        this.payrollRecordRepository = payrollRecordRepository;
        this.employeeRepository = employeeRepository;
        this.attendanceRecordRepository = attendanceRecordRepository;
        this.holidayRepository = holidayRepository;
        this.appUserRepository = appUserRepository;
        this.attendanceProperties = attendanceProperties;
        this.notificationService = notificationService;
        this.entityManager = entityManager;
        this.clock = clock;
    }

    public PayrollCalculateResponse calculate(Integer year, Integer month) {
        if (SecurityUtils.getCurrentUser().getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Chỉ Admin mới có quyền tính bảng lương");
        }

        YearMonth yearMonth = resolveYearMonth(year, month);
        YearMonth currentMonth = YearMonth.from(ZonedDateTime.now(clock).toLocalDate());
        if (yearMonth.isAfter(currentMonth)) {
            throw new BadRequestException("Không thể tính bảng lương cho tháng trong tương lai");
        }
        int targetYear = yearMonth.getYear();
        int targetMonth = yearMonth.getMonthValue();
        LocalDate monthStart = yearMonth.atDay(1);
        LocalDate monthEnd = yearMonth.atEndOfMonth();

        int standardWorkingDays = countWeekdays(monthStart, monthEnd);

        Set<LocalDate> holidayDates = holidayRepository
                .findByHolidayDateBetweenOrderByHolidayDateAsc(monthStart, monthEnd)
                .stream()
                .map(Holiday::getHolidayDate)
                .collect(Collectors.toSet());

        List<Employee> allEmployees = entityManager.createQuery(
                "SELECT e FROM Employee e JOIN FETCH e.department JOIN FETCH e.position ORDER BY e.employeeCode ASC",
                Employee.class)
                .getResultList();

        List<Employee> eligibleEmployees = allEmployees.stream()
                .filter(emp -> isEligibleForMonth(emp, monthStart, monthEnd))
                .toList();

        if (eligibleEmployees.isEmpty()) {
            return new PayrollCalculateResponse(targetYear, targetMonth, standardWorkingDays, 0, 0, List.of());
        }

        List<Long> eligibleIds = eligibleEmployees.stream().map(Employee::getId).toList();

        Map<Long, PayrollRecord> existingByEmployee = payrollRecordRepository
                .findByYearAndMonth(targetYear, targetMonth)
                .stream()
                .collect(Collectors.toMap(pr -> pr.getEmployee().getId(), pr -> pr, (a, b) -> a));

        Map<Long, Map<LocalDate, AttendanceRecord>> attendanceByEmployee = new HashMap<>();
        for (AttendanceRecord record : attendanceRecordRepository
                .findByEmployeeIdInAndWorkDateBetween(eligibleIds, monthStart, monthEnd)) {
            attendanceByEmployee
                    .computeIfAbsent(record.getEmployee().getId(), ignored -> new HashMap<>())
                    .put(record.getWorkDate(), record);
        }

        List<LeaveRequest> approvedLeaves = entityManager.createQuery("""
                SELECT lr FROM LeaveRequest lr
                WHERE lr.employee.id IN :employeeIds
                  AND lr.status = :status
                  AND lr.startDate <= :monthEnd
                  AND lr.endDate >= :monthStart
                """, LeaveRequest.class)
                .setParameter("employeeIds", eligibleIds)
                .setParameter("status", LeaveStatus.APPROVED)
                .setParameter("monthEnd", monthEnd)
                .setParameter("monthStart", monthStart)
                .getResultList();

        int standardMinutesPerDay = attendanceProperties.getStandardMinutesPerDay();
        Map<Long, Map<LocalDate, Integer>> paidLeaveMinutesByEmployee = new HashMap<>();
        Map<Long, Map<LocalDate, Integer>> unpaidLeaveMinutesByEmployee = new HashMap<>();
        for (LeaveRequest lr : approvedLeaves) {
            if (lr.getLeaveType() == LeaveType.LATE_ARRIVAL
                    || lr.getLeaveType() == LeaveType.EARLY_DEPARTURE) {
                continue;
            }
            Long empId = lr.getEmployee().getId();
            Map<LocalDate, Integer> targetMap =
                    (lr.getLeaveType() == LeaveType.ANNUAL
                                    || lr.getLeaveType() == LeaveType.SICK
                                    || lr.getLeaveType() == LeaveType.EMERGENCY)
                            ? paidLeaveMinutesByEmployee.computeIfAbsent(empId, ignored -> new HashMap<>())
                            : unpaidLeaveMinutesByEmployee.computeIfAbsent(empId, ignored -> new HashMap<>());
            if (lr.getDurationType() == LeaveDurationType.HOURLY) {
                LocalDate d = lr.getStartDate();
                if (!d.isBefore(monthStart)
                        && !d.isAfter(monthEnd)
                        && !isWeekend(d)
                        && !holidayDates.contains(d)) {
                    targetMap.merge(d, lr.getLeaveMinutes(), Integer::sum);
                }
            } else {
                LocalDate from = lr.getStartDate().isBefore(monthStart) ? monthStart : lr.getStartDate();
                LocalDate to = lr.getEndDate().isAfter(monthEnd) ? monthEnd : lr.getEndDate();
                LocalDate cursor = from;
                while (!cursor.isAfter(to)) {
                    if (!isWeekend(cursor) && !holidayDates.contains(cursor)) {
                        targetMap.merge(cursor, standardMinutesPerDay, Integer::sum);
                    }
                    cursor = cursor.plusDays(1);
                }
            }
        }

        int calculatedCount = 0;
        int skippedFinalizedCount = 0;
        int standardWorkingMinutes = standardWorkingDays * standardMinutesPerDay;
        List<PayrollResponse> results = new ArrayList<>(eligibleEmployees.size());

        for (Employee emp : eligibleEmployees) {
            PayrollRecord existing = existingByEmployee.get(emp.getId());
            if (existing != null && existing.getStatus() == PayrollStatus.FINALIZED) {
                skippedFinalizedCount++;
                results.add(toResponse(existing));
                continue;
            }

            LocalDate effectiveStart = emp.getHireDate().isAfter(monthStart) ? emp.getHireDate() : monthStart;
            LocalDate effectiveEnd = (emp.getStatus() == EmployeeStatus.RESIGNED
                            && emp.getResignedDate() != null
                            && emp.getResignedDate().isBefore(monthEnd))
                    ? emp.getResignedDate()
                    : monthEnd;

            Map<LocalDate, AttendanceRecord> empAttendance =
                    attendanceByEmployee.getOrDefault(emp.getId(), Map.of());
            Map<LocalDate, Integer> empPaidLeaves =
                    paidLeaveMinutesByEmployee.getOrDefault(emp.getId(), Map.of());
            Map<LocalDate, Integer> empUnpaidLeaves =
                    unpaidLeaveMinutesByEmployee.getOrDefault(emp.getId(), Map.of());

            int paidDays = 0;
            int workedDays = 0;
            int paidLeaveDays = 0;
            int holidayDays = 0;
            int unpaidLeaveDays = 0;
            int weekendWorkDays = 0;
            int workedRegularMinutes = 0;
            int paidRegularMinutes = 0;
            int paidLeaveMinutes = 0;
            int unpaidLeaveMinutes = 0;
            int weekdayOvertimeMinutes = 0;
            int weekendOvertimeMinutes = 0;
            int holidayOvertimeMinutes = 0;

            LocalDate cursor = effectiveStart;
            while (!cursor.isAfter(effectiveEnd)) {
                AttendanceRecord rec = empAttendance.get(cursor);
                if (isWeekend(cursor)) {
                    if (rec != null && rec.getStatus() == AttendanceStatus.WEEKEND_WORK && rec.getWorkMinutes() > 0) {
                        weekendWorkDays++;
                        weekendOvertimeMinutes += rec.getOvertimeMinutes();
                    }
                } else if (holidayDates.contains(cursor)) {
                    holidayDays++;
                    paidDays++;
                    paidRegularMinutes += standardMinutesPerDay;
                    if (rec != null
                            && rec.getStatus() == AttendanceStatus.HOLIDAY_WORK
                            && rec.getWorkMinutes() > 0) {
                        holidayOvertimeMinutes += rec.getOvertimeMinutes();
                    }
                } else {
                    int dayPaidLeaveMin = Math.min(standardMinutesPerDay, empPaidLeaves.getOrDefault(cursor, 0));
                    int dayUnpaidLeaveMin = Math.min(standardMinutesPerDay, empUnpaidLeaves.getOrDefault(cursor, 0));
                    int dayWorkMin = (rec != null && WORKED_STATUSES.contains(rec.getStatus()))
                            ? rec.getWorkMinutes()
                            : 0;

                    if (dayWorkMin > 0) {
                        workedDays++;
                    }
                    if (dayPaidLeaveMin >= standardMinutesPerDay && dayWorkMin == 0) {
                        paidLeaveDays++;
                    } else if (dayUnpaidLeaveMin >= standardMinutesPerDay
                            && dayWorkMin == 0
                            && dayPaidLeaveMin == 0) {
                        unpaidLeaveDays++;
                    }

                    int totalPaidAndWorked = dayWorkMin + dayPaidLeaveMin;
                    int dayOvertimeMin = dayWorkMin > 0
                            ? Math.max(0, totalPaidAndWorked - standardMinutesPerDay)
                            : 0;
                    int dayWorkedRegularMin = Math.max(0, dayWorkMin - dayOvertimeMin);
                    int dayPaidRegularMin = Math.min(standardMinutesPerDay, totalPaidAndWorked);

                    if (dayPaidRegularMin > 0) {
                        paidDays++;
                    }

                    workedRegularMinutes += dayWorkedRegularMin;
                    paidRegularMinutes += dayPaidRegularMin;
                    weekdayOvertimeMinutes += dayOvertimeMin;
                    paidLeaveMinutes += dayPaidLeaveMin;
                    unpaidLeaveMinutes += dayUnpaidLeaveMin;
                }
                cursor = cursor.plusDays(1);
            }

            int overtimeMinutes = weekdayOvertimeMinutes + weekendOvertimeMinutes + holidayOvertimeMinutes;
            BigDecimal weightedOtMinutes = BigDecimal.valueOf(weekdayOvertimeMinutes)
                    .multiply(attendanceProperties.getOvertimeWeekdayRate())
                    .add(BigDecimal.valueOf(weekendOvertimeMinutes)
                            .multiply(attendanceProperties.getOvertimeWeekendRate()))
                    .add(BigDecimal.valueOf(holidayOvertimeMinutes)
                            .multiply(attendanceProperties.getOvertimeHolidayRate()));

            BigDecimal baseSalary = emp.getBaseSalary() != null
                    ? emp.getBaseSalary().setScale(0, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;
            BigDecimal grossPay = standardWorkingMinutes > 0
                    ? baseSalary.multiply(BigDecimal.valueOf(paidRegularMinutes))
                            .divide(BigDecimal.valueOf(standardWorkingMinutes), 10, RoundingMode.HALF_UP)
                            .setScale(0, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;
            BigDecimal overtimePay = standardWorkingMinutes > 0
                    ? baseSalary.multiply(weightedOtMinutes)
                            .divide(BigDecimal.valueOf(standardWorkingMinutes), 10, RoundingMode.HALF_UP)
                            .setScale(0, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;

            PayrollRecord record = existing != null ? existing : new PayrollRecord();
            if (existing == null) {
                record.setEmployee(emp);
                record.setYear(targetYear);
                record.setMonth(targetMonth);
                record.setAllowance(BigDecimal.ZERO);
                record.setBonus(BigDecimal.ZERO);
                record.setDeduction(BigDecimal.ZERO);
                record.setStatus(PayrollStatus.DRAFT);
            }

            BigDecimal allowance = record.getAllowance() != null ? record.getAllowance() : BigDecimal.ZERO;
            BigDecimal bonus = record.getBonus() != null ? record.getBonus() : BigDecimal.ZERO;
            BigDecimal deduction = record.getDeduction() != null ? record.getDeduction() : BigDecimal.ZERO;
            BigDecimal netPay = grossPay
                    .add(overtimePay)
                    .add(allowance)
                    .add(bonus)
                    .subtract(deduction)
                    .setScale(0, RoundingMode.HALF_UP);
            if (netPay.compareTo(BigDecimal.ZERO) < 0) {
                throw new BadRequestException(
                        "Khấu trừ không được vượt quá tổng thu nhập (lương thực nhận không được âm)");
            }

            if (existing != null) {
                if (existing.getStatus() == PayrollStatus.FINALIZED || isFinalizedInDb(existing.getId())) {
                    throw new ConflictException("Bảng lương vừa được thay đổi, vui lòng tải lại");
                }
            }

            record.setBaseSalary(baseSalary);
            record.setStandardWorkingDays(standardWorkingDays);
            record.setPaidDays(paidDays);
            record.setWorkedDays(workedDays);
            record.setPaidLeaveDays(paidLeaveDays);
            record.setHolidayDays(holidayDays);
            record.setUnpaidLeaveDays(unpaidLeaveDays);
            record.setWeekendWorkDays(weekendWorkDays);
            record.setStandardWorkingMinutes(standardWorkingMinutes);
            record.setWorkedRegularMinutes(workedRegularMinutes);
            record.setPaidRegularMinutes(paidRegularMinutes);
            record.setPaidLeaveMinutes(paidLeaveMinutes);
            record.setUnpaidLeaveMinutes(unpaidLeaveMinutes);
            record.setOvertimeMinutes(overtimeMinutes);
            record.setOvertimePay(overtimePay);
            record.setGrossPay(grossPay);
            record.setNetPay(netPay);

            PayrollRecord saved;
            try {
                saved = payrollRecordRepository.saveAndFlush(record);
            } catch (DataIntegrityViolationException ex) {
                throw new ConflictException("Bảng lương tháng này đang được tính đồng thời, vui lòng tải lại");
            }
            calculatedCount++;
            results.add(toResponse(saved));
        }

        return new PayrollCalculateResponse(
                targetYear,
                targetMonth,
                standardWorkingDays,
                calculatedCount,
                skippedFinalizedCount,
                results);
    }

    @Transactional(readOnly = true)
    public Page<PayrollResponse> search(
            Integer year,
            Integer month,
            Long departmentId,
            PayrollStatus status,
            String keyword,
            Pageable pageable) {
        if (SecurityUtils.getCurrentUser().getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Chỉ Admin mới có quyền xem bảng lương");
        }

        YearMonth yearMonth = resolveYearMonth(year, month);
        String normalizedKeyword = StringUtils.hasText(keyword) ? keyword.trim() : null;
        return payrollRecordRepository
                .search(
                        yearMonth.getYear(),
                        yearMonth.getMonthValue(),
                        departmentId,
                        status,
                        normalizedKeyword,
                        pageable)
                .map(this::toResponse);
    }

    public PayrollResponse update(Long id, PayrollUpdateRequest request) {
        if (SecurityUtils.getCurrentUser().getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Chỉ Admin mới có quyền chỉnh sửa bảng lương");
        }

        PayrollRecord record = getRecordOrThrow(id);
        if (record.getStatus() == PayrollStatus.FINALIZED) {
            throw new ConflictException("Bảng lương đã được chốt, không thể chỉnh sửa");
        }

        BigDecimal allowance = request.allowance() != null
                ? request.allowance().setScale(0, RoundingMode.HALF_UP)
                : record.getAllowance();
        BigDecimal bonus = request.bonus() != null
                ? request.bonus().setScale(0, RoundingMode.HALF_UP)
                : record.getBonus();
        BigDecimal deduction = request.deduction() != null
                ? request.deduction().setScale(0, RoundingMode.HALF_UP)
                : record.getDeduction();

        BigDecimal overtimePay = record.getOvertimePay() != null ? record.getOvertimePay() : BigDecimal.ZERO;
        BigDecimal netPay = record.getGrossPay()
                .add(overtimePay)
                .add(allowance)
                .add(bonus)
                .subtract(deduction)
                .setScale(0, RoundingMode.HALF_UP);
        if (netPay.compareTo(BigDecimal.ZERO) < 0) {
            throw new BadRequestException(
                    "Khấu trừ không được vượt quá tổng thu nhập (lương thực nhận không được âm)");
        }

        if (record.getStatus() == PayrollStatus.FINALIZED || isFinalizedInDb(record.getId())) {
            throw new ConflictException("Bảng lương đã được chốt, không thể chỉnh sửa");
        }

        record.setAllowance(allowance);
        record.setBonus(bonus);
        record.setDeduction(deduction);
        record.setNetPay(netPay);

        return toResponse(payrollRecordRepository.saveAndFlush(record));
    }

    public PayrollResponse finalizePayroll(Long id) {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        if (currentUser.getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Chỉ Admin mới có quyền chốt bảng lương");
        }

        PayrollRecord record = getRecordOrThrow(id);
        if (record.getStatus() == PayrollStatus.FINALIZED) {
            throw new ConflictException("Bảng lương đã được chốt trước đó");
        }

        YearMonth payrollMonth = YearMonth.of(record.getYear(), record.getMonth());
        YearMonth currentMonth = YearMonth.from(ZonedDateTime.now(clock).toLocalDate());
        if (!payrollMonth.isBefore(currentMonth)) {
            throw new BadRequestException(
                    "Chỉ được chốt bảng lương sau khi kết thúc tháng "
                            + record.getMonth() + "/" + record.getYear());
        }

        Employee finalizer = currentUser.getEmployeeId() != null
                ? employeeRepository.findById(currentUser.getEmployeeId()).orElse(null)
                : null;
        AppUser finalizerUser = currentUser.getUserId() != null
                ? appUserRepository.findById(currentUser.getUserId()).orElse(null)
                : null;

        record.setStatus(PayrollStatus.FINALIZED);
        record.setFinalizedBy(finalizer);
        record.setFinalizedByUser(finalizerUser);
        record.setFinalizedAt(LocalDateTime.now(clock));

        PayrollRecord saved = payrollRecordRepository.save(record);
        notificationService.notifyPayrollFinalized(saved);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public PayrollResponse getMyFinalizedPayroll(Integer year, Integer month) {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        YearMonth yearMonth = resolveYearMonth(year, month);

        if (currentUser.getEmployeeId() == null) {
            throw new ResourceNotFoundException(
                    "Không tìm thấy phiếu lương đã chốt cho tháng "
                            + yearMonth.getMonthValue() + "/" + yearMonth.getYear());
        }

        PayrollRecord record = payrollRecordRepository
                .findByEmployeeIdAndYearAndMonthAndStatus(
                        currentUser.getEmployeeId(),
                        yearMonth.getYear(),
                        yearMonth.getMonthValue(),
                        PayrollStatus.FINALIZED)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Chưa có phiếu lương đã chốt cho tháng "
                                + yearMonth.getMonthValue() + "/" + yearMonth.getYear()));

        return toResponse(record);
    }

    private boolean isEligibleForMonth(Employee emp, LocalDate monthStart, LocalDate monthEnd) {
        if (emp.getHireDate() == null || emp.getHireDate().isAfter(monthEnd)) {
            return false;
        }
        if (emp.getStatus() == EmployeeStatus.RESIGNED) {
            return emp.getResignedDate() != null && !emp.getResignedDate().isBefore(monthStart);
        }
        return true;
    }

    private int countWeekdays(LocalDate start, LocalDate end) {
        int count = 0;
        LocalDate cursor = start;
        while (!cursor.isAfter(end)) {
            if (!isWeekend(cursor)) {
                count++;
            }
            cursor = cursor.plusDays(1);
        }
        return count;
    }

    private boolean isWeekend(LocalDate date) {
        DayOfWeek dow = date.getDayOfWeek();
        return dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY;
    }

    private YearMonth resolveYearMonth(Integer year, Integer month) {
        LocalDate today = ZonedDateTime.now(clock).toLocalDate();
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

    private PayrollRecord getRecordOrThrow(Long id) {
        return payrollRecordRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy bảng lương với id: " + id));
    }

    private boolean isFinalizedInDb(Long id) {
        if (id == null) {
            return false;
        }
        return entityManager.createQuery(
                "SELECT pr.status FROM PayrollRecord pr WHERE pr.id = :id",
                PayrollStatus.class)
                .setParameter("id", id)
                .getResultStream()
                .findFirst()
                .map(st -> st == PayrollStatus.FINALIZED)
                .orElse(false);
    }

    private PayrollResponse toResponse(PayrollRecord record) {
        Employee emp = record.getEmployee();
        Employee finalizer = record.getFinalizedBy();
        AppUser finalizerUser = record.getFinalizedByUser();
        String finalizedByName = finalizer != null
                ? finalizer.getFullName()
                : (finalizerUser != null ? finalizerUser.resolveDisplayName() : null);
        return new PayrollResponse(
                record.getId(),
                emp.getId(),
                emp.getEmployeeCode(),
                emp.getFullName(),
                emp.getDepartment().getId(),
                emp.getDepartment().getName(),
                emp.getPosition().getName(),
                emp.getStatus(),
                record.getYear(),
                record.getMonth(),
                record.getBaseSalary(),
                record.getStandardWorkingDays(),
                record.getPaidDays(),
                record.getWorkedDays(),
                record.getPaidLeaveDays(),
                record.getHolidayDays(),
                record.getUnpaidLeaveDays(),
                record.getWeekendWorkDays(),
                record.getStandardWorkingMinutes(),
                record.getWorkedRegularMinutes(),
                record.getPaidRegularMinutes(),
                record.getPaidLeaveMinutes(),
                record.getUnpaidLeaveMinutes(),
                record.getOvertimeMinutes(),
                record.getOvertimePay(),
                record.getAllowance(),
                record.getBonus(),
                record.getDeduction(),
                record.getGrossPay(),
                record.getNetPay(),
                record.getStatus(),
                finalizer != null ? finalizer.getId() : null,
                finalizedByName,
                record.getFinalizedAt(),
                record.getCreatedAt(),
                record.getUpdatedAt());
    }
}
