package com.company.employeemanagement.service;

import com.company.employeemanagement.config.AttendanceConfig.AttendanceProperties;
import com.company.employeemanagement.dto.LeaveBulkApproveItemResult;
import com.company.employeemanagement.dto.LeaveBulkApproveRequest;
import com.company.employeemanagement.dto.LeaveBulkApproveResponse;
import com.company.employeemanagement.dto.LeaveCreateRequest;
import com.company.employeemanagement.dto.LeaveRequestResponse;
import com.company.employeemanagement.dto.LeaveReviewRequest;
import com.company.employeemanagement.dto.MyLeaveResponse;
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
import com.company.employeemanagement.entity.Role;
import com.company.employeemanagement.exception.BadRequestException;
import com.company.employeemanagement.exception.DuplicateResourceException;
import com.company.employeemanagement.exception.ResourceNotFoundException;
import com.company.employeemanagement.repository.AppUserRepository;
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
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

@Service
@Transactional
public class LeaveService {

    public static final int ANNUAL_LEAVE_QUOTA = 12;
    private static final List<LeaveStatus> ACTIVE_REQUEST_STATUSES =
            List.of(LeaveStatus.PENDING, LeaveStatus.APPROVED);
    private static final List<LeaveType> ANNUAL_QUOTA_LEAVE_TYPES =
            List.of(LeaveType.ANNUAL, LeaveType.EMERGENCY);

    private final LeaveRequestRepository leaveRequestRepository;
    private final EmployeeRepository employeeRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final HolidayRepository holidayRepository;
    private final AppUserRepository appUserRepository;
    private final AttendanceProperties properties;
    private final AttendanceService attendanceService;
    private final NotificationService notificationService;
    private final Clock clock;
    private final TransactionTemplate requiresNewTx;

