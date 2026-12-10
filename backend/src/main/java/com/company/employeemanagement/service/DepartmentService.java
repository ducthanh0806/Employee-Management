package com.company.employeemanagement.service;

import com.company.employeemanagement.dto.DepartmentRequest;
import com.company.employeemanagement.dto.DepartmentResponse;
import com.company.employeemanagement.entity.Department;
import com.company.employeemanagement.entity.EmployeeStatus;
import com.company.employeemanagement.exception.DuplicateResourceException;
import com.company.employeemanagement.exception.ResourceNotFoundException;
import com.company.employeemanagement.repository.DepartmentRepository;
import com.company.employeemanagement.repository.EmployeeRepository;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@Transactional
public class DepartmentService {

    private final DepartmentRepository departmentRepository;
    private final EmployeeRepository employeeRepository;

    public DepartmentService(
            DepartmentRepository departmentRepository,
            EmployeeRepository employeeRepository) {
        this.departmentRepository = departmentRepository;
        this.employeeRepository = employeeRepository;
    }

    @Transactional(readOnly = true)
    public List<DepartmentResponse> findAll() {
        Map<Long, Long> activeCounts = employeeRepository
                .countGroupedByDepartmentAndStatus(EmployeeStatus.ACTIVE)
                .stream()
                .collect(Collectors.toMap(row -> (Long) row[0], row -> (Long) row[1]));

        return departmentRepository.findByActiveTrue(Sort.by(Sort.Direction.ASC, "name"))
                .stream()
                .map(d -> toResponse(d, activeCounts.getOrDefault(d.getId(), 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public DepartmentResponse findById(Long id) {
        Department department = getActiveOrThrow(id);
        long activeCount = employeeRepository.countByDepartmentIdAndStatus(id, EmployeeStatus.ACTIVE);
        return toResponse(department, activeCount);
    }

    public DepartmentResponse create(DepartmentRequest request) {
        String code = request.code().trim();
        String name = request.name().trim();
        validateUnique(code, name, null);

        Department department = new Department();
        department.setCode(code);
        department.setName(name);
        department.setDescription(normalizeNullable(request.description()));
        department.setActive(true);
        return toResponse(departmentRepository.save(department), 0L);
    }

    public DepartmentResponse update(Long id, DepartmentRequest request) {
        Department department = getActiveOrThrow(id);
        String code = request.code().trim();
        String name = request.name().trim();
        validateUnique(code, name, id);

        department.setCode(code);
        department.setName(name);
        department.setDescription(normalizeNullable(request.description()));
        long activeCount = employeeRepository.countByDepartmentIdAndStatus(id, EmployeeStatus.ACTIVE);
        return toResponse(departmentRepository.save(department), activeCount);
    }

    public void delete(Long id) {
        Department department = getActiveOrThrow(id);
        long activeCount = employeeRepository.countByDepartmentIdAndStatus(id, EmployeeStatus.ACTIVE);
        if (activeCount > 0) {
            throw new DuplicateResourceException(
                    "Không thể xóa phòng ban '" + department.getName()
                            + "' vì đang có " + activeCount + " nhân viên đang làm việc");
        }
        long totalCount = employeeRepository.countByDepartmentId(id);
        if (totalCount > 0) {
            // Preserve foreign-key history for RESIGNED employees while hiding the department
            department.setActive(false);
            departmentRepository.save(department);
        } else {
            departmentRepository.delete(department);
        }
    }

    private void validateUnique(String code, String name, Long excludeId) {
        boolean codeExists = (excludeId == null)
                ? departmentRepository.existsByCodeIgnoreCase(code)
                : departmentRepository.existsByCodeIgnoreCaseAndIdNot(code, excludeId);
        if (codeExists) {
            throw new DuplicateResourceException("Mã phòng ban '" + code + "' đã tồn tại");
        }

        boolean nameExists = (excludeId == null)
                ? departmentRepository.existsByNameIgnoreCase(name)
                : departmentRepository.existsByNameIgnoreCaseAndIdNot(name, excludeId);
        if (nameExists) {
            throw new DuplicateResourceException("Tên phòng ban '" + name + "' đã tồn tại");
        }
    }

    private Department getActiveOrThrow(Long id) {
        return departmentRepository.findByIdAndActiveTrue(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phòng ban với id: " + id));
    }

    private String normalizeNullable(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private DepartmentResponse toResponse(Department d, long employeeCount) {
        return new DepartmentResponse(d.getId(), d.getCode(), d.getName(), d.getDescription(), employeeCount);
    }
}
