package com.company.employeemanagement.service;

import com.company.employeemanagement.dto.AuthUserResponse;
import com.company.employeemanagement.dto.ChangePasswordRequest;
import com.company.employeemanagement.dto.ForgotPasswordRequest;
import com.company.employeemanagement.dto.ForgotPasswordResponse;
import com.company.employeemanagement.dto.LoginResponse;
import com.company.employeemanagement.dto.PasswordResetRequestResponse;
import com.company.employeemanagement.dto.PasswordResetResultResponse;
import com.company.employeemanagement.entity.AppUser;
import com.company.employeemanagement.entity.Employee;
import com.company.employeemanagement.entity.EmployeeStatus;
import com.company.employeemanagement.entity.PasswordResetRequest;
import com.company.employeemanagement.entity.PasswordResetStatus;
import com.company.employeemanagement.entity.Role;
import com.company.employeemanagement.exception.BadRequestException;
import com.company.employeemanagement.exception.ConflictException;
import com.company.employeemanagement.exception.ResourceNotFoundException;
import com.company.employeemanagement.exception.TooManyRequestsException;
import com.company.employeemanagement.repository.AppUserRepository;
import com.company.employeemanagement.repository.EmployeeRepository;
import com.company.employeemanagement.repository.PasswordResetRequestRepository;
import com.company.employeemanagement.security.CustomUserDetails;
import com.company.employeemanagement.security.IpRateLimiter;
import com.company.employeemanagement.security.JwtService;
import com.company.employeemanagement.security.SecurityUtils;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@Transactional
public class PasswordRecoveryService {

    private static final String NEUTRAL_FORGOT_MESSAGE =
            "Nếu mã nhân viên tồn tại và đang hoạt động, yêu cầu đặt lại mật khẩu đã được gửi tới Quản trị viên.";
    private static final long REQUEST_TTL_HOURS = 72L;
    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_PASSWORD_BYTES = 72;
    private static final int TEMP_PASSWORD_LENGTH = 10;

    private static final String UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String LOWER = "abcdefghijkmnopqrstuvwxyz";
    private static final String DIGITS = "23456789";
    private static final String ALL_TEMP_CHARS = UPPER + LOWER + DIGITS;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final AppUserRepository appUserRepository;
    private final EmployeeRepository employeeRepository;
    private final PasswordResetRequestRepository passwordResetRequestRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final NotificationService notificationService;
    private final IpRateLimiter ipRateLimiter;
    private final Clock clock;
    private final TransactionTemplate requiresNewTxTemplate;

    public PasswordRecoveryService(
            AppUserRepository appUserRepository,
            EmployeeRepository employeeRepository,
            PasswordResetRequestRepository passwordResetRequestRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            NotificationService notificationService,
            IpRateLimiter ipRateLimiter,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.appUserRepository = appUserRepository;
        this.employeeRepository = employeeRepository;
        this.passwordResetRequestRepository = passwordResetRequestRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.notificationService = notificationService;
        this.ipRateLimiter = ipRateLimiter;
        this.clock = clock;
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.requiresNewTxTemplate = template;
    }

    public LoginResponse changePassword(ChangePasswordRequest request) {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        AppUser user = appUserRepository.findByUsernameIgnoreCase(currentUser.getUsername())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người dùng"));

        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Mật khẩu hiện tại không đúng");
        }

        validateNewPassword(request.newPassword(), request.currentPassword(), user);

        LocalDateTime now = LocalDateTime.now(clock);
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setMustChangePassword(false);
        user.setTokenVersion(user.getTokenVersion() + 1);
        user.setPasswordChangedAt(now);
        AppUser savedUser = appUserRepository.save(user);

