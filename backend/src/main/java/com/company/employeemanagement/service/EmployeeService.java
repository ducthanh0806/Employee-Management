package com.company.employeemanagement.service;

import com.company.employeemanagement.dto.AdminAccountResponse;
import com.company.employeemanagement.dto.EmployeeProfileUpdateRequest;
import com.company.employeemanagement.dto.EmployeeRequest;
import com.company.employeemanagement.dto.EmployeeResponse;
import com.company.employeemanagement.entity.AppUser;
import com.company.employeemanagement.entity.Department;
import com.company.employeemanagement.entity.Employee;
import com.company.employeemanagement.entity.EmployeeStatus;
import com.company.employeemanagement.entity.Position;
import com.company.employeemanagement.entity.Role;
import com.company.employeemanagement.exception.BadRequestException;
import com.company.employeemanagement.exception.DuplicateResourceException;
import com.company.employeemanagement.exception.ResourceNotFoundException;
import com.company.employeemanagement.repository.AppUserRepository;
import com.company.employeemanagement.repository.DepartmentRepository;
import com.company.employeemanagement.repository.EmployeeRepository;
import com.company.employeemanagement.repository.PositionRepository;
import com.company.employeemanagement.security.CustomUserDetails;
import com.company.employeemanagement.security.SecurityUtils;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@Transactional
public class EmployeeService {

    private static final int MAX_AVATAR_LENGTH = 400_000;
    private static final Set<String> ALLOWED_AVATAR_PRESETS = Set.of(
            "preset:blue",
            "preset:emerald",
            "preset:violet",
            "preset:amber",
            "preset:rose",
            "preset:teal",
            "preset:slate");
    private static final Pattern AVATAR_DATA_URL_PATTERN =
            Pattern.compile("^data:image/(png|jpeg|jpg|webp|gif);base64,[A-Za-z0-9+/=]+$");

    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final PositionRepository positionRepository;
    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final LeaveService leaveService;
    private final Clock clock;

