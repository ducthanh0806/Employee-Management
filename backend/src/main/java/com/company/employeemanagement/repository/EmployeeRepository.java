package com.company.employeemanagement.repository;

import com.company.employeemanagement.entity.Employee;
import com.company.employeemanagement.entity.EmployeeStatus;
import com.company.employeemanagement.entity.Role;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {

    boolean existsByEmployeeCode(String employeeCode);

    boolean existsByEmployeeCodeAndIdNot(String employeeCode, Long id);

    boolean existsByEmail(String email);

    boolean existsByEmailAndIdNot(String email, Long id);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    Optional<Employee> findByEmployeeCodeIgnoreCase(String employeeCode);

    long countByDepartmentId(Long departmentId);

    long countByDepartmentIdAndStatus(Long departmentId, EmployeeStatus status);

    long countByPositionId(Long positionId);

    long countByPositionIdAndStatus(Long positionId, EmployeeStatus status);

    @Query("SELECT e.department.id, COUNT(e) FROM Employee e WHERE e.status = :status GROUP BY e.department.id")
    List<Object[]> countGroupedByDepartmentAndStatus(@Param("status") EmployeeStatus status);

    @Query("SELECT e.position.id, COUNT(e) FROM Employee e WHERE e.status = :status GROUP BY e.position.id")
    List<Object[]> countGroupedByPositionAndStatus(@Param("status") EmployeeStatus status);

    @EntityGraph(attributePaths = {"department", "position", "user"})
    Optional<Employee> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {"department", "position", "user"})
    @Query("""
            SELECT e FROM Employee e
            WHERE (CAST(:keyword AS string) IS NULL
                   OR LOWER(e.fullName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
                   OR LOWER(e.employeeCode) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
                   OR LOWER(COALESCE(e.email, '')) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')))
              AND (:departmentId IS NULL OR e.department.id = :departmentId)
              AND (:positionId IS NULL OR e.position.id = :positionId)
              AND (:status IS NULL OR e.status = :status)
            """)
    Page<Employee> search(
            @Param("keyword") String keyword,
            @Param("departmentId") Long departmentId,
            @Param("positionId") Long positionId,
            @Param("status") EmployeeStatus status,
            Pageable pageable);

    default Page<Employee> search(
            String keyword,
            Long departmentId,
            EmployeeStatus status,
            Pageable pageable) {
        return search(keyword, departmentId, null, status, pageable);
    }

    @EntityGraph(attributePaths = {"department", "position", "user"})
    @Query("""
            SELECT e FROM Employee e
            LEFT JOIN e.user u
            WHERE (CAST(:keyword AS string) IS NULL
                   OR LOWER(e.fullName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
                   OR LOWER(e.employeeCode) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
                   OR LOWER(COALESCE(e.email, '')) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')))
              AND (:departmentId IS NULL OR e.department.id = :departmentId)
              AND (:positionId IS NULL OR e.position.id = :positionId)
              AND (:status IS NULL OR e.status = :status)
              AND (:role IS NULL OR u.role = :role)
            """)
    Page<Employee> searchWithRole(
            @Param("keyword") String keyword,
            @Param("departmentId") Long departmentId,
            @Param("positionId") Long positionId,
            @Param("status") EmployeeStatus status,
            @Param("role") Role role,
            Pageable pageable);

    long countByStatus(EmployeeStatus status);

    long countByHireDateBetween(LocalDate startDate, LocalDate endDate);

    long countByDepartmentIdAndHireDateBetween(Long departmentId, LocalDate startDate, LocalDate endDate);

    long countByStatusAndResignedDateBetween(EmployeeStatus status, LocalDate startDate, LocalDate endDate);

    long countByDepartmentIdAndStatusAndResignedDateBetween(
            Long departmentId, EmployeeStatus status, LocalDate startDate, LocalDate endDate);

    long countByStatusAndResignedDateIsNull(EmployeeStatus status);

    long countByDepartmentIdAndStatusAndResignedDateIsNull(Long departmentId, EmployeeStatus status);

    @EntityGraph(attributePaths = {"department", "position"})
    @Query("""
            SELECT e FROM Employee e
            WHERE (CAST(:keyword AS string) IS NULL
                   OR LOWER(e.fullName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
                   OR LOWER(e.employeeCode) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
                   OR LOWER(COALESCE(e.email, '')) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')))
              AND (:departmentId IS NULL OR e.department.id = :departmentId)
              AND (:positionId IS NULL OR e.position.id = :positionId)
              AND (:status IS NULL OR e.status = :status)
            ORDER BY e.employeeCode ASC
            """)
    List<Employee> searchForExport(
            @Param("keyword") String keyword,
            @Param("departmentId") Long departmentId,
            @Param("positionId") Long positionId,
            @Param("status") EmployeeStatus status);
}
