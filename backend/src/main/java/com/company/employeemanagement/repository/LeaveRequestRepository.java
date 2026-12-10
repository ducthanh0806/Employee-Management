package com.company.employeemanagement.repository;

import com.company.employeemanagement.entity.LeaveRequest;
import com.company.employeemanagement.entity.LeaveStatus;
import com.company.employeemanagement.entity.LeaveType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long> {

    @EntityGraph(attributePaths = {"employee", "employee.department", "employee.user", "reviewer", "reviewerUser"})
    Optional<LeaveRequest> findWithDetailsById(Long id);

    List<LeaveRequest> findByEmployeeIdAndStatusIn(Long employeeId, Collection<LeaveStatus> statuses);

    @Query("""
            SELECT COUNT(lr) > 0 FROM LeaveRequest lr
            WHERE lr.employee.id = :employeeId
              AND lr.status IN :statuses
              AND (:excludeId IS NULL OR lr.id <> :excludeId)
              AND lr.startDate <= :endDate
              AND lr.endDate >= :startDate
            """)
    boolean existsOverlapping(
            @Param("employeeId") Long employeeId,
            @Param("statuses") Collection<LeaveStatus> statuses,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("excludeId") Long excludeId);

    @Query("""
            SELECT lr FROM LeaveRequest lr
            WHERE lr.employee.id = :employeeId
              AND lr.status IN :statuses
              AND (:excludeId IS NULL OR lr.id <> :excludeId)
              AND lr.startDate <= :endDate
              AND lr.endDate >= :startDate
            """)
    List<LeaveRequest> findOverlappingActive(
            @Param("employeeId") Long employeeId,
            @Param("statuses") Collection<LeaveStatus> statuses,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("excludeId") Long excludeId);

    @Query("""
            SELECT COALESCE(SUM(lr.leaveMinutes), 0) FROM LeaveRequest lr
            WHERE lr.employee.id = :employeeId
              AND lr.leaveType IN :leaveTypes
              AND lr.status IN :statuses
              AND lr.startDate >= :yearStart
              AND lr.endDate <= :yearEnd
            """)
    int sumMinutesByEmployeeAndTypesAndStatusInYear(
            @Param("employeeId") Long employeeId,
            @Param("leaveTypes") Collection<LeaveType> leaveTypes,
            @Param("statuses") Collection<LeaveStatus> statuses,
            @Param("yearStart") LocalDate yearStart,
            @Param("yearEnd") LocalDate yearEnd);

    @Query("""
            SELECT lr FROM LeaveRequest lr
            WHERE lr.employee.id = :employeeId
              AND lr.status = com.company.employeemanagement.entity.LeaveStatus.APPROVED
              AND lr.durationType = com.company.employeemanagement.entity.LeaveDurationType.HOURLY
              AND lr.startDate = :workDate
            ORDER BY lr.startTime ASC
            """)
    List<LeaveRequest> findApprovedHourlyByEmployeeAndDate(
            @Param("employeeId") Long employeeId,
            @Param("workDate") LocalDate workDate);

    @EntityGraph(attributePaths = {"employee", "employee.department", "employee.user", "reviewer", "reviewerUser"})
    @Query("""
            SELECT lr FROM LeaveRequest lr
            WHERE lr.employee.id = :employeeId
              AND (:status IS NULL OR lr.status = :status)
              AND (:leaveType IS NULL OR lr.leaveType = :leaveType)
            """)
    Page<LeaveRequest> findByEmployee(
            @Param("employeeId") Long employeeId,
            @Param("status") LeaveStatus status,
            @Param("leaveType") LeaveType leaveType,
            Pageable pageable);

    @EntityGraph(attributePaths = {"employee", "employee.department", "employee.user", "reviewer", "reviewerUser"})
    @Query("""
            SELECT lr FROM LeaveRequest lr
            WHERE (:departmentId IS NULL OR lr.employee.department.id = :departmentId)
              AND (:status IS NULL OR lr.status = :status)
              AND (:leaveType IS NULL OR lr.leaveType = :leaveType)
              AND (CAST(:keyword AS string) IS NULL
                   OR LOWER(lr.employee.fullName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
                   OR LOWER(lr.employee.employeeCode) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')))
            """)
    Page<LeaveRequest> search(
            @Param("departmentId") Long departmentId,
            @Param("status") LeaveStatus status,
            @Param("leaveType") LeaveType leaveType,
            @Param("keyword") String keyword,
            Pageable pageable);
}
