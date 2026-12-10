package com.company.employeemanagement.security;

import com.company.employeemanagement.entity.AppUser;
import com.company.employeemanagement.entity.Employee;
import com.company.employeemanagement.entity.EmployeeStatus;
import com.company.employeemanagement.entity.Role;
import java.util.Collection;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

public class CustomUserDetails implements UserDetails {

    private final Long userId;
    private final String username;
    private final String passwordHash;
    private final Role role;
    private final Long employeeId;
    private final String employeeCode;
    private final String fullName;
    private final Long departmentId;
    private final String departmentName;
    private final String avatar;
    private final boolean enabled;
    private final boolean mustChangePassword;
    private final long tokenVersion;

    public CustomUserDetails(AppUser user) {
        Employee employee = user.getEmployee();
        this.userId = user.getId();
        this.username = user.getUsername();
        this.passwordHash = user.getPasswordHash();
        this.role = user.getRole();
        this.employeeId = employee != null ? employee.getId() : null;
        this.employeeCode = employee != null ? employee.getEmployeeCode() : null;
        this.fullName = user.resolveDisplayName();
        this.departmentId = (employee != null && employee.getDepartment() != null)
                ? employee.getDepartment().getId()
                : null;
        this.departmentName = (employee != null && employee.getDepartment() != null)
                ? employee.getDepartment().getName()
                : null;
        this.avatar = employee != null ? employee.getAvatar() : null;
        this.enabled = user.isEnabled() && (employee == null || employee.getStatus() == EmployeeStatus.ACTIVE);
        this.mustChangePassword = user.isMustChangePassword();
        this.tokenVersion = user.getTokenVersion();
    }

    public Long getUserId() {
        return userId;
    }

    public Role getRole() {
        return role;
    }

    public Long getEmployeeId() {
        return employeeId;
    }

    public String getEmployeeCode() {
        return employeeCode;
    }

    public String getFullName() {
        return fullName;
    }

    public Long getDepartmentId() {
        return departmentId;
    }

    public String getDepartmentName() {
        return departmentName;
    }

    public String getAvatar() {
        return avatar;
    }

    public boolean isMustChangePassword() {
        return mustChangePassword;
    }

    public long getTokenVersion() {
        return tokenVersion;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }
}
