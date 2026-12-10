package com.company.employeemanagement.repository;

import com.company.employeemanagement.entity.AttendancePersonalNote;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AttendancePersonalNoteRepository extends JpaRepository<AttendancePersonalNote, Long> {

    Optional<AttendancePersonalNote> findByEmployeeIdAndWorkDate(Long employeeId, LocalDate workDate);

    List<AttendancePersonalNote> findByEmployeeIdAndWorkDateBetween(
            Long employeeId, LocalDate startDate, LocalDate endDate);
}