    public EmployeeService(
            EmployeeRepository employeeRepository,
            DepartmentRepository departmentRepository,
            PositionRepository positionRepository,
            AppUserRepository appUserRepository,
            PasswordEncoder passwordEncoder,
            LeaveService leaveService,
            Clock clock) {
        this.employeeRepository = employeeRepository;
        this.departmentRepository = departmentRepository;
        this.positionRepository = positionRepository;
        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.leaveService = leaveService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<EmployeeResponse> search(
            String keyword,
            Long departmentId,
            Long positionId,
            EmployeeStatus status,
            Role role,
            Pageable pageable) {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        Long effectiveDepartmentId = departmentId;
        Role effectiveRole = role;

        if (currentUser.getRole() == Role.EMPLOYEE) {
            throw new AccessDeniedException("Nhân viên chỉ được xem thông tin của chính mình");
        }
        if (currentUser.getRole() == Role.MANAGER) {
            if (departmentId != null && !departmentId.equals(currentUser.getDepartmentId())) {
                throw new AccessDeniedException("Quản lý chỉ được xem nhân viên thuộc phòng ban của mình");
            }
            effectiveDepartmentId = currentUser.getDepartmentId();
            effectiveRole = null;
        }

        String normalizedKeyword = StringUtils.hasText(keyword) ? keyword.trim() : null;
        boolean includeBaseSalary = currentUser.getRole() == Role.ADMIN;
        return employeeRepository
                .searchWithRole(
                        normalizedKeyword,
                        effectiveDepartmentId,
                        positionId,
                        status,
                        effectiveRole,
                        pageable)
                .map(emp -> toResponse(emp, includeBaseSalary));
    }

    @Transactional(readOnly = true)
    public java.util.List<AdminAccountResponse> findSystemAdminAccounts() {
        if (SecurityUtils.getCurrentUser().getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Chỉ Admin mới có quyền xem danh sách tài khoản Admin");
        }
        return appUserRepository.findByRoleAndEnabledTrue(Role.ADMIN).stream()
                .map(u -> new AdminAccountResponse(
                        u.getId(),
                        u.getUsername(),
                        u.getDisplayName(),
                        u.getRole(),
                        u.isEnabled()))
                .toList();
    }

    @Transactional(readOnly = true)
    public EmployeeResponse findCurrentEmployee() {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        if (currentUser.getEmployeeId() == null) {
            throw new BadRequestException("Tài khoản quản trị hệ thống không gắn với hồ sơ nhân viên");
        }
        boolean includeBaseSalary = currentUser.getRole() == Role.ADMIN;
        return toResponse(getEmployeeOrThrow(currentUser.getEmployeeId()), includeBaseSalary);
    }

    public EmployeeResponse updateCurrentEmployee(EmployeeProfileUpdateRequest request) {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        if (currentUser.getEmployeeId() == null) {
            throw new BadRequestException("Tài khoản quản trị hệ thống không gắn với hồ sơ nhân viên");
        }

        Employee employee = getEmployeeOrThrow(currentUser.getEmployeeId());
        if (employee.getStatus() != EmployeeStatus.ACTIVE) {
            throw new AccessDeniedException("Nhân viên đã nghỉ việc không thể cập nhật hồ sơ");
        }

        String email = normalizeNullable(request.email());
        if (email != null && employeeRepository.existsByEmailIgnoreCaseAndIdNot(email, employee.getId())) {
            throw new DuplicateResourceException("Email '" + email + "' đã tồn tại");
        }

        String avatar = validateAndNormalizeAvatar(request.avatar());

        employee.setFullName(request.fullName().trim());
        employee.setDateOfBirth(request.dateOfBirth());
        employee.setGender(request.gender());
        employee.setPhone(normalizeNullable(request.phone()));
        employee.setEmail(email);
        employee.setAddress(normalizeNullable(request.address()));
        employee.setAvatar(avatar);

        Employee saved = employeeRepository.save(employee);
        AppUser account = saved.getUser();
        if (account != null) {
            account.setDisplayName(saved.getFullName());
            appUserRepository.save(account);
        }

        return toResponse(saved, currentUser.getRole() == Role.ADMIN);
    }

    @Transactional(readOnly = true)
    public EmployeeResponse findById(Long id) {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        if (currentUser.getRole() == Role.EMPLOYEE && !id.equals(currentUser.getEmployeeId())) {
            throw new AccessDeniedException("Nhân viên chỉ được xem thông tin của chính mình");
        }

        Employee employee = getEmployeeOrThrow(id);
        if (currentUser.getRole() == Role.MANAGER
                && !employee.getDepartment().getId().equals(currentUser.getDepartmentId())) {
            throw new AccessDeniedException("Quản lý chỉ được xem nhân viên thuộc phòng ban của mình");
        }
        return toResponse(employee, currentUser.getRole() == Role.ADMIN);
    }

    public EmployeeResponse create(EmployeeRequest request) {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        if (currentUser.getRole() == Role.EMPLOYEE) {
            throw new AccessDeniedException("Nhân viên không có quyền thêm nhân viên mới");
        }

        Role assignedRole = resolveRoleForCreate(currentUser, request.role());
        if (currentUser.getRole() != Role.ADMIN && request.baseSalary() != null) {
            throw new AccessDeniedException("Chỉ Admin mới có quyền thiết lập lương cơ bản");
        }
        if (currentUser.getRole() != Role.ADMIN && request.resignedDate() != null) {
            throw new AccessDeniedException("Chỉ Admin mới có quyền thiết lập ngày nghỉ việc");
        }
        if (currentUser.getRole() == Role.MANAGER) {
            if (!request.departmentId().equals(currentUser.getDepartmentId())) {
                throw new AccessDeniedException("Quản lý chỉ được thêm nhân viên vào phòng ban của mình");
            }
            if (request.status() == EmployeeStatus.RESIGNED) {
                throw new AccessDeniedException("Chỉ Admin mới có quyền đặt trạng thái nghỉ việc");
            }
        }

        String code = request.employeeCode().trim();
        String email = normalizeNullable(request.email());

        validateUniqueFields(code, email, null);
        if (appUserRepository.existsByUsernameIgnoreCase(code)) {
            throw new DuplicateResourceException("Tên đăng nhập '" + code + "' đã tồn tại");
        }

        Department department = getDepartmentOrThrow(request.departmentId());
        Position position = getPositionOrThrow(request.positionId());

        Employee employee = new Employee();
        applyRequest(employee, request, code, email, department, position);
        if (request.status() == null) {
            employee.setStatus(EmployeeStatus.ACTIVE);
        }
        if (currentUser.getRole() == Role.ADMIN && request.baseSalary() != null) {
            employee.setBaseSalary(request.baseSalary().setScale(0, RoundingMode.HALF_UP));
        } else {
            employee.setBaseSalary(BigDecimal.ZERO);
        }
        if (employee.getStatus() == EmployeeStatus.RESIGNED) {
            employee.setResignedDate(request.resignedDate() != null ? request.resignedDate() : LocalDate.now(clock));
        } else {
            employee.setResignedDate(null);
        }

        Employee savedEmployee = employeeRepository.save(employee);

        AppUser account = new AppUser();
        account.setUsername(code);
        account.setPasswordHash(passwordEncoder.encode(code));
        account.setRole(assignedRole);
        account.setEmployee(savedEmployee);
        account.setDisplayName(savedEmployee.getFullName());
        account.setEnabled(savedEmployee.getStatus() == EmployeeStatus.ACTIVE);
        account.setMustChangePassword(true);
        AppUser savedUser = appUserRepository.save(account);
        savedEmployee.setUser(savedUser);

        return toResponse(savedEmployee, currentUser.getRole() == Role.ADMIN);
    }

    public EmployeeResponse update(Long id, EmployeeRequest request) {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        if (currentUser.getRole() == Role.EMPLOYEE) {
            throw new AccessDeniedException("Nhân viên không có quyền cập nhật hồ sơ");
        }

        if (request.role() == Role.ADMIN) {
            throw new BadRequestException(
                    "Không thể gán vai trò Admin cho nhân viên; tài khoản Admin là tài khoản hệ thống riêng");
        }
        Employee employee = getEmployeeOrThrow(id);
        if (currentUser.getRole() != Role.ADMIN && request.baseSalary() != null) {
            throw new AccessDeniedException("Chỉ Admin mới có quyền cập nhật lương cơ bản");
        }
        if (currentUser.getRole() != Role.ADMIN && request.resignedDate() != null) {
            throw new AccessDeniedException("Chỉ Admin mới có quyền cập nhật ngày nghỉ việc");
        }
        boolean wasResigned = employee.getStatus() == EmployeeStatus.RESIGNED;
        if (currentUser.getRole() == Role.MANAGER) {
            if (!employee.getDepartment().getId().equals(currentUser.getDepartmentId())) {
                throw new AccessDeniedException("Quản lý chỉ được sửa nhân viên thuộc phòng ban của mình");
            }
            AppUser existingUser = employee.getUser();
            Role targetRole = existingUser != null ? existingUser.getRole() : Role.EMPLOYEE;
            if (targetRole != Role.EMPLOYEE) {
                throw new AccessDeniedException("Quản lý chỉ được chỉnh sửa hồ sơ của nhân viên (EMPLOYEE)");
            }
            if (!request.departmentId().equals(currentUser.getDepartmentId())) {
                throw new AccessDeniedException("Quản lý không được chuyển nhân viên sang phòng ban khác");
            }
            if (request.status() == EmployeeStatus.RESIGNED
                    && employee.getStatus() != EmployeeStatus.RESIGNED) {
                throw new AccessDeniedException("Chỉ Admin mới có quyền chuyển nhân viên sang trạng thái nghỉ việc");
            }
            if (request.role() != null && existingUser != null && request.role() != existingUser.getRole()) {
                throw new AccessDeniedException("Chỉ Admin mới có quyền thay đổi vai trò tài khoản");
            }
        }

        AppUser existingAccount = employee.getUser();
        boolean isSelf = employee.getId().equals(currentUser.getEmployeeId());
        boolean wasAdmin = existingAccount != null && existingAccount.getRole() == Role.ADMIN;
        Role nextRole = (currentUser.getRole() == Role.ADMIN && request.role() != null)
                ? request.role()
                : (existingAccount != null ? existingAccount.getRole() : null);
        EmployeeStatus nextStatus = request.status() != null ? request.status() : employee.getStatus();

        if (currentUser.getRole() == Role.ADMIN && isSelf) {
            if (wasAdmin && nextRole != Role.ADMIN) {
                throw new BadRequestException("Admin không thể tự hạ vai trò tài khoản của chính mình");
            }
            if (nextStatus == EmployeeStatus.RESIGNED) {
                throw new BadRequestException(
                        "Admin không thể tự chuyển tài khoản của chính mình sang trạng thái nghỉ việc");
            }
        }
        if (wasAdmin
                && existingAccount.isEnabled()
                && employee.getStatus() == EmployeeStatus.ACTIVE
                && !(nextRole == Role.ADMIN && nextStatus == EmployeeStatus.ACTIVE)
                && appUserRepository.countByRoleAndEnabledTrueAndEmployeeIdNot(Role.ADMIN, employee.getId()) == 0) {
            throw new BadRequestException(
                    "Không thể hạ quyền hoặc vô hiệu hóa tài khoản Admin đang hoạt động cuối cùng của hệ thống");
        }

        String code = request.employeeCode().trim();
        String email = normalizeNullable(request.email());

        validateUniqueFields(code, email, id);
        if (appUserRepository.existsByUsernameIgnoreCaseAndEmployeeIdNot(code, id)) {
            throw new DuplicateResourceException("Tên đăng nhập '" + code + "' đã tồn tại");
        }

        Department department = employee.getDepartment().getId().equals(request.departmentId())
                ? employee.getDepartment()
                : getDepartmentOrThrow(request.departmentId());
        Position position = employee.getPosition().getId().equals(request.positionId())
                ? employee.getPosition()
                : getPositionOrThrow(request.positionId());

        applyRequest(employee, request, code, email, department, position);
        if (currentUser.getRole() == Role.ADMIN && request.baseSalary() != null) {
            employee.setBaseSalary(request.baseSalary().setScale(0, RoundingMode.HALF_UP));
        }
        if (employee.getStatus() == EmployeeStatus.RESIGNED) {
            if (currentUser.getRole() == Role.ADMIN && request.resignedDate() != null) {
                employee.setResignedDate(request.resignedDate());
            } else if (!wasResigned || employee.getResignedDate() == null) {
                employee.setResignedDate(LocalDate.now(clock));
            }
        } else {
            employee.setResignedDate(null);
        }
        Employee savedEmployee = employeeRepository.save(employee);

        appUserRepository.findByEmployeeId(savedEmployee.getId()).ifPresent(account -> {
            account.setUsername(code);
            account.setDisplayName(savedEmployee.getFullName());
            if (currentUser.getRole() == Role.ADMIN && request.role() != null) {
                account.setRole(request.role());
            }
            account.setEnabled(savedEmployee.getStatus() == EmployeeStatus.ACTIVE);
            appUserRepository.save(account);
            savedEmployee.setUser(account);
        });

        if (savedEmployee.getStatus() == EmployeeStatus.RESIGNED) {
            leaveService.cancelLeavesOnResignation(savedEmployee.getId(), savedEmployee.getResignedDate());
        }

        return toResponse(savedEmployee, currentUser.getRole() == Role.ADMIN);
    }

    public void softDelete(Long id) {
        CustomUserDetails currentUser = SecurityUtils.getCurrentUser();
        if (currentUser.getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Chỉ Admin mới có quyền chuyển nhân viên sang trạng thái nghỉ việc");
        }

        Employee employee = getEmployeeOrThrow(id);
        if (employee.getId().equals(currentUser.getEmployeeId())) {
            throw new BadRequestException(
                    "Admin không thể tự chuyển tài khoản của chính mình sang trạng thái nghỉ việc");
        }
        AppUser existingAccount = employee.getUser();
        if (existingAccount != null
                && existingAccount.getRole() == Role.ADMIN
                && existingAccount.isEnabled()
                && employee.getStatus() == EmployeeStatus.ACTIVE
                && appUserRepository.countByRoleAndEnabledTrueAndEmployeeIdNot(Role.ADMIN, employee.getId()) == 0) {
            throw new BadRequestException(
                    "Không thể vô hiệu hóa tài khoản Admin đang hoạt động cuối cùng của hệ thống");
        }
        boolean wasResigned = employee.getStatus() == EmployeeStatus.RESIGNED;
        employee.setStatus(EmployeeStatus.RESIGNED);
        if (!wasResigned || employee.getResignedDate() == null) {
            employee.setResignedDate(LocalDate.now(clock));
        }
        employeeRepository.save(employee);

        appUserRepository.findByEmployeeId(employee.getId()).ifPresent(account -> {
            account.setEnabled(false);
            appUserRepository.save(account);
        });

        leaveService.cancelLeavesOnResignation(employee.getId(), employee.getResignedDate());
    }

    private Role resolveRoleForCreate(CustomUserDetails currentUser, Role requestedRole) {
        if (requestedRole == Role.ADMIN) {
            throw new BadRequestException(
                    "Không thể gán vai trò Admin cho nhân viên; tài khoản Admin là tài khoản hệ thống riêng");
        }
        if (currentUser.getRole() == Role.MANAGER) {
            if (requestedRole != null && requestedRole != Role.EMPLOYEE) {
                throw new AccessDeniedException("Quản lý chỉ được tạo tài khoản với vai trò Nhân viên");
            }
            return Role.EMPLOYEE;
        }
        return requestedRole != null ? requestedRole : Role.EMPLOYEE;
    }

    private void validateUniqueFields(String code, String email, Long excludeId) {
        boolean codeExists = (excludeId == null)
                ? employeeRepository.existsByEmployeeCode(code)
                : employeeRepository.existsByEmployeeCodeAndIdNot(code, excludeId);
        if (codeExists) {
            throw new DuplicateResourceException("Mã nhân viên '" + code + "' đã tồn tại");
        }

        if (email != null) {
            boolean emailExists = (excludeId == null)
                    ? employeeRepository.existsByEmail(email)
                    : employeeRepository.existsByEmailAndIdNot(email, excludeId);
            if (emailExists) {
                throw new DuplicateResourceException("Email '" + email + "' đã tồn tại");
            }
        }
    }

    private void applyRequest(
            Employee employee,
            EmployeeRequest request,
            String code,
            String email,
            Department department,
            Position position) {
        employee.setEmployeeCode(code);
        employee.setFullName(request.fullName().trim());
        employee.setDateOfBirth(request.dateOfBirth());
        employee.setGender(request.gender());
        employee.setPhone(normalizeNullable(request.phone()));
        employee.setEmail(email);
        employee.setAddress(normalizeNullable(request.address()));
        employee.setDepartment(department);
        employee.setPosition(position);
        employee.setHireDate(request.hireDate());
        if (request.status() != null) {
            employee.setStatus(request.status());
        }
    }

    private String normalizeNullable(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private String validateAndNormalizeAvatar(String rawAvatar) {
        if (!StringUtils.hasText(rawAvatar)) {
            return null;
        }
        String trimmed = rawAvatar.trim();
        if (ALLOWED_AVATAR_PRESETS.contains(trimmed)) {
            return trimmed;
        }
        if (trimmed.length() <= MAX_AVATAR_LENGTH && AVATAR_DATA_URL_PATTERN.matcher(trimmed).matches()) {
            return trimmed;
        }
        throw new BadRequestException(
                "Ảnh/icon đại diện không hợp lệ hoặc vượt quá dung lượng cho phép (tối đa ~300KB, định dạng PNG/JPEG/WEBP/GIF)");
    }

    private Employee getEmployeeOrThrow(Long id) {
        return employeeRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy nhân viên với id: " + id));
    }

    private Department getDepartmentOrThrow(Long id) {
        return departmentRepository.findByIdAndActiveTrue(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phòng ban với id: " + id));
    }

    private Position getPositionOrThrow(Long id) {
        return positionRepository.findByIdAndActiveTrue(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy chức vụ với id: " + id));
    }

    private EmployeeResponse toResponse(Employee employee, boolean includeBaseSalary) {
        AppUser user = employee.getUser();
        return new EmployeeResponse(
                employee.getId(),
                employee.getEmployeeCode(),
                employee.getFullName(),
                employee.getDateOfBirth(),
                employee.getGender(),
                employee.getPhone(),
                employee.getEmail(),
                employee.getAddress(),
                employee.getDepartment().getId(),
                employee.getDepartment().getName(),
                employee.getPosition().getId(),
                employee.getPosition().getName(),
                employee.getHireDate(),
                employee.getStatus(),
                employee.getCreatedAt(),
                employee.getUpdatedAt(),
                user != null ? user.getUsername() : null,
                user != null ? user.getRole() : null,
                includeBaseSalary ? employee.getBaseSalary() : null,
                employee.getResignedDate(),
                employee.getAvatar()
        );
    }
}
