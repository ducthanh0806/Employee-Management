package com.company.employeemanagement.repository;

import com.company.employeemanagement.entity.AttendanceRecord;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AttendanceRecordRepository extends JpaRepository<AttendanceRecord, Long> {

    @EntityGraph(attributePaths = {"employee", "employee.department", "adjustedBy", "adjustedByUser"})
    Optional<AttendanceRecord> findByEmployeeIdAndWorkDate(Long employeeId, LocalDate workDate);

    @EntityGraph(attributePaths = {"employee", "employee.department", "adjustedBy", "adjustedByUser"})
    List<AttendanceRecord> findByEmployeeIdAndWorkDateBetweenOrderByWorkDateAsc(
            Long employeeId, LocalDate startDate, LocalDate endDate);

    @EntityGraph(attributePaths = {"employee", "employee.department", "adjustedBy", "adjustedByUser"})
    List<AttendanceRecord> findByEmployeeIdInAndWorkDateBetween(
            Collection<Long> employeeIds, LocalDate startDate, LocalDate endDate);

    @EntityGraph(attributePaths = {"employee", "employee.department"})
    List<AttendanceRecord> findByWorkDate(LocalDate workDate);
}