        CustomUserDetails updatedPrincipal = new CustomUserDetails(savedUser);
        String newToken = jwtService.generateToken(savedUser);
        return new LoginResponse(
                newToken,
                "Bearer",
                jwtService.getExpirationMs(),
                toAuthUserResponse(updatedPrincipal));
    }

    public ForgotPasswordResponse requestPasswordReset(ForgotPasswordRequest request, String clientIp) {
        if (!ipRateLimiter.tryAcquire(clientIp)) {
            throw new TooManyRequestsException("Bạn đã gửi quá nhiều yêu cầu. Vui lòng thử lại sau 15 phút.");
        }

        String code = request.employeeCode().trim();
        AppUser user = findUserByEmployeeCode(code);

        boolean eligible = user != null
                && user.isEnabled()
                && user.getRole() != Role.ADMIN
                && user.getEmployee() != null
                && user.getEmployee().getStatus() == EmployeeStatus.ACTIVE;

        if (!eligible) {
            return new ForgotPasswordResponse(NEUTRAL_FORGOT_MESSAGE);
        }

        LocalDateTime now = LocalDateTime.now(clock);
        passwordResetRequestRepository.expirePendingForUserBefore(user.getId(), now);

        if (passwordResetRequestRepository.existsByTargetUserIdAndStatusAndExpiresAtAfter(
                user.getId(), PasswordResetStatus.PENDING, now)) {
            return new ForgotPasswordResponse(NEUTRAL_FORGOT_MESSAGE);
        }

        PasswordResetRequest resetRequest = new PasswordResetRequest();
        resetRequest.setTargetUser(user);
        resetRequest.setStatus(PasswordResetStatus.PENDING);
        resetRequest.setRequestedAt(now);
        resetRequest.setExpiresAt(now.plusHours(REQUEST_TTL_HOURS));
        resetRequest.setRequesterIp(truncateIp(clientIp));
        PasswordResetRequest saved = passwordResetRequestRepository.save(resetRequest);

        notificationService.notifyAdminsOfPasswordResetRequest(saved);
        return new ForgotPasswordResponse(NEUTRAL_FORGOT_MESSAGE);
    }

    public Page<PasswordResetRequestResponse> listRequests(PasswordResetStatus status, Pageable pageable) {
        requireAdmin();
        passwordResetRequestRepository.expirePendingBefore(LocalDateTime.now(clock));
        return passwordResetRequestRepository.findAllWithDetails(status, pageable)
                .map(this::toRequestResponse);
    }

    public PasswordResetResultResponse resetByRequestId(Long requestId) {
        CustomUserDetails currentUser = requireAdmin();
        PasswordResetRequest resetReq = passwordResetRequestRepository.findWithDetailsById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy yêu cầu đặt lại mật khẩu"));

        AppUser targetUser = resetReq.getTargetUser();
        if (targetUser.getId().equals(currentUser.getUserId())) {
            throw new BadRequestException("Admin không thể tự đặt lại mật khẩu của chính mình");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        if (resetReq.getStatus() == PasswordResetStatus.PENDING && !resetReq.getExpiresAt().isAfter(now)) {
            markRequestExpiredInNewTx(resetReq.getId());
            throw new ConflictException("Yêu cầu đặt lại mật khẩu đã hết hạn");
        }
        if (resetReq.getStatus() != PasswordResetStatus.PENDING) {
            throw new ConflictException("Yêu cầu đặt lại mật khẩu đã được xử lý hoặc đã hết hạn");
        }

        Employee targetEmployee = targetUser.getEmployee();
        if (!targetUser.isEnabled()
                || (targetEmployee != null && targetEmployee.getStatus() != EmployeeStatus.ACTIVE)) {
            throw new BadRequestException("Tài khoản đã bị khóa hoặc nhân viên đã nghỉ việc");
        }

        String temporaryPassword = generateTemporaryPassword();
        targetUser.setPasswordHash(passwordEncoder.encode(temporaryPassword));
        targetUser.setMustChangePassword(true);
        targetUser.setTokenVersion(targetUser.getTokenVersion() + 1);
        targetUser.setPasswordChangedAt(now);
        appUserRepository.save(targetUser);

        resetReq.setStatus(PasswordResetStatus.COMPLETED);
        resetReq.setProcessedByUser(appUserRepository.getReferenceById(currentUser.getUserId()));
        resetReq.setProcessedAt(now);
        passwordResetRequestRepository.save(resetReq);

        notificationService.markPasswordResetNotificationsRead(resetReq.getId());

        return new PasswordResetResultResponse(
                resetReq.getId(),
                targetUser.getId(),
                targetEmployee != null ? targetEmployee.getId() : null,
                targetEmployee != null ? targetEmployee.getEmployeeCode() : targetUser.getUsername(),
                targetUser.resolveDisplayName(),
                temporaryPassword,
                now);
    }

    public PasswordResetResultResponse resetByEmployeeId(Long employeeId, String clientIp) {
        CustomUserDetails currentUser = requireAdmin();
        Employee targetEmployee = employeeRepository.findWithDetailsById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy nhân viên"));

        AppUser targetUser = appUserRepository.findByEmployeeId(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản của nhân viên"));

        if (targetUser.getId().equals(currentUser.getUserId())) {
            throw new BadRequestException("Admin không thể tự đặt lại mật khẩu của chính mình");
        }
        if (!targetUser.isEnabled() || targetEmployee.getStatus() != EmployeeStatus.ACTIVE) {
            throw new BadRequestException("Tài khoản đã bị khóa hoặc nhân viên đã nghỉ việc");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        passwordResetRequestRepository.expirePendingForUserBefore(targetUser.getId(), now);

        PasswordResetRequest auditRequest = passwordResetRequestRepository
                .findFirstByTargetUserIdAndStatusAndExpiresAtAfterOrderByRequestedAtDesc(
                        targetUser.getId(), PasswordResetStatus.PENDING, now)
                .orElse(null);

        AppUser adminRef = appUserRepository.getReferenceById(currentUser.getUserId());
        boolean completedExistingPending = auditRequest != null;

        if (auditRequest != null) {
            auditRequest.setStatus(PasswordResetStatus.COMPLETED);
            auditRequest.setProcessedByUser(adminRef);
            auditRequest.setProcessedAt(now);
            auditRequest = passwordResetRequestRepository.save(auditRequest);
        } else {
            PasswordResetRequest directLog = new PasswordResetRequest();
            directLog.setTargetUser(targetUser);
            directLog.setStatus(PasswordResetStatus.COMPLETED);
            directLog.setRequestedAt(now);
            directLog.setExpiresAt(now);
            directLog.setRequesterIp(truncateIp(clientIp));
            directLog.setProcessedByUser(adminRef);
            directLog.setProcessedAt(now);
            directLog.setNote("Admin đặt lại mật khẩu trực tiếp từ hồ sơ nhân viên");
            auditRequest = passwordResetRequestRepository.save(directLog);
        }

        String temporaryPassword = generateTemporaryPassword();
        targetUser.setPasswordHash(passwordEncoder.encode(temporaryPassword));
        targetUser.setMustChangePassword(true);
        targetUser.setTokenVersion(targetUser.getTokenVersion() + 1);
        targetUser.setPasswordChangedAt(now);
        appUserRepository.save(targetUser);

        if (completedExistingPending) {
            notificationService.markPasswordResetNotificationsRead(auditRequest.getId());
        }

        return new PasswordResetResultResponse(
                auditRequest.getId(),
                targetUser.getId(),
                targetEmployee.getId(),
                targetEmployee.getEmployeeCode(),
                targetEmployee.getFullName(),
                temporaryPassword,
                now);
    }

    private void markRequestExpiredInNewTx(Long requestId) {
        requiresNewTxTemplate.executeWithoutResult(status ->
                passwordResetRequestRepository.findById(requestId).ifPresent(req -> {
                    if (req.getStatus() == PasswordResetStatus.PENDING) {
                        req.setStatus(PasswordResetStatus.EXPIRED);
                        passwordResetRequestRepository.save(req);
                    }
                }));
    }

    private AppUser findUserByEmployeeCode(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        AppUser byUsername = appUserRepository.findByUsernameIgnoreCase(code).orElse(null);
        if (byUsername != null) {
            return byUsername;
        }
        return employeeRepository.findByEmployeeCodeIgnoreCase(code)
                .flatMap(emp -> appUserRepository.findByEmployeeId(emp.getId()))
                .orElse(null);
    }

    private void validateNewPassword(String newPassword, String currentPassword, AppUser user) {
        if (newPassword == null
                || newPassword.length() < MIN_PASSWORD_LENGTH
                || newPassword.length() > MAX_PASSWORD_BYTES
                || newPassword.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new BadRequestException("Mật khẩu mới phải có độ dài từ 8 đến 72 ký tự");
        }

        boolean hasUpper = false;
        boolean hasLower = false;
        boolean hasDigit = false;
        for (int i = 0; i < newPassword.length(); i++) {
            char ch = newPassword.charAt(i);
            if (ch >= 'A' && ch <= 'Z') {
                hasUpper = true;
            } else if (ch >= 'a' && ch <= 'z') {
                hasLower = true;
            } else if (ch >= '0' && ch <= '9') {
                hasDigit = true;
            }
        }
        if (!hasUpper || !hasLower || !hasDigit) {
            throw new BadRequestException("Mật khẩu mới phải gồm ít nhất 1 chữ hoa, 1 chữ thường và 1 chữ số");
        }

        if (newPassword.equals(currentPassword)
                || passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new BadRequestException("Mật khẩu mới không được trùng với mật khẩu hiện tại");
        }

        if (newPassword.equalsIgnoreCase(user.getUsername())) {
            throw new BadRequestException("Mật khẩu mới không được trùng với tên đăng nhập hoặc mã nhân viên");
        }
        if (user.getEmployee() != null
                && user.getEmployee().getEmployeeCode() != null
                && newPassword.equalsIgnoreCase(user.getEmployee().getEmployeeCode())) {
            throw new BadRequestException("Mật khẩu mới không được trùng với tên đăng nhập hoặc mã nhân viên");
        }
    }

    private String generateTemporaryPassword() {
        char[] chars = new char[TEMP_PASSWORD_LENGTH];
        chars[0] = UPPER.charAt(SECURE_RANDOM.nextInt(UPPER.length()));
        chars[1] = LOWER.charAt(SECURE_RANDOM.nextInt(LOWER.length()));
        chars[2] = DIGITS.charAt(SECURE_RANDOM.nextInt(DIGITS.length()));
        for (int i = 3; i < TEMP_PASSWORD_LENGTH; i++) {
            chars[i] = ALL_TEMP_CHARS.charAt(SECURE_RANDOM.nextInt(ALL_TEMP_CHARS.length()));
        }
        for (int i = chars.length - 1; i > 0; i--) {
            int j = SECURE_RANDOM.nextInt(i + 1);
            char tmp = chars[i];
            chars[i] = chars[j];
            chars[j] = tmp;
        }
        return new String(chars);
    }

    private CustomUserDetails requireAdmin() {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        if (currentUser.getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Chỉ Admin mới có quyền xử lý yêu cầu đặt lại mật khẩu");
        }
        return currentUser;
    }

    private String truncateIp(String ip) {
        if (ip == null || ip.isBlank()) {
            return null;
        }
        String trimmed = ip.trim();
        return trimmed.length() > 64 ? trimmed.substring(0, 64) : trimmed;
    }

    private PasswordResetRequestResponse toRequestResponse(PasswordResetRequest req) {
        AppUser targetUser = req.getTargetUser();
        Employee emp = targetUser != null ? targetUser.getEmployee() : null;
        String departmentName = (emp != null && emp.getDepartment() != null) ? emp.getDepartment().getName() : null;
        AppUser processor = req.getProcessedByUser();
        return new PasswordResetRequestResponse(
                req.getId(),
                targetUser != null ? targetUser.getId() : null,
                emp != null ? emp.getId() : null,
                emp != null ? emp.getEmployeeCode() : (targetUser != null ? targetUser.getUsername() : null),
                targetUser != null ? targetUser.resolveDisplayName() : null,
                departmentName,
                req.getStatus(),
                req.getRequestedAt(),
                req.getExpiresAt(),
                processor != null ? processor.getId() : null,
                processor != null ? processor.resolveDisplayName() : null,
                req.getProcessedAt(),
                req.getNote());
    }

    private AuthUserResponse toAuthUserResponse(CustomUserDetails principal) {
        return new AuthUserResponse(
                principal.getUserId(),
                principal.getUsername(),
                principal.getRole(),
                principal.getEmployeeId(),
                principal.getEmployeeCode(),
                principal.getFullName(),
                principal.getDepartmentId(),
                principal.getDepartmentName(),
                principal.getAvatar(),
                principal.isMustChangePassword());
    }
}
