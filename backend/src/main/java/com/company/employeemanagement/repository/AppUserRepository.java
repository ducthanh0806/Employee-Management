package com.company.employeemanagement.repository;

import com.company.employeemanagement.entity.AppUser;
import com.company.employeemanagement.entity.Role;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    @EntityGraph(attributePaths = {"employee", "employee.department", "employee.position"})
    Optional<AppUser> findByUsernameIgnoreCase(String username);

    Optional<AppUser> findByEmployeeId(Long employeeId);

    List<AppUser> findByRoleAndEnabledTrue(Role role);

    List<AppUser> findByRoleAndEnabledTrueAndEmployeeDepartmentId(Role role, Long departmentId);

    boolean existsByUsernameIgnoreCase(String username);

    boolean existsByUsernameIgnoreCaseAndEmployeeIdNot(String username, Long employeeId);

    long countByRoleAndEnabledTrueAndEmployeeIdNot(Role role, Long employeeId);
}
