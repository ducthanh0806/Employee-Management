package com.company.employeemanagement.repository;

import com.company.employeemanagement.entity.PasswordResetRequest;
import com.company.employeemanagement.entity.PasswordResetStatus;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PasswordResetRequestRepository extends JpaRepository<PasswordResetRequest, Long> {

    @Modifying
    @Query("UPDATE PasswordResetRequest r SET r.status = com.company.employeemanagement.entity.PasswordResetStatus.EXPIRED WHERE r.status = com.company.employeemanagement.entity.PasswordResetStatus.PENDING AND r.expiresAt <= :now")
    int expirePendingBefore(@Param("now") LocalDateTime now);

    @Modifying
    @Query("UPDATE PasswordResetRequest r SET r.status = com.company.employeemanagement.entity.PasswordResetStatus.EXPIRED WHERE r.targetUser.id = :targetUserId AND r.status = com.company.employeemanagement.entity.PasswordResetStatus.PENDING AND r.expiresAt <= :now")
    int expirePendingForUserBefore(@Param("targetUserId") Long targetUserId, @Param("now") LocalDateTime now);

    boolean existsByTargetUserIdAndStatusAndExpiresAtAfter(
            Long targetUserId,
            PasswordResetStatus status,
            LocalDateTime now);

    Optional<PasswordResetRequest> findFirstByTargetUserIdAndStatusAndExpiresAtAfterOrderByRequestedAtDesc(
            Long targetUserId,
            PasswordResetStatus status,
            LocalDateTime now);

    @EntityGraph(attributePaths = {
            "targetUser",
            "targetUser.employee",
            "targetUser.employee.department",
            "processedByUser",
            "processedByUser.employee"
    })
    @Query("SELECT r FROM PasswordResetRequest r WHERE (:status IS NULL OR r.status = :status)")
    Page<PasswordResetRequest> findAllWithDetails(
            @Param("status") PasswordResetStatus status,
            Pageable pageable);

    @EntityGraph(attributePaths = {
            "targetUser",
            "targetUser.employee",
            "targetUser.employee.department",
            "processedByUser",
            "processedByUser.employee"
    })
    Optional<PasswordResetRequest> findWithDetailsById(Long id);
}
