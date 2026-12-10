package com.company.employeemanagement.repository;

import com.company.employeemanagement.entity.PayrollRecord;
import com.company.employeemanagement.entity.PayrollStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PayrollRecordRepository extends JpaRepository<PayrollRecord, Long> {

    @EntityGraph(attributePaths = {"employee", "employee.department", "employee.position", "finalizedBy", "finalizedByUser"})
    Optional<PayrollRecord> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {"employee", "employee.department", "employee.position", "finalizedBy", "finalizedByUser"})
    Optional<PayrollRecord> findByEmployeeIdAndYearAndMonth(Long employeeId, int year, int month);

    @EntityGraph(attributePaths = {"employee", "employee.department", "employee.position", "finalizedBy", "finalizedByUser"})
    Optional<PayrollRecord> findByEmployeeIdAndYearAndMonthAndStatus(
            Long employeeId, int year, int month, PayrollStatus status);

    @EntityGraph(attributePaths = {"employee", "employee.department", "employee.position", "finalizedBy", "finalizedByUser"})
    List<PayrollRecord> findByYearAndMonth(int year, int month);

    @EntityGraph(attributePaths = {"employee", "employee.department", "employee.position", "finalizedBy", "finalizedByUser"})
    @Query("""
            SELECT pr FROM PayrollRecord pr
            WHERE pr.year = :year
              AND pr.month = :month
              AND (:departmentId IS NULL OR pr.employee.department.id = :departmentId)
              AND (:status IS NULL OR pr.status = :status)
              AND (CAST(:keyword AS string) IS NULL
                   OR LOWER(pr.employee.fullName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
                   OR LOWER(pr.employee.employeeCode) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')))
            """)
    Page<PayrollRecord> search(
            @Param("year") int year,
            @Param("month") int month,
            @Param("departmentId") Long departmentId,
            @Param("status") PayrollStatus status,
            @Param("keyword") String keyword,
            Pageable pageable);
}