    public LeaveService(
            LeaveRequestRepository leaveRequestRepository,
            EmployeeRepository employeeRepository,
            AttendanceRecordRepository attendanceRecordRepository,
            HolidayRepository holidayRepository,
            AppUserRepository appUserRepository,
            AttendanceProperties properties,
            AttendanceService attendanceService,
            NotificationService notificationService,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.leaveRequestRepository = leaveRequestRepository;
        this.employeeRepository = employeeRepository;
        this.attendanceRecordRepository = attendanceRecordRepository;
        this.holidayRepository = holidayRepository;
        this.appUserRepository = appUserRepository;
        this.properties = properties;
        this.attendanceService = attendanceService;
        this.notificationService = notificationService;
        this.clock = clock;
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public LeaveBulkApproveResponse bulkApproveLeaves(LeaveBulkApproveRequest request) {
        if (request == null || request.ids() == null || request.ids().isEmpty()) {
            throw new BadRequestException("Danh sách đơn nghỉ phép không được để trống");
        }
        if (request.ids().size() > LeaveBulkApproveRequest.MAX_IDS) {
            throw new BadRequestException("Chỉ được duyệt tối đa 100 đơn nghỉ phép mỗi lần");
        }
        Set<Long> uniqueIds = new LinkedHashSet<>();
        for (Long id : request.ids()) {
            if (id != null) {
                uniqueIds.add(id);
            }
        }
        if (uniqueIds.isEmpty()) {
            throw new BadRequestException("Danh sách đơn nghỉ phép không được để trống");
        }

        LeaveReviewRequest reviewRequest = new LeaveReviewRequest(request.reviewNote());
        List<LeaveBulkApproveItemResult> results = new ArrayList<>(uniqueIds.size());
        int succeeded = 0;
        int failed = 0;

        for (Long id : uniqueIds) {
            try {
                LeaveRequestResponse approved = requiresNewTx.execute(status -> approveLeave(id, reviewRequest));
                results.add(new LeaveBulkApproveItemResult(id, true, "Đã duyệt đơn nghỉ phép", approved));
                succeeded++;
            } catch (AccessDeniedException | ResourceNotFoundException | BadRequestException | DuplicateResourceException ex) {
                results.add(new LeaveBulkApproveItemResult(id, false, ex.getMessage(), null));
                failed++;
            } catch (RuntimeException ex) {
                String message = StringUtils.hasText(ex.getMessage())
                        ? ex.getMessage()
                        : "Không thể duyệt đơn nghỉ phép";
                results.add(new LeaveBulkApproveItemResult(id, false, message, null));
                failed++;
            }
        }

        return new LeaveBulkApproveResponse(results.size(), succeeded, failed, results);
    }

    public LeaveRequestResponse createLeave(LeaveCreateRequest request) {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        if (currentUser.getRole() == Role.ADMIN) {
            throw new AccessDeniedException("Quản trị viên không thể gửi đơn nghỉ phép");
        }

        Employee employee = getEmployeeOrThrow(currentUser.getEmployeeId());
        if (employee.getStatus() != EmployeeStatus.ACTIVE) {
            throw new AccessDeniedException("Nhân viên đã nghỉ việc không thể gửi đơn nghỉ phép");
        }

        LocalDate today = currentDate();
        LocalDate startDate = request.startDate();
        LocalDate endDate = request.endDate();

        if (startDate.isBefore(today)) {
            throw new BadRequestException("Ngày bắt đầu nghỉ phải từ hôm nay trở đi");
        }
        if (endDate.isBefore(startDate)) {
            throw new BadRequestException("Ngày kết thúc không được nhỏ hơn ngày bắt đầu");
        }
        if (startDate.getYear() != endDate.getYear()) {
            throw new BadRequestException("Đơn nghỉ phép không được vắt qua hai năm khác nhau");
        }

        LeaveType leaveType = request.leaveType();
        LeaveDurationType durationType = resolveDurationType(request);

        List<LocalDate> workdays = collectWorkingDays(startDate, endDate);
        if (workdays.isEmpty()) {
            throw new BadRequestException(
                    "Khoảng thời gian nghỉ phải có ít nhất 1 ngày làm việc (không tính cuối tuần và ngày lễ)");
        }

        int standardMinutes = properties.getStandardMinutesPerDay();
        LocalTime startTime = null;
        LocalTime endTime = null;
        int days;
        int leaveMinutes;

        if (durationType == LeaveDurationType.FULL_DAY) {
            List<LeaveRequest> overlapping = leaveRequestRepository.findOverlappingActive(
                    employee.getId(), ACTIVE_REQUEST_STATUSES, startDate, endDate, null);
            if (!overlapping.isEmpty()) {
                throw new DuplicateResourceException(
                        "Khoảng thời gian nghỉ bị trùng với đơn nghỉ phép đang chờ duyệt hoặc đã duyệt");
            }
            ensureNoActualAttendance(employee.getId(), startDate, endDate, workdays);
            days = workdays.size();
            leaveMinutes = days * standardMinutes;
        } else {
            if (!startDate.equals(endDate)) {
                throw new BadRequestException("Đơn nghỉ theo giờ chỉ áp dụng trong cùng 1 ngày");
            }
            ResolvedHourlyRange range = resolveAndValidateHourlyRange(leaveType, request.startTime(), request.endTime());
            startTime = range.startTime();
            endTime = range.endTime();
            leaveMinutes = range.leaveMinutes();

            attendanceRecordRepository.findByEmployeeIdAndWorkDate(employee.getId(), startDate)
                    .ifPresent(existing -> {
                        if (existing.getStatus() == AttendanceStatus.ON_LEAVE) {
                            throw new DuplicateResourceException("Ngày này đã được ghi nhận nghỉ phép cả ngày");
                        }
                        if (leaveMinutes == standardMinutes) {
                            throw new DuplicateResourceException(
                                    "Trong khoảng thời gian này đã có bản ghi chấm công đi làm thực tế");
                        }
                    });

            validateHourlyOverlapAndDailyCap(
                    employee.getId(), leaveType, startDate, startTime, endTime, leaveMinutes, null);
            days = (leaveMinutes == standardMinutes) ? 1 : 0;
        }

        if (ANNUAL_QUOTA_LEAVE_TYPES.contains(leaveType)) {
            int year = startDate.getYear();
            int quotaMinutes = ANNUAL_LEAVE_QUOTA * standardMinutes;
            int usedMinutes = sumAnnualMinutes(employee.getId(), year, List.of(LeaveStatus.APPROVED));
            int pendingMinutes = sumAnnualMinutes(employee.getId(), year, List.of(LeaveStatus.PENDING));
            int availableMinutes = quotaMinutes - usedMinutes - pendingMinutes;
            if (leaveMinutes > availableMinutes) {
                throw new BadRequestException(
                        "Số giờ phép năm còn lại không đủ (khả dụng: "
                                + formatMinutesVietnamese(Math.max(0, availableMinutes)) + ")");
            }
        }

        LeaveRequest leaveRequest = new LeaveRequest();
        leaveRequest.setEmployee(employee);
        leaveRequest.setLeaveType(leaveType);
        leaveRequest.setDurationType(durationType);
        leaveRequest.setStartDate(startDate);
        leaveRequest.setEndDate(endDate);
        leaveRequest.setStartTime(startTime);
        leaveRequest.setEndTime(endTime);
        leaveRequest.setDays(days);
        leaveRequest.setLeaveMinutes(leaveMinutes);
        leaveRequest.setReason(request.reason().trim());
        leaveRequest.setStatus(LeaveStatus.PENDING);

        LeaveRequest saved = leaveRequestRepository.save(leaveRequest);
        notificationService.notifyManagersOfPendingLeave(saved);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public MyLeaveResponse getMyLeaves(LeaveStatus status, LeaveType leaveType, Pageable pageable) {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        Long employeeId = currentUser.getEmployeeId();
        if (employeeId == null) {
            throw new BadRequestException("Tài khoản quản trị hệ thống không sử dụng chức năng nghỉ phép cá nhân");
        }
        int currentYear = currentDate().getYear();
        int standardMinutes = properties.getStandardMinutesPerDay();

        int annualQuotaMinutes = ANNUAL_LEAVE_QUOTA * standardMinutes;
        int usedAnnualMinutes = sumAnnualMinutes(employeeId, currentYear, List.of(LeaveStatus.APPROVED));
        int pendingAnnualMinutes = sumAnnualMinutes(employeeId, currentYear, List.of(LeaveStatus.PENDING));
        int remainingAnnualMinutes = Math.max(0, annualQuotaMinutes - usedAnnualMinutes);
        int availableAnnualMinutes = Math.max(0, annualQuotaMinutes - usedAnnualMinutes - pendingAnnualMinutes);

        int usedAnnualDays = usedAnnualMinutes / standardMinutes;
        int pendingAnnualDays = pendingAnnualMinutes / standardMinutes;
        int remainingAnnualDays = remainingAnnualMinutes / standardMinutes;
        int availableAnnualDays = availableAnnualMinutes / standardMinutes;

        Page<LeaveRequestResponse> requests = leaveRequestRepository
                .findByEmployee(employeeId, status, leaveType, pageable)
                .map(this::toResponse);

        return new MyLeaveResponse(
                currentYear,
                ANNUAL_LEAVE_QUOTA,
                usedAnnualDays,
                pendingAnnualDays,
                remainingAnnualDays,
                availableAnnualDays,
                annualQuotaMinutes,
                usedAnnualMinutes,
                pendingAnnualMinutes,
                remainingAnnualMinutes,
                availableAnnualMinutes,
                requests);
    }

    @Transactional(readOnly = true)
    public Page<LeaveRequestResponse> searchLeaves(
            Long departmentId,
            LeaveStatus status,
            LeaveType leaveType,
            String keyword,
            Pageable pageable) {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        if (currentUser.getRole() == Role.EMPLOYEE) {
            throw new AccessDeniedException("Nhân viên không có quyền xem danh sách đơn nghỉ phép");
        }

        Long effectiveDepartmentId = departmentId;
        if (currentUser.getRole() == Role.MANAGER) {
            if (departmentId != null && !departmentId.equals(currentUser.getDepartmentId())) {
                throw new AccessDeniedException("Quản lý chỉ được xem đơn nghỉ phép thuộc phòng ban của mình");
            }
            effectiveDepartmentId = currentUser.getDepartmentId();
        }

        String normalizedKeyword = StringUtils.hasText(keyword) ? keyword.trim() : null;
        return leaveRequestRepository
                .search(effectiveDepartmentId, status, leaveType, normalizedKeyword, pageable)
                .map(this::toResponse);
    }

    public LeaveRequestResponse approveLeave(Long id, LeaveReviewRequest request) {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        LeaveRequest leaveRequest = getLeaveRequestOrThrow(id);
        validateCanReview(currentUser, leaveRequest);

        if (leaveRequest.getStatus() != LeaveStatus.PENDING) {
            throw new BadRequestException("Chỉ có thể duyệt đơn đang ở trạng thái Chờ duyệt");
        }

        Employee target = leaveRequest.getEmployee();
        if (target.getStatus() != EmployeeStatus.ACTIVE) {
            throw new BadRequestException("Nhân viên đã nghỉ việc, không thể duyệt đơn nghỉ phép");
        }

        List<LocalDate> workdays = collectWorkingDays(leaveRequest.getStartDate(), leaveRequest.getEndDate());
        if (workdays.isEmpty()) {
            throw new BadRequestException(
                    "Khoảng thời gian nghỉ không còn ngày làm việc hợp lệ (trùng cuối tuần hoặc ngày lễ)");
        }

        int standardMinutes = properties.getStandardMinutesPerDay();
        boolean isHourly = leaveRequest.getDurationType() == LeaveDurationType.HOURLY;

        if (!isHourly) {
            List<LeaveRequest> overlapping = leaveRequestRepository.findOverlappingActive(
                    target.getId(),
                    ACTIVE_REQUEST_STATUSES,
                    leaveRequest.getStartDate(),
                    leaveRequest.getEndDate(),
                    leaveRequest.getId());
            if (!overlapping.isEmpty()) {
                throw new DuplicateResourceException(
                        "Khoảng thời gian nghỉ bị trùng với đơn nghỉ phép khác của nhân viên");
            }
            leaveRequest.setDays(workdays.size());
            leaveRequest.setLeaveMinutes(workdays.size() * standardMinutes);
            ensureNoActualAttendance(target.getId(), leaveRequest.getStartDate(), leaveRequest.getEndDate(), workdays);
        } else {
            validateHourlyOverlapAndDailyCap(
                    target.getId(),
                    leaveRequest.getLeaveType(),
                    leaveRequest.getStartDate(),
                    leaveRequest.getStartTime(),
                    leaveRequest.getEndTime(),
                    leaveRequest.getLeaveMinutes(),
                    leaveRequest.getId());
        }

        if (ANNUAL_QUOTA_LEAVE_TYPES.contains(leaveRequest.getLeaveType())) {
            int year = leaveRequest.getStartDate().getYear();
            int quotaMinutes = ANNUAL_LEAVE_QUOTA * standardMinutes;
            int usedMinutes = sumAnnualMinutes(target.getId(), year, List.of(LeaveStatus.APPROVED));
            if (usedMinutes + leaveRequest.getLeaveMinutes() > quotaMinutes) {
                throw new BadRequestException("Số giờ phép năm còn lại của nhân viên không đủ để duyệt đơn này");
            }
        }

        Employee reviewer = currentUser.getEmployeeId() != null
                ? getEmployeeOrThrow(currentUser.getEmployeeId())
                : null;
        AppUser reviewerUser = currentUser.getUserId() != null
                ? appUserRepository.findById(currentUser.getUserId()).orElse(null)
                : null;
        leaveRequest.setStatus(LeaveStatus.APPROVED);
        leaveRequest.setReviewer(reviewer);
        leaveRequest.setReviewerUser(reviewerUser);
        leaveRequest.setReviewNote(normalizeNullable(request != null ? request.reviewNote() : null));

        if (!isHourly) {
            LeaveRequest saved = leaveRequestRepository.save(leaveRequest);
            syncAttendanceOnLeave(saved, workdays);
            notificationService.markPendingLeaveNotificationsRead(saved.getId());
            notificationService.notifyLeaveApproved(saved);
            return toResponse(saved);
        }

        LocalDate targetDate = leaveRequest.getStartDate();
        int approvedMinutesOnDay = leaveRequestRepository
                .findApprovedHourlyByEmployeeAndDate(target.getId(), targetDate)
                .stream()
                .filter(lr -> !lr.getId().equals(leaveRequest.getId()))
                .mapToInt(LeaveRequest::getLeaveMinutes)
                .sum()
                + leaveRequest.getLeaveMinutes();

        if (approvedMinutesOnDay >= standardMinutes) {
            ensureNoActualAttendance(target.getId(), targetDate, targetDate, List.of(targetDate));
            LeaveRequest saved = leaveRequestRepository.saveAndFlush(leaveRequest);
            syncAttendanceOnLeave(saved, List.of(targetDate));
            notificationService.markPendingLeaveNotificationsRead(saved.getId());
            notificationService.notifyLeaveApproved(saved);
            return toResponse(saved);
        }

        LeaveRequest saved = leaveRequestRepository.saveAndFlush(leaveRequest);
        attendanceService.recalculateAttendanceForDate(target.getId(), targetDate);
        notificationService.markPendingLeaveNotificationsRead(saved.getId());
        notificationService.notifyLeaveApproved(saved);
        return toResponse(saved);
    }

    public LeaveRequestResponse rejectLeave(Long id, LeaveReviewRequest request) {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        LeaveRequest leaveRequest = getLeaveRequestOrThrow(id);
        validateCanReview(currentUser, leaveRequest);

        if (leaveRequest.getStatus() != LeaveStatus.PENDING) {
            throw new BadRequestException("Chỉ có thể từ chối đơn đang ở trạng thái Chờ duyệt");
        }

        Employee reviewer = currentUser.getEmployeeId() != null
                ? getEmployeeOrThrow(currentUser.getEmployeeId())
                : null;
        AppUser reviewerUser = currentUser.getUserId() != null
                ? appUserRepository.findById(currentUser.getUserId()).orElse(null)
                : null;
        leaveRequest.setStatus(LeaveStatus.REJECTED);
        leaveRequest.setReviewer(reviewer);
        leaveRequest.setReviewerUser(reviewerUser);
        leaveRequest.setReviewNote(normalizeNullable(request != null ? request.reviewNote() : null));

        LeaveRequest saved = leaveRequestRepository.save(leaveRequest);
        notificationService.markPendingLeaveNotificationsRead(saved.getId());
        notificationService.notifyLeaveRejected(saved);
        return toResponse(saved);
    }

    public LeaveRequestResponse cancelLeave(Long id) {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        LeaveRequest leaveRequest = getLeaveRequestOrThrow(id);
        Employee target = leaveRequest.getEmployee();

        boolean isOwner = target.getId().equals(currentUser.getEmployeeId());
        boolean isAdmin = currentUser.getRole() == Role.ADMIN;
        Role targetRole = target.getUser() != null ? target.getUser().getRole() : Role.EMPLOYEE;
        boolean isSameDeptManager = currentUser.getRole() == Role.MANAGER
                && target.getDepartment().getId().equals(currentUser.getDepartmentId())
                && targetRole == Role.EMPLOYEE;

        if (leaveRequest.getStatus() == LeaveStatus.PENDING) {
            if (!isOwner) {
                throw new AccessDeniedException("Chỉ người tạo đơn mới được hủy đơn đang chờ duyệt");
            }
            leaveRequest.setStatus(LeaveStatus.CANCELLED);
            LeaveRequest saved = leaveRequestRepository.save(leaveRequest);
            notificationService.markPendingLeaveNotificationsRead(saved.getId());
            return toResponse(saved);
        }

        if (leaveRequest.getStatus() == LeaveStatus.APPROVED) {
            if (!(isOwner || isAdmin || isSameDeptManager)) {
                throw new AccessDeniedException("Bạn không có quyền hủy đơn nghỉ phép này");
            }
            ZonedDateTime now = ZonedDateTime.now(clock);
            LocalDate today = now.toLocalDate();
            LocalTime nowTime = now.toLocalTime();
            boolean isHourly = leaveRequest.getDurationType() == LeaveDurationType.HOURLY;

            if (!isHourly) {
                if (!leaveRequest.getStartDate().isAfter(today)) {
                    throw new BadRequestException(
                            "Chỉ có thể hủy đơn đã duyệt khi ngày bắt đầu nghỉ chưa tới (sau hôm nay)");
                }
                removeAttendanceOnLeave(target.getId(), leaveRequest.getStartDate(), leaveRequest.getEndDate());
                leaveRequest.setStatus(LeaveStatus.CANCELLED);
                return toResponse(leaveRequestRepository.save(leaveRequest));
            }

            boolean canCancelHourly = leaveRequest.getStartDate().isAfter(today)
                    || (leaveRequest.getStartDate().isEqual(today)
                            && leaveRequest.getStartTime() != null
                            && nowTime.isBefore(leaveRequest.getStartTime()));
            if (!canCancelHourly) {
                throw new BadRequestException(
                        "Chỉ có thể hủy đơn đã duyệt trước thời điểm bắt đầu nghỉ");
            }

            leaveRequest.setStatus(LeaveStatus.CANCELLED);
            LeaveRequest saved = leaveRequestRepository.saveAndFlush(leaveRequest);
            LocalDate targetDate = leaveRequest.getStartDate();
            attendanceRecordRepository.findByEmployeeIdAndWorkDate(target.getId(), targetDate)
                    .ifPresent(rec -> {
                        if (rec.getStatus() == AttendanceStatus.ON_LEAVE) {
                            if (!isWeekend(targetDate)) {
                                attendanceRecordRepository.delete(rec);
                            }
                        } else {
                            attendanceService.recalculateAttendanceForDate(target.getId(), targetDate);
                        }
                    });
            return toResponse(saved);
        }

        throw new BadRequestException("Đơn nghỉ phép đã ở trạng thái kết thúc, không thể hủy");
    }

    public void cancelLeavesOnResignation(Long employeeId, LocalDate resignedDate) {
        List<LeaveRequest> activeLeaves =
                leaveRequestRepository.findByEmployeeIdAndStatusIn(employeeId, ACTIVE_REQUEST_STATUSES);
        for (LeaveRequest lr : activeLeaves) {
            if (lr.getStatus() == LeaveStatus.PENDING) {
                lr.setStatus(LeaveStatus.CANCELLED);
                leaveRequestRepository.save(lr);
                notificationService.markPendingLeaveNotificationsRead(lr.getId());
            } else if (lr.getStatus() == LeaveStatus.APPROVED
                    && resignedDate != null
                    && lr.getEndDate().isAfter(resignedDate)) {
                lr.setStatus(LeaveStatus.CANCELLED);
                leaveRequestRepository.save(lr);
                LocalDate removeFrom = lr.getStartDate().isAfter(resignedDate)
                        ? lr.getStartDate()
                        : resignedDate.plusDays(1);
                removeAttendanceOnLeave(employeeId, removeFrom, lr.getEndDate());
            }
        }
    }

    private void validateCanReview(CustomUserDetails currentUser, LeaveRequest leaveRequest) {
        if (currentUser.getRole() == Role.EMPLOYEE) {
            throw new AccessDeniedException("Nhân viên không có quyền duyệt hoặc từ chối đơn nghỉ phép");
        }
        Employee target = leaveRequest.getEmployee();
        if (target.getId().equals(currentUser.getEmployeeId())) {
            throw new AccessDeniedException("Không thể tự duyệt hoặc từ chối đơn nghỉ phép của chính mình");
        }
        if (currentUser.getRole() == Role.MANAGER) {
            if (!target.getDepartment().getId().equals(currentUser.getDepartmentId())) {
                throw new AccessDeniedException(
                        "Quản lý chỉ được xử lý đơn nghỉ phép của nhân viên thuộc phòng ban của mình");
            }
            Role targetRole = target.getUser() != null ? target.getUser().getRole() : Role.EMPLOYEE;
            if (targetRole != Role.EMPLOYEE) {
                throw new AccessDeniedException("Chỉ Admin mới có quyền duyệt đơn nghỉ phép của Quản lý");
            }
        }
    }

    private void ensureNoActualAttendance(
            Long employeeId, LocalDate startDate, LocalDate endDate, List<LocalDate> workdays) {
        List<AttendanceRecord> existing = attendanceRecordRepository
                .findByEmployeeIdAndWorkDateBetweenOrderByWorkDateAsc(employeeId, startDate, endDate);
        Set<LocalDate> workingSet = new HashSet<>(workdays);
        boolean hasActualWork = existing.stream()
                .anyMatch(record -> workingSet.contains(record.getWorkDate())
                        && record.getStatus() != AttendanceStatus.ON_LEAVE);
        if (hasActualWork) {
            throw new DuplicateResourceException(
                    "Trong khoảng thời gian này đã có bản ghi chấm công đi làm thực tế");
        }
    }

    private void syncAttendanceOnLeave(LeaveRequest leaveRequest, List<LocalDate> workdays) {
        Employee employee = leaveRequest.getEmployee();
        String note = buildAttendanceNote(leaveRequest);
        for (LocalDate workDate : workdays) {
            AttendanceRecord record = attendanceRecordRepository
                    .findByEmployeeIdAndWorkDate(employee.getId(), workDate)
                    .orElseGet(() -> {
                        AttendanceRecord created = new AttendanceRecord();
                        created.setEmployee(employee);
                        created.setWorkDate(workDate);
                        return created;
                    });
            record.setCheckInTime(null);
            record.setCheckOutTime(null);
            record.setStatus(AttendanceStatus.ON_LEAVE);
            record.setLateMinutes(0);
            record.setEarlyLeaveMinutes(0);
            record.setWorkMinutes(0);
            record.setRegularMinutes(0);
            record.setOvertimeMinutes(0);
            record.setManualAdjusted(false);
            record.setAdjustedBy(null);
            record.setAdjustedByUser(null);
            record.setNote(note);
            attendanceRecordRepository.save(record);
        }
    }

    private void removeAttendanceOnLeave(Long employeeId, LocalDate startDate, LocalDate endDate) {
        List<AttendanceRecord> records = attendanceRecordRepository
                .findByEmployeeIdAndWorkDateBetweenOrderByWorkDateAsc(employeeId, startDate, endDate);
        List<AttendanceRecord> toDelete = records.stream()
                .filter(r -> !isWeekend(r.getWorkDate()) && r.getStatus() == AttendanceStatus.ON_LEAVE)
                .toList();
        if (!toDelete.isEmpty()) {
            attendanceRecordRepository.deleteAll(toDelete);
        }
    }

    private int sumAnnualMinutes(Long employeeId, int year, List<LeaveStatus> statuses) {
        LocalDate yearStart = LocalDate.of(year, 1, 1);
        LocalDate yearEnd = LocalDate.of(year, 12, 31);
        return leaveRequestRepository.sumMinutesByEmployeeAndTypesAndStatusInYear(
                employeeId, ANNUAL_QUOTA_LEAVE_TYPES, statuses, yearStart, yearEnd);
    }

    private LeaveDurationType resolveDurationType(LeaveCreateRequest request) {
        LeaveType leaveType = request.leaveType();
        if (leaveType == LeaveType.LATE_ARRIVAL
                || leaveType == LeaveType.EARLY_DEPARTURE
                || leaveType == LeaveType.EMERGENCY) {
            if (request.durationType() == LeaveDurationType.FULL_DAY) {
                throw new BadRequestException(
                        "Đơn xin đi muộn, về sớm và nghỉ khẩn cấp chỉ hỗ trợ theo giờ trong ngày");
            }
            return LeaveDurationType.HOURLY;
        }
        if (request.durationType() == LeaveDurationType.HOURLY
                || request.startTime() != null
                || request.endTime() != null) {
            throw new BadRequestException("Nghỉ phép năm, nghỉ ốm và nghỉ không lương chỉ hỗ trợ nghỉ theo ngày");
        }
        return LeaveDurationType.FULL_DAY;
    }

    private ResolvedHourlyRange resolveAndValidateHourlyRange(
            LeaveType leaveType, LocalTime reqStartTime, LocalTime reqEndTime) {
        LocalTime workStart = properties.getWorkStart();
        LocalTime workEnd = properties.getWorkEnd();
        int standardMinutes = properties.getStandardMinutesPerDay();

        LocalTime rawStart = reqStartTime != null ? reqStartTime.truncatedTo(ChronoUnit.MINUTES) : null;
        LocalTime rawEnd = reqEndTime != null ? reqEndTime.truncatedTo(ChronoUnit.MINUTES) : null;

        LocalTime effectiveStart;
        LocalTime effectiveEnd;

        if (leaveType == LeaveType.LATE_ARRIVAL) {
            if (rawStart != null && !rawStart.equals(workStart)) {
                throw new BadRequestException("Đơn xin đi muộn phải bắt đầu từ giờ vào làm (" + workStart + ")");
            }
            effectiveStart = workStart;
            effectiveEnd = rawEnd;
            if (effectiveEnd == null || !effectiveEnd.isAfter(workStart) || !effectiveEnd.isBefore(workEnd)) {
                throw new BadRequestException(
                        "Giờ dự kiến vào làm phải sau " + workStart + " và trước " + workEnd);
            }
        } else if (leaveType == LeaveType.EARLY_DEPARTURE) {
            if (rawEnd != null && !rawEnd.equals(workEnd)) {
                throw new BadRequestException("Đơn xin về sớm phải kết thúc ở giờ tan làm (" + workEnd + ")");
            }
            effectiveStart = rawStart;
            effectiveEnd = workEnd;
            if (effectiveStart == null || !effectiveStart.isAfter(workStart) || !effectiveStart.isBefore(workEnd)) {
                throw new BadRequestException(
                        "Giờ dự kiến về sớm phải sau " + workStart + " và trước " + workEnd);
            }
        } else {
            if (rawStart == null || rawEnd == null || !rawEnd.isAfter(rawStart)) {
                throw new BadRequestException("Khung giờ nghỉ không hợp lệ (giờ kết thúc phải sau giờ bắt đầu)");
            }
            if (rawStart.isBefore(workStart) || rawEnd.isAfter(workEnd)) {
                throw new BadRequestException(
                        "Khung giờ nghỉ phải nằm trong giờ hành chính (" + workStart + " - " + workEnd + ")");
            }
            effectiveStart = rawStart;
            effectiveEnd = rawEnd;
        }

        int leaveMinutes = calculateNetMinutesExcludingLunch(effectiveStart, effectiveEnd);
        if (leaveMinutes <= 0) {
            throw new BadRequestException("Thời lượng nghỉ phải lớn hơn 0 phút (không tính khung giờ nghỉ trưa)");
        }
        if ((leaveType == LeaveType.LATE_ARRIVAL || leaveType == LeaveType.EARLY_DEPARTURE)
                && leaveMinutes >= standardMinutes) {
            throw new BadRequestException("Thời lượng xin đi muộn / về sớm phải nhỏ hơn 1 ngày làm việc (8 giờ)");
        }
        if (leaveMinutes > standardMinutes) {
            throw new BadRequestException("Thời lượng nghỉ theo giờ không được vượt quá 8 giờ/ngày");
        }

        return new ResolvedHourlyRange(effectiveStart, effectiveEnd, leaveMinutes);
    }

    private void validateHourlyOverlapAndDailyCap(
            Long employeeId,
            LeaveType leaveType,
            LocalDate date,
            LocalTime startTime,
            LocalTime endTime,
            int leaveMinutes,
            Long excludeId) {
        List<LeaveRequest> sameDayActive = leaveRequestRepository.findOverlappingActive(
                employeeId, ACTIVE_REQUEST_STATUSES, date, date, excludeId);
        int existingMinutes = 0;
        boolean hasEmergency = leaveType == LeaveType.EMERGENCY;
        for (LeaveRequest lr : sameDayActive) {
            if (lr.getDurationType() == LeaveDurationType.FULL_DAY) {
                throw new DuplicateResourceException(
                        "Ngày này đã có đơn nghỉ phép cả ngày đang chờ duyệt hoặc đã duyệt");
            }
            if (lr.getStartTime() != null && lr.getEndTime() != null
                    && lr.getStartTime().isBefore(endTime)
                    && startTime.isBefore(lr.getEndTime())) {
                throw new DuplicateResourceException(
                        "Khung giờ xin nghỉ bị trùng với đơn khác trong ngày ("
                                + lr.getStartTime() + " - " + lr.getEndTime() + ")");
            }
            if (lr.getLeaveType() == LeaveType.EMERGENCY) {
                hasEmergency = true;
            }
            existingMinutes += lr.getLeaveMinutes();
        }
        int standardMinutes = properties.getStandardMinutesPerDay();
        if (hasEmergency) {
            if (existingMinutes + leaveMinutes > standardMinutes) {
                throw new BadRequestException("Tổng thời gian nghỉ theo giờ trong ngày không được vượt quá 8 giờ");
            }
        } else if (existingMinutes + leaveMinutes >= standardMinutes) {
            throw new BadRequestException("Tổng thời gian xin đi muộn và về sớm trong ngày phải nhỏ hơn 8 giờ");
        }
    }

    private int calculateNetMinutesExcludingLunch(LocalTime startTime, LocalTime endTime) {
        if (startTime == null || endTime == null || !endTime.isAfter(startTime)) {
            return 0;
        }
        long totalSeconds = Duration.between(startTime, endTime).getSeconds();
        LocalTime lunchStart = properties.getLunchStart();
        LocalTime lunchEnd = properties.getLunchEnd();
        long lunchOverlapSeconds = 0;
        if (lunchStart != null && lunchEnd != null && lunchEnd.isAfter(lunchStart)) {
            LocalTime overlapStart = startTime.isAfter(lunchStart) ? startTime : lunchStart;
            LocalTime overlapEnd = endTime.isBefore(lunchEnd) ? endTime : lunchEnd;
            if (overlapEnd.isAfter(overlapStart)) {
                lunchOverlapSeconds = Duration.between(overlapStart, overlapEnd).getSeconds();
            }
        }
        return (int) Math.max(0, (totalSeconds - lunchOverlapSeconds) / 60);
    }

    private String formatMinutesVietnamese(int minutes) {
        int hours = minutes / 60;
        int rem = minutes % 60;
        if (hours == 0) {
            return rem + " phút";
        }
        if (rem == 0) {
            return hours + " giờ";
        }
        return hours + " giờ " + rem + " phút";
    }

    private List<LocalDate> collectWorkingDays(LocalDate startDate, LocalDate endDate) {
        Set<LocalDate> holidays = holidayRepository
                .findByHolidayDateBetweenOrderByHolidayDateAsc(startDate, endDate)
                .stream()
                .map(Holiday::getHolidayDate)
                .collect(Collectors.toSet());
        List<LocalDate> days = new ArrayList<>();
        LocalDate cursor = startDate;
        while (!cursor.isAfter(endDate)) {
            if (!isWeekend(cursor) && !holidays.contains(cursor)) {
                days.add(cursor);
            }
            cursor = cursor.plusDays(1);
        }
        return days;
    }

    private boolean isWeekend(LocalDate date) {
        DayOfWeek dow = date.getDayOfWeek();
        return dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY;
    }

    private LocalDate currentDate() {
        return ZonedDateTime.now(clock).toLocalDate();
    }

    private Employee getEmployeeOrThrow(Long id) {
        return employeeRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy nhân viên với id: " + id));
    }

    private LeaveRequest getLeaveRequestOrThrow(Long id) {
        return leaveRequestRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn nghỉ phép với id: " + id));
    }

    private String normalizeNullable(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private String buildAttendanceNote(LeaveRequest leaveRequest) {
        String label = switch (leaveRequest.getLeaveType()) {
            case ANNUAL -> "Phép năm";
            case SICK -> "Nghỉ ốm";
            case UNPAID -> "Không lương";
            case LATE_ARRIVAL -> "Xin đi muộn";
            case EARLY_DEPARTURE -> "Xin về sớm";
            case EMERGENCY -> "Nghỉ khẩn cấp";
        };
        String raw = "Nghỉ phép (" + label + "): " + leaveRequest.getReason();
        return raw.length() > 255 ? raw.substring(0, 255) : raw;
    }

    private LeaveRequestResponse toResponse(LeaveRequest lr) {
        Employee emp = lr.getEmployee();
        Employee reviewer = lr.getReviewer();
        AppUser reviewerUser = lr.getReviewerUser();
        String reviewerName = reviewer != null
                ? reviewer.getFullName()
                : (reviewerUser != null ? reviewerUser.resolveDisplayName() : null);
        Role empRole = emp.getUser() != null ? emp.getUser().getRole() : null;
        return new LeaveRequestResponse(
                lr.getId(),
                emp.getId(),
                emp.getEmployeeCode(),
                emp.getFullName(),
                empRole,
                emp.getDepartment().getId(),
                emp.getDepartment().getName(),
                lr.getLeaveType(),
                lr.getDurationType(),
                lr.getStartDate(),
                lr.getEndDate(),
                lr.getStartTime(),
                lr.getEndTime(),
                lr.getDays(),
                lr.getLeaveMinutes(),
                lr.getReason(),
                lr.getStatus(),
                reviewer != null ? reviewer.getId() : null,
                reviewerName,
                lr.getReviewNote(),
                lr.getCreatedAt(),
                lr.getUpdatedAt());
    }

    private record ResolvedHourlyRange(LocalTime startTime, LocalTime endTime, int leaveMinutes) {
    }
}
