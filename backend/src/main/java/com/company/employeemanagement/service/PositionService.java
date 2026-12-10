package com.company.employeemanagement.service;

import com.company.employeemanagement.dto.PositionRequest;
import com.company.employeemanagement.dto.PositionResponse;
import com.company.employeemanagement.entity.EmployeeStatus;
import com.company.employeemanagement.entity.Position;
import com.company.employeemanagement.exception.DuplicateResourceException;
import com.company.employeemanagement.exception.ResourceNotFoundException;
import com.company.employeemanagement.repository.EmployeeRepository;
import com.company.employeemanagement.repository.PositionRepository;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@Transactional
public class PositionService {

    private final PositionRepository positionRepository;
    private final EmployeeRepository employeeRepository;

    public PositionService(
            PositionRepository positionRepository,
            EmployeeRepository employeeRepository) {
        this.positionRepository = positionRepository;
        this.employeeRepository = employeeRepository;
    }

    @Transactional(readOnly = true)
    public List<PositionResponse> findAll() {
        Map<Long, Long> activeCounts = employeeRepository
                .countGroupedByPositionAndStatus(EmployeeStatus.ACTIVE)
                .stream()
                .collect(Collectors.toMap(row -> (Long) row[0], row -> (Long) row[1]));

        return positionRepository.findByActiveTrue(Sort.by(Sort.Direction.ASC, "name"))
                .stream()
                .map(p -> toResponse(p, activeCounts.getOrDefault(p.getId(), 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public PositionResponse findById(Long id) {
        Position position = getActiveOrThrow(id);
        long activeCount = employeeRepository.countByPositionIdAndStatus(id, EmployeeStatus.ACTIVE);
        return toResponse(position, activeCount);
    }

    public PositionResponse create(PositionRequest request) {
        String code = request.code().trim();
        String name = request.name().trim();
        validateUnique(code, name, null);

        Position position = new Position();
        position.setCode(code);
        position.setName(name);
        position.setDescription(normalizeNullable(request.description()));
        position.setActive(true);
        return toResponse(positionRepository.save(position), 0L);
    }

    public PositionResponse update(Long id, PositionRequest request) {
        Position position = getActiveOrThrow(id);
        String code = request.code().trim();
        String name = request.name().trim();
        validateUnique(code, name, id);

        position.setCode(code);
        position.setName(name);
        position.setDescription(normalizeNullable(request.description()));
        long activeCount = employeeRepository.countByPositionIdAndStatus(id, EmployeeStatus.ACTIVE);
        return toResponse(positionRepository.save(position), activeCount);
    }

    public void delete(Long id) {
        Position position = getActiveOrThrow(id);
        long activeCount = employeeRepository.countByPositionIdAndStatus(id, EmployeeStatus.ACTIVE);
        if (activeCount > 0) {
            throw new DuplicateResourceException(
                    "Không thể xóa chức vụ '" + position.getName()
                            + "' vì đang có " + activeCount + " nhân viên đang làm việc");
        }
        long totalCount = employeeRepository.countByPositionId(id);
        if (totalCount > 0) {
            // Preserve foreign-key history for RESIGNED employees while hiding the position
            position.setActive(false);
            positionRepository.save(position);
        } else {
            positionRepository.delete(position);
        }
    }

    private void validateUnique(String code, String name, Long excludeId) {
        boolean codeExists = (excludeId == null)
                ? positionRepository.existsByCodeIgnoreCase(code)
                : positionRepository.existsByCodeIgnoreCaseAndIdNot(code, excludeId);
        if (codeExists) {
            throw new DuplicateResourceException("Mã chức vụ '" + code + "' đã tồn tại");
        }

        boolean nameExists = (excludeId == null)
                ? positionRepository.existsByNameIgnoreCase(name)
                : positionRepository.existsByNameIgnoreCaseAndIdNot(name, excludeId);
        if (nameExists) {
            throw new DuplicateResourceException("Tên chức vụ '" + name + "' đã tồn tại");
        }
    }

    private Position getActiveOrThrow(Long id) {
        return positionRepository.findByIdAndActiveTrue(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy chức vụ với id: " + id));
    }

    private String normalizeNullable(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private PositionResponse toResponse(Position p, long employeeCount) {
        return new PositionResponse(p.getId(), p.getCode(), p.getName(), p.getDescription(), employeeCount);
    }
}
