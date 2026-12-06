package cl.simple.repo

import cl.simple.model.*
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.transaction.annotation.Transactional
import jakarta.persistence.LockModeType
import java.time.LocalDateTime

interface UserNotificationPreferenceRepository : JpaRepository<UserNotificationPreference, Long>

interface UserRepository : JpaRepository<User, Long> {
    fun findByEmail(email: String): User?
    fun findAllByRoleIn(roles: Collection<Role>): List<User>
}

interface AlertRepository : JpaRepository<Alert, Long> {
    fun findAllByOrderByCreatedAtDesc(): List<Alert>
    fun findAllByCreatedByOrderByCreatedAtDesc(createdBy: Long): List<Alert>
}

interface AlertStatusHistoryRepository : JpaRepository<AlertStatusHistory, Long> {
    fun findAllByAlertIdOrderByChangedAtDesc(alertId: Long): List<AlertStatusHistory>
}

interface UserNotificationRepository : JpaRepository<UserNotification, Long> {
    fun findTop100ByRecipientIdOrderByCreatedAtDesc(recipientId: Long): List<UserNotification>
    fun countByRecipientIdAndReadAtIsNull(recipientId: Long): Long
    fun findByIdAndRecipientId(id: Long, recipientId: Long): UserNotification?
    fun existsByRecipientIdAndEventKey(recipientId: Long, eventKey: String): Boolean
}

interface PushInstallationRepository : JpaRepository<PushInstallation, Long> {
    fun findByFid(fid: String): PushInstallation?
    fun findAllByUserId(userId: Long): List<PushInstallation>
    @Transactional
    fun deleteByFidAndUserId(fid: String, userId: Long): Long
}

interface PushNotificationOutboxRepository : JpaRepository<PushNotificationOutbox, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select item from PushNotificationOutbox item where item.status in :statuses and item.nextAttemptAt <= :now order by item.createdAt asc")
    fun lockDue(
        @Param("statuses") statuses: Collection<PushDeliveryStatus>,
        @Param("now") now: LocalDateTime,
        pageable: Pageable
    ): List<PushNotificationOutbox>
}
