package com.company.employeemanagement.service;

import com.company.employeemanagement.dto.DashboardResponse;
import com.company.employeemanagement.dto.DepartmentHeadcountResponse;
import com.company.employeemanagement.entity.Department;
import com.company.employeemanagement.entity.EmployeeStatus;
import com.company.employeemanagement.entity.Role;
import com.company.employeemanagement.exception.BadRequestException;
import com.company.employeemanagement.repository.DepartmentRepository;
import com.company.employeemanagement.repository.EmployeeRepository;
import com.company.employeemanagement.security.CustomUserDetails;
import com.company.employeemanagement.security.SecurityUtils;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class DashboardService {

    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final Clock clock;

    public DashboardService(
            EmployeeRepository employeeRepository,
            DepartmentRepository departmentRepository,
            Clock clock) {
        this.employeeRepository = employeeRepository;
        this.departmentRepository = departmentRepository;
        this.clock = clock;
    }

    public DashboardResponse getDashboard(Integer year, Integer month) {
        LocalDate today = ZonedDateTime.now(clock).toLocalDate();
        int targetYear;
        Integer targetMonth;
        if (year == null && month == null) {
            targetYear = today.getYear();
            targetMonth = today.getMonthValue();
        } else if (year != null && month == null) {
            targetYear = year;
            targetMonth = null;
        } else if (year == null) {
            targetYear = today.getYear();
            targetMonth = month;
        } else {
            targetYear = year;
            targetMonth = month;
        }

        if (targetYear < 2000 || targetYear > 2100) {
            throw new BadRequestException("Năm không hợp lệ (2000 - 2100)");
        }
        if (targetMonth != null && (targetMonth < 1 || targetMonth > 12)) {
            throw new BadRequestException("Tháng không hợp lệ (1 - 12)");
        }

        LocalDate periodStart;
        LocalDate periodEnd;
        if (targetMonth == null) {
            periodStart = LocalDate.of(targetYear, 1, 1);
            periodEnd = LocalDate.of(targetYear, 12, 31);
        } else {
            YearMonth ym = YearMonth.of(targetYear, targetMonth);
            periodStart = ym.atDay(1);
            periodEnd = ym.atEndOfMonth();
        }

        long totalActive = employeeRepository.countByStatus(EmployeeStatus.ACTIVE);
        long totalResigned = employeeRepository.countByStatus(EmployeeStatus.RESIGNED);
        long newHires = employeeRepository.countByHireDateBetween(periodStart, periodEnd);
        long resignedInPeriod = employeeRepository.countByStatusAndResignedDateBetween(
                EmployeeStatus.RESIGNED, periodStart, periodEnd);
        long resignedWithoutDateCount = employeeRepository.countByStatusAndResignedDateIsNull(EmployeeStatus.RESIGNED);

        List<DepartmentHeadcountResponse> byDepartment = buildCompanyWideHeadcountByDepartment(totalActive);

        return new DashboardResponse(
                targetYear,
                targetMonth,
                totalActive,
                totalResigned,
                newHires,
                resignedInPeriod,
                resignedWithoutDateCount,
                byDepartment);
    }

    /**
     * Returns active headcount breakdown by department scoped to the current user's role.
     */
    public List<DepartmentHeadcountResponse> getActiveHeadcountByDepartment() {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        if (currentUser.getRole() == Role.EMPLOYEE) {
            throw new AccessDeniedException("Nhân viên không có quyền xem dashboard");
        }
        if (currentUser.getRole() == Role.MANAGER) {
            Long deptId = currentUser.getDepartmentId();
            long totalActive = employeeRepository.countByDepartmentIdAndStatus(deptId, EmployeeStatus.ACTIVE);
            String deptName = departmentRepository.findById(deptId)
                    .map(Department::getName)
                    .orElse(currentUser.getDepartmentName());
            return List.of(
                    new DepartmentHeadcountResponse(
                            deptId, deptName, totalActive, calculatePercent(totalActive, totalActive)));
        }
        long totalActive = employeeRepository.countByStatus(EmployeeStatus.ACTIVE);
        return buildCompanyWideHeadcountByDepartment(totalActive);
    }

    private List<DepartmentHeadcountResponse> buildCompanyWideHeadcountByDepartment(long totalActive) {
        Map<Long, Long> activeCounts = employeeRepository
                .countGroupedByDepartmentAndStatus(EmployeeStatus.ACTIVE)
                .stream()
                .collect(Collectors.toMap(row -> (Long) row[0], row -> (Long) row[1]));

        return departmentRepository
                .findByActiveTrue(Sort.by(Sort.Direction.ASC, "name"))
                .stream()
                .map(d -> {
                    long count = activeCounts.getOrDefault(d.getId(), 0L);
                    return new DepartmentHeadcountResponse(
                            d.getId(), d.getName(), count, calculatePercent(count, totalActive));
                })
                .sorted(Comparator.comparingLong(DepartmentHeadcountResponse::activeCount)
                        .reversed()
                        .thenComparing(DepartmentHeadcountResponse::departmentName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private double calculatePercent(long count, long total) {
        if (total <= 0) {
            return 0.0;
        }
        return BigDecimal.valueOf(count)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP)
                .doubleValue();
    }
}
