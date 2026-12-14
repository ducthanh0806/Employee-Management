package com.company.employeemanagement.service;

import com.company.employeemanagement.dto.HolidayRequest;
import com.company.employeemanagement.dto.HolidayResponse;
import com.company.employeemanagement.entity.AttendanceRecord;
import com.company.employeemanagement.entity.AttendanceStatus;
import com.company.employeemanagement.entity.Holiday;
import com.company.employeemanagement.entity.Role;
import com.company.employeemanagement.exception.BadRequestException;
import com.company.employeemanagement.exception.DuplicateResourceException;
import com.company.employeemanagement.exception.ResourceNotFoundException;
import com.company.employeemanagement.repository.AttendanceRecordRepository;
import com.company.employeemanagement.repository.HolidayRepository;
import com.company.employeemanagement.security.SecurityUtils;
import java.time.LocalDate;
import java.util.List;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class HolidayService {

    private final HolidayRepository holidayRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final AttendanceService attendanceService;

    public HolidayService(
            HolidayRepository holidayRepository,
            AttendanceRecordRepository attendanceRecordRepository,
            AttendanceService attendanceService) {
        this.holidayRepository = holidayRepository;
        this.attendanceRecordRepository = attendanceRecordRepository;
        this.attendanceService = attendanceService;
    }

    @Transactional(readOnly = true)
    public List<HolidayResponse> findAll(Integer year) {
        List<Holiday> holidays;
        if (year != null) {
            if (year < 2000 || year > 2100) {
                throw new BadRequestException("Năm không hợp lệ (2000 - 2100)");
            }
            holidays = holidayRepository.findByHolidayDateBetweenOrderByHolidayDateAsc(
                    LocalDate.of(year, 1, 1),
                    LocalDate.of(year, 12, 31));
        } else {
            holidays = holidayRepository.findAllByOrderByHolidayDateAsc();
        }
        return holidays.stream().map(this::toResponse).toList();
    }

    public HolidayResponse create(HolidayRequest request) {
        if (SecurityUtils.getCurrentUser().getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Chỉ Admin mới có quyền thêm ngày lễ");
        }
        if (holidayRepository.existsByHolidayDate(request.holidayDate())) {
            throw new DuplicateResourceException("Ngày lễ " + request.holidayDate() + " đã tồn tại");
        }

        Holiday holiday = new Holiday();
        holiday.setHolidayDate(request.holidayDate());
        holiday.setName(request.name().trim());
        Holiday saved = holidayRepository.saveAndFlush(holiday);
        recalculateAttendanceOnDate(saved.getHolidayDate());
        return toResponse(saved);
    }

    public HolidayResponse update(Long id, HolidayRequest request) {
        if (SecurityUtils.getCurrentUser().getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Chỉ Admin mới có quyền cập nhật ngày lễ");
        }
        Holiday holiday = holidayRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy ngày lễ với id: " + id));
        if (holidayRepository.existsByHolidayDateAndIdNot(request.holidayDate(), id)) {
            throw new DuplicateResourceException("Ngày lễ " + request.holidayDate() + " đã tồn tại");
        }

        LocalDate oldDate = holiday.getHolidayDate();
        holiday.setHolidayDate(request.holidayDate());
        holiday.setName(request.name().trim());
        Holiday saved = holidayRepository.saveAndFlush(holiday);

        recalculateAttendanceOnDate(oldDate);
        if (!oldDate.equals(saved.getHolidayDate())) {
            recalculateAttendanceOnDate(saved.getHolidayDate());
        }
        return toResponse(saved);
    }

    public void delete(Long id) {
        if (SecurityUtils.getCurrentUser().getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Chỉ Admin mới có quyền xóa ngày lễ");
        }
        Holiday holiday = holidayRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy ngày lễ với id: " + id));
        LocalDate holidayDate = holiday.getHolidayDate();
        holidayRepository.delete(holiday);
        holidayRepository.flush();
        recalculateAttendanceOnDate(holidayDate);
    }

    private void recalculateAttendanceOnDate(LocalDate date) {
        for (AttendanceRecord record : attendanceRecordRepository.findByWorkDate(date)) {
            if (record.getStatus() != AttendanceStatus.ON_LEAVE) {
                attendanceService.recalculateAttendanceForDate(record.getEmployee().getId(), date);
            }
        }
    }

    private HolidayResponse toResponse(Holiday holiday) {
        return new HolidayResponse(
                holiday.getId(),
                holiday.getHolidayDate(),
                holiday.getName(),
                holiday.getCreatedAt());
    }
}
