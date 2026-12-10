package com.company.employeemanagement.service;

import com.company.employeemanagement.config.AttendanceConfig.AttendanceProperties;
import com.company.employeemanagement.dto.NotificationListResponse;
import com.company.employeemanagement.dto.NotificationResponse;
import com.company.employeemanagement.entity.AppNotification;
import com.company.employeemanagement.entity.AppUser;
import com.company.employeemanagement.entity.AttendanceRecord;
import com.company.employeemanagement.entity.AttendanceStatus;
import com.company.employeemanagement.entity.Employee;
import com.company.employeemanagement.entity.EmployeeStatus;
import com.company.employeemanagement.entity.LeaveDurationType;
import com.company.employeemanagement.entity.LeaveRequest;
import com.company.employeemanagement.entity.LeaveStatus;
import com.company.employeemanagement.entity.LeaveType;
import com.company.employeemanagement.entity.NotificationType;
import com.company.employeemanagement.entity.PasswordResetRequest;
import com.company.employeemanagement.entity.PayrollRecord;
import com.company.employeemanagement.entity.Role;
import com.company.employeemanagement.exception.ResourceNotFoundException;
import com.company.employeemanagement.repository.AppNotificationRepository;
import com.company.employeemanagement.repository.AppUserRepository;
import com.company.employeemanagement.repository.AttendanceRecordRepository;
import com.company.employeemanagement.repository.HolidayRepository;
import com.company.employeemanagement.repository.LeaveRequestRepository;
import com.company.employeemanagement.security.SecurityUtils;
import java.text.NumberFormat;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@Transactional
public class NotificationService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final AppNotificationRepository notificationRepository;
    private final AppUserRepository appUserRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final HolidayRepository holidayRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final AttendanceProperties attendanceProperties;
    private final Clock clock;
    private final TransactionTemplate requiresNewTxTemplate;

    public NotificationService(
            AppNotificationRepository notificationRepository,
            AppUserRepository appUserRepository,
            AttendanceRecordRepository attendanceRecordRepository,
            HolidayRepository holidayRepository,
            LeaveRequestRepository leaveRequestRepository,
            AttendanceProperties attendanceProperties,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.notificationRepository = notificationRepository;
        this.appUserRepository = appUserRepository;
        this.attendanceRecordRepository = attendanceRecordRepository;
        this.holidayRepository = holidayRepository;
        this.leaveRequestRepository = leaveRequestRepository;
        this.attendanceProperties = attendanceProperties;
        this.clock = clock;
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.requiresNewTxTemplate = template;
    }

    public NotificationListResponse getMyNotifications(int limit) {
        Long userId = SecurityUtils.getCurrentUser().getUserId();
        AppUser user = appUserRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người dùng"));

        syncAttendanceRemindersForUser(user);

        int safeLimit = Math.min(Math.max(limit, 1), 100);
        long unreadCount = notificationRepository.countByRecipientUserIdAndReadFalse(userId);
        List<NotificationResponse> items = notificationRepository
                .findByRecipientUserIdOrderByCreatedAtDesc(userId, PageRequest.of(0, safeLimit))
                .stream()
                .map(this::toResponse)
                .toList();
        return new NotificationListResponse(unreadCount, items);
    }

    public NotificationResponse markAsRead(Long notificationId) {
        Long userId = SecurityUtils.getCurrentUser().getUserId();
        AppNotification notification = notificationRepository
                .findByIdAndRecipientUserId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông báo"));
        if (!notification.isRead()) {
            notification.setRead(true);
            notification.setReadAt(LocalDateTime.now(clock));
            notification = notificationRepository.save(notification);
        }
        return toResponse(notification);
    }

    public void markAllAsRead() {
        Long userId = SecurityUtils.getCurrentUser().getUserId();
        notificationRepository.markAllAsReadByRecipientUserId(userId, LocalDateTime.now(clock));
    }

    public void deleteNotification(Long notificationId) {
        Long userId = SecurityUtils.getCurrentUser().getUserId();
        AppNotification notification = notificationRepository
                .findByIdAndRecipientUserId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông báo"));
        notificationRepository.delete(notification);
    }

    public void markAttendanceReminderRead(Long employeeId, NotificationType type, LocalDate date) {
        appUserRepository.findByEmployeeId(employeeId).ifPresent(user -> {
            String dedupKey = type.name() + ":" + date;
            notificationRepository.findByRecipientUserIdAndDedupKey(user.getId(), dedupKey)
                    .ifPresent(existing -> {
                        if (!existing.isRead()) {
                            existing.setRead(true);
                            existing.setReadAt(LocalDateTime.now(clock));
                            notificationRepository.save(existing);
                        }
                    });
        });
    }

    public void upsertCalendarNoteNotification(Long userId, LocalDate workDate, String note) {
        AppUser user = appUserRepository.findById(userId).orElse(null);
        if (user == null) {
            return;
        }
        String dedupKey = NotificationType.CALENDAR_NOTE.name() + ":" + workDate;
        AppNotification notification = notificationRepository
                .findByRecipientUserIdAndDedupKey(userId, dedupKey)
                .orElseGet(AppNotification::new);

        notification.setRecipientUser(user);
        notification.setType(NotificationType.CALENDAR_NOTE);
        notification.setTitle("Ghi chú lịch chấm công (" + workDate + ")");
        notification.setMessage(note);
        notification.setLinkUrl("/attendance?date=" + workDate);
        notification.setDedupKey(dedupKey);
        notification.setRead(false);
        notification.setReadAt(null);
        notification.setCreatedAt(LocalDateTime.now(clock));
        notificationRepository.save(notification);
    }

    public void deleteCalendarNoteNotification(Long userId, LocalDate workDate) {
        String dedupKey = NotificationType.CALENDAR_NOTE.name() + ":" + workDate;
        notificationRepository.findByRecipientUserIdAndDedupKey(userId, dedupKey)
                .ifPresent(notificationRepository::delete);
    }

    public void notifyLeaveApproved(LeaveRequest leave) {
        if (leave == null || leave.getEmployee() == null) {
            return;
        }
        appUserRepository.findByEmployeeId(leave.getEmployee().getId()).ifPresent(user -> {
            if (!user.isEnabled()) {
                return;
            }
            String dedupKey = "LEAVE_APPROVED:" + leave.getId();
            createIfAbsent(
                    user,
                    NotificationType.LEAVE_APPROVED,
                    "Đơn nghỉ phép đã được duyệt",
                    "Đơn " + formatLeaveType(leave.getLeaveType()) + " (" + formatLeaveRange(leave)
                            + ") của bạn đã được duyệt.",
                    "/my-leave",
                    dedupKey);
        });
    }

    public void notifyLeaveRejected(LeaveRequest leave) {
        if (leave == null || leave.getEmployee() == null) {
            return;
        }
        appUserRepository.findByEmployeeId(leave.getEmployee().getId()).ifPresent(user -> {
            if (!user.isEnabled()) {
                return;
            }
            String dedupKey = "LEAVE_REJECTED:" + leave.getId();
            String baseMessage = "Đơn " + formatLeaveType(leave.getLeaveType()) + " (" + formatLeaveRange(leave)
                    + ") của bạn đã bị từ chối.";
            String note = leave.getReviewNote();
            String message = (note != null && !note.isBlank())
                    ? baseMessage + " Lý do: " + note.trim()
                    : baseMessage;
            if (message.length() > 500) {
                message = message.substring(0, 497) + "...";
            }
            createIfAbsent(
                    user,
                    NotificationType.LEAVE_REJECTED,
                    "Đơn nghỉ phép bị từ chối",
                    message,
                    "/my-leave",
                    dedupKey);
        });
    }

    public void markPendingLeaveNotificationsRead(Long leaveRequestId) {
        if (leaveRequestId == null) {
            return;
        }
        notificationRepository.markAsReadByDedupKeyPrefix(
                "LEAVE_PENDING:" + leaveRequestId + ":%",
                LocalDateTime.now(clock));
    }

    public void notifyAdminsOfPasswordResetRequest(PasswordResetRequest resetRequest) {
        if (resetRequest == null || resetRequest.getId() == null || resetRequest.getTargetUser() == null) {
            return;
        }
        AppUser targetUser = resetRequest.getTargetUser();
        String fullName = targetUser.resolveDisplayName();
        String code = (targetUser.getEmployee() != null && targetUser.getEmployee().getEmployeeCode() != null)
                ? targetUser.getEmployee().getEmployeeCode()
                : targetUser.getUsername();

        String title = "Yêu cầu đặt lại mật khẩu";
        String message = fullName + " (" + code + ") đã gửi yêu cầu đặt lại mật khẩu.";
        if (message.length() > 500) {
            message = message.substring(0, 497) + "...";
        }
        String dedupKey = "PWD_RESET:" + resetRequest.getId();

        for (AppUser admin : appUserRepository.findByRoleAndEnabledTrue(Role.ADMIN)) {
            if (admin.getId().equals(targetUser.getId())) {
                continue;
            }
            createIfAbsent(
                    admin,
                    NotificationType.PASSWORD_RESET_REQUEST,
                    title,
                    message,
                    "/password-requests",
                    dedupKey);
        }
    }

    public void markPasswordResetNotificationsRead(Long requestId) {
        if (requestId == null) {
            return;
        }
        notificationRepository.markAsReadByDedupKeyPrefix(
                "PWD_RESET:" + requestId,
                LocalDateTime.now(clock));
    }

    public void notifyManagersOfPendingLeave(LeaveRequest leave) {
        if (leave == null || leave.getEmployee() == null) {
            return;
        }
        Employee requester = leave.getEmployee();
        AppUser requesterUser = appUserRepository.findByEmployeeId(requester.getId()).orElse(null);
        Long requesterUserId = requesterUser != null ? requesterUser.getId() : null;
        Role requesterRole = requesterUser != null ? requesterUser.getRole() : Role.EMPLOYEE;

        Map<Long, AppUser> recipients = new LinkedHashMap<>();
        for (AppUser admin : appUserRepository.findByRoleAndEnabledTrue(Role.ADMIN)) {
            recipients.put(admin.getId(), admin);
        }
        if (requesterRole != Role.MANAGER
                && requesterRole != Role.ADMIN
                && requester.getDepartment() != null) {
            for (AppUser manager : appUserRepository.findByRoleAndEnabledTrueAndEmployeeDepartmentId(
                    Role.MANAGER, requester.getDepartment().getId())) {
                recipients.put(manager.getId(), manager);
            }
        }
        if (requesterUserId != null) {
            recipients.remove(requesterUserId);
        }

        String title = "Yêu cầu duyệt đơn nghỉ phép";
        String message = requester.getFullName() + " (" + requester.getEmployeeCode() + ") đã gửi đơn "
                + formatLeaveType(leave.getLeaveType()) + " (" + formatLeaveRange(leave) + ").";

        for (AppUser recipient : recipients.values()) {
            String dedupKey = "LEAVE_PENDING:" + leave.getId() + ":" + recipient.getId();
            createIfAbsent(
                    recipient,
                    NotificationType.LEAVE_REQUEST_PENDING,
                    title,
                    message,
                    "/leave-management",
                    dedupKey);
        }
    }

    public void notifyPayrollFinalized(PayrollRecord payroll) {
        if (payroll == null || payroll.getEmployee() == null) {
            return;
        }
        appUserRepository.findByEmployeeId(payroll.getEmployee().getId()).ifPresent(user -> {
            if (!user.isEnabled()) {
                return;
            }
            String dedupKey = "PAYROLL_FINALIZED:" + payroll.getYear() + "-" + payroll.getMonth();
            String linkUrl = String.format("/my-payroll?month=%04d-%02d", payroll.getYear(), payroll.getMonth());
            String netPayText = NumberFormat.getInstance(Locale.forLanguageTag("vi-VN"))
                    .format(payroll.getNetPay()) + " ₫";
            createIfAbsent(
                    user,
                    NotificationType.PAYROLL_FINALIZED,
                    "Phiếu lương đã được duyệt",
                    "Phiếu lương tháng " + payroll.getMonth() + "/" + payroll.getYear()
                            + " đã được chốt. Thực nhận: " + netPayText + ".",
                    linkUrl,
                    dedupKey);
        });
    }

    private void syncAttendanceRemindersForUser(AppUser user) {
        Employee employee = user.getEmployee();
        if (employee == null || employee.getStatus() != EmployeeStatus.ACTIVE) {
            return;
        }

        ZonedDateTime now = ZonedDateTime.now(clock);
        LocalDate today = now.toLocalDate();
        LocalTime nowTime = now.toLocalTime();

        if (!isWeekend(today)
                && !today.isBefore(employee.getHireDate())
                && !holidayRepository.existsByHolidayDate(today)) {
            AttendanceRecord todayRecord = attendanceRecordRepository
                    .findByEmployeeIdAndWorkDate(employee.getId(), today)
                    .orElse(null);

            LocalTime baseLateThreshold = attendanceProperties.getWorkStart()
                    .plusMinutes(attendanceProperties.getGraceMinutes());
            if (todayRecord == null && nowTime.isAfter(baseLateThreshold)) {
                List<LeaveRequest> approvedLeavesToday = leaveRequestRepository
                        .findOverlappingActive(
                                employee.getId(),
                                List.of(LeaveStatus.APPROVED),
                                today,
                                today,
                                null);
                boolean hasFullDayLeave = approvedLeavesToday.stream()
                        .anyMatch(lr -> lr.getDurationType() == LeaveDurationType.FULL_DAY);
                if (!hasFullDayLeave) {
                    List<LeaveRequest> approvedHourlyLeaves = approvedLeavesToday.stream()
                            .filter(lr -> lr.getDurationType() == LeaveDurationType.HOURLY)
                            .toList();
                    LocalTime effectiveWorkStart = resolveEffectiveWorkStart(approvedHourlyLeaves);
                    if (effectiveWorkStart.isBefore(attendanceProperties.getWorkEnd())
                            && nowTime.isAfter(
                                    effectiveWorkStart.plusMinutes(attendanceProperties.getGraceMinutes()))) {
                        createIfAbsent(
                                user,
                                NotificationType.MISSING_CHECK_IN,
                                "Quên chấm công vào (Check-in)",
                                "Bạn chưa check-in hôm nay (" + today
                                        + "). Vui lòng chấm công hoặc liên hệ quản lý.",
                                "/attendance",
                                NotificationType.MISSING_CHECK_IN.name() + ":" + today);
                    }
                }
            } else if (todayRecord != null
                    && todayRecord.getCheckInTime() != null
                    && todayRecord.getCheckOutTime() == null
                    && todayRecord.getStatus() != AttendanceStatus.ON_LEAVE
                    && !nowTime.isBefore(attendanceProperties.getWorkEnd())) {
                createIfAbsent(
                        user,
                        NotificationType.MISSING_CHECK_OUT,
                        "Quên chấm công ra (Check-out)",
                        "Bạn đã check-in nhưng chưa check-out hôm nay (" + today + ").",
                        "/attendance",
                        NotificationType.MISSING_CHECK_OUT.name() + ":" + today);
            }
        }

        LocalDate yesterday = today.minusDays(1);
        LocalDate monthStart = today.withDayOfMonth(1);
        LocalDate sevenDaysAgo = today.minusDays(7);
        LocalDate pastStart = monthStart.isAfter(sevenDaysAgo) ? monthStart : sevenDaysAgo;
        if (employee.getHireDate().isAfter(pastStart)) {
            pastStart = employee.getHireDate();
        }
        if (!pastStart.isAfter(yesterday)) {
            List<AttendanceRecord> pastRecords = attendanceRecordRepository
                    .findByEmployeeIdAndWorkDateBetweenOrderByWorkDateAsc(
                            employee.getId(), pastStart, yesterday);
            for (AttendanceRecord rec : pastRecords) {
                if (rec.getCheckInTime() != null
                        && rec.getCheckOutTime() == null
                        && rec.getStatus() != AttendanceStatus.ON_LEAVE) {
                    LocalDate workDate = rec.getWorkDate();
                    createIfAbsent(
                            user,
                            NotificationType.MISSING_CHECK_OUT,
                            "Thiếu giờ ra (Check-out)",
                            "Ngày " + workDate
                                    + " chưa có giờ check-out. Vui lòng kiểm tra hoặc báo quản lý chỉnh công.",
                            "/attendance",
                            NotificationType.MISSING_CHECK_OUT.name() + ":" + workDate);
                }
            }
        }
    }

    private void createIfAbsent(
            AppUser recipient,
            NotificationType type,
            String title,
            String message,
            String linkUrl,
            String dedupKey) {
        if (recipient == null || recipient.getId() == null) {
            return;
        }
        Long recipientId = recipient.getId();
        if (dedupKey != null
                && notificationRepository
                        .findByRecipientUserIdAndDedupKey(recipientId, dedupKey)
                        .isPresent()) {
            return;
        }
        try {
            requiresNewTxTemplate.executeWithoutResult(status -> {
                if (dedupKey != null
                        && notificationRepository
                                .findByRecipientUserIdAndDedupKey(recipientId, dedupKey)
                                .isPresent()) {
                    return;
                }
                AppNotification notification = new AppNotification();
                notification.setRecipientUser(appUserRepository.getReferenceById(recipientId));
                notification.setType(type);
                notification.setTitle(title);
                notification.setMessage(message);
                notification.setLinkUrl(linkUrl);
                notification.setDedupKey(dedupKey);
                notification.setRead(false);
                notification.setCreatedAt(LocalDateTime.now(clock));
                notificationRepository.saveAndFlush(notification);
            });
        } catch (DataIntegrityViolationException ignored) {
            // Concurrent request already inserted the same (recipient_user_id, dedup_key)
        }
    }

    private LocalTime resolveEffectiveWorkStart(List<LeaveRequest> approvedHourlyLeaves) {
        LocalTime effectiveStart = attendanceProperties.getWorkStart();
        LocalTime workEnd = attendanceProperties.getWorkEnd();
        LocalTime lunchStart = attendanceProperties.getLunchStart();
        LocalTime lunchEnd = attendanceProperties.getLunchEnd();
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

    private boolean isWeekend(LocalDate date) {
        DayOfWeek day = date.getDayOfWeek();
        return day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY;
    }

    private String formatLeaveType(LeaveType type) {
        if (type == null) {
            return "nghỉ phép";
        }
        return switch (type) {
            case ANNUAL -> "Phép năm";
            case SICK -> "Nghỉ ốm";
            case UNPAID -> "Nghỉ không lương";
            case LATE_ARRIVAL -> "Xin đi muộn";
            case EARLY_DEPARTURE -> "Xin về sớm";
            case EMERGENCY -> "Nghỉ khẩn cấp";
        };
    }

    private String formatLeaveRange(LeaveRequest leave) {
        if (leave.getDurationType() == LeaveDurationType.HOURLY
                && leave.getStartTime() != null
                && leave.getEndTime() != null) {
            return leave.getStartDate() + " " + leave.getStartTime().format(TIME_FMT)
                    + "–" + leave.getEndTime().format(TIME_FMT);
        }
        if (leave.getStartDate().equals(leave.getEndDate())) {
            return leave.getStartDate().toString();
        }
        return leave.getStartDate() + " → " + leave.getEndDate();
    }

    private NotificationResponse toResponse(AppNotification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getType(),
                notification.getTitle(),
                notification.getMessage(),
                notification.getLinkUrl(),
                notification.isRead(),
                notification.getCreatedAt(),
                notification.getReadAt());
    }
}
