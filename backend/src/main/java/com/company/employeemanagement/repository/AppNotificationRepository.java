package com.company.employeemanagement.repository;

import com.company.employeemanagement.entity.AppNotification;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AppNotificationRepository extends JpaRepository<AppNotification, Long> {

    List<AppNotification> findByRecipientUserIdOrderByCreatedAtDesc(Long recipientUserId, Pageable pageable);

    long countByRecipientUserIdAndReadFalse(Long recipientUserId);

    Optional<AppNotification> findByIdAndRecipientUserId(Long id, Long recipientUserId);

    Optional<AppNotification> findByRecipientUserIdAndDedupKey(Long recipientUserId, String dedupKey);

    @Modifying
    @Query("UPDATE AppNotification n SET n.read = true, n.readAt = :readAt WHERE n.recipientUser.id = :userId AND n.read = false")
    int markAllAsReadByRecipientUserId(@Param("userId") Long userId, @Param("readAt") LocalDateTime readAt);

    @Modifying
    @Query("UPDATE AppNotification n SET n.read = true, n.readAt = :readAt WHERE n.dedupKey LIKE :dedupKeyPrefix AND n.read = false")
    int markAsReadByDedupKeyPrefix(@Param("dedupKeyPrefix") String dedupKeyPrefix, @Param("readAt") LocalDateTime readAt);
}
