package cl.simple.model

import jakarta.persistence.*
import java.time.LocalDateTime

enum class Role { USER, INSTITUTION, ADMIN }
enum class AlertStatus { PENDING, VALIDATED, ACTIVE, REJECTED, RESOLVED, EXPIRED }
enum class AlertLevel { PREVENTIVA, AMARILLA, ROJA, INFORMATIVA, SIN_CLASIFICAR }
enum class PushDeliveryStatus { PENDING, PROCESSING, SENT, SKIPPED, FAILED }

@Entity
@Table(name = "users")
class User(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) var id: Long = 0,
    @Column(nullable = false) var name: String = "",
    @Column(nullable = false, unique = true) var email: String = "",
    @Column(nullable = false) var passwordHash: String = "",
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) var role: Role = Role.USER,
    var age: Int? = null,
    var disability: String? = null,
    var education: String? = null,
    var latitude: Double? = null,
    var longitude: Double? = null
)

@Entity
@Table(name = "alerts")
class Alert(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) var id: Long = 0,
    @Column(nullable = false, length = 100) var type: String = "",
    // Stored as VARCHAR so new classification schemes can be added without an enum migration.
    @Column(nullable = false, length = 30) var level: String = AlertLevel.SIN_CLASIFICAR.name,
    @Column(nullable = false, length = 1000) var message: String = "",
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 30) var status: AlertStatus = AlertStatus.PENDING,
    var latitude: Double? = null,
    var longitude: Double? = null,
    @Column(nullable = false) var createdAt: LocalDateTime = LocalDateTime.now(),
    var createdBy: Long? = null,
    var updatedAt: LocalDateTime? = null,
    var updatedBy: Long? = null,
    var activatedAt: LocalDateTime? = null,
    var resolvedAt: LocalDateTime? = null,
    var expiresAt: LocalDateTime? = null
)

@Entity
@Table(name = "alert_status_history", indexes = [Index(name = "idx_alert_history_alert_id", columnList = "alert_id")])
class AlertStatusHistory(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) var id: Long = 0,
    @Column(name = "alert_id", nullable = false) var alertId: Long = 0,
    @Column(name = "previous_status", length = 30) var previousStatus: String? = null,
    @Column(name = "new_status", nullable = false, length = 30) var newStatus: String = "",
    @Column(name = "changed_by", nullable = false) var changedBy: Long = 0,
    @Column(nullable = false, length = 500) var comment: String = "",
    @Column(name = "changed_at", nullable = false) var changedAt: LocalDateTime = LocalDateTime.now()
)

@Entity
@Table(
    name = "user_notifications",
    uniqueConstraints = [UniqueConstraint(
        name = "uk_user_notification_recipient_event",
        columnNames = ["recipient_id", "event_key"]
    )],
    indexes = [Index(name = "idx_user_notification_recipient_created", columnList = "recipient_id, created_at")]
)
class UserNotification(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) var id: Long = 0,
    @Column(name = "recipient_id", nullable = false) var recipientId: Long = 0,
    @Column(name = "alert_id", nullable = false) var alertId: Long = 0,
    @Column(name = "event_key", nullable = false, length = 140) var eventKey: String = "",
    @Column(name = "event_type", nullable = false, length = 40) var eventType: String = "",
    @Column(nullable = false, length = 120) var title: String = "",
    @Column(nullable = false, length = 500) var body: String = "",
    @Column(name = "created_at", nullable = false) var createdAt: LocalDateTime = LocalDateTime.now(),
    @Column(name = "read_at") var readAt: LocalDateTime? = null
)

/** A Firebase installation can be attached to only one signed-in account at a time. */
@Entity
@Table(
    name = "push_installations",
    uniqueConstraints = [UniqueConstraint(name = "uk_push_installation_fid", columnNames = ["fid"])],
    indexes = [Index(name = "idx_push_installation_user", columnList = "user_id")]
)
class PushInstallation(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) var id: Long = 0,
    @Column(nullable = false, length = 128) var fid: String = "",
    @Column(name = "user_id", nullable = false) var userId: Long = 0,
    @Column(name = "updated_at", nullable = false) var updatedAt: LocalDateTime = LocalDateTime.now()
)

/** Durable delivery queue: the in-app notification remains the source of truth. */
@Entity
@Table(
    name = "push_notification_outbox",
    uniqueConstraints = [UniqueConstraint(name = "uk_push_outbox_notification", columnNames = ["notification_id"])],
    indexes = [Index(name = "idx_push_outbox_due", columnList = "status, next_attempt_at")]
)
class PushNotificationOutbox(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) var id: Long = 0,
    @Column(name = "notification_id", nullable = false) var notificationId: Long = 0,
    @Column(name = "recipient_id", nullable = false) var recipientId: Long = 0,
    @Column(name = "event_type", nullable = false, length = 40) var eventType: String = "",
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) var status: PushDeliveryStatus = PushDeliveryStatus.PENDING,
    @Column(nullable = false) var attempts: Int = 0,
    @Column(name = "created_at", nullable = false) var createdAt: LocalDateTime = LocalDateTime.now(),
    @Column(name = "next_attempt_at", nullable = false) var nextAttemptAt: LocalDateTime = LocalDateTime.now()
)

/** Per-account push preferences. The in-app notification inbox is never filtered by these settings. */
@Entity
@Table(name = "user_notification_preferences")
class UserNotificationPreference(
    @Id @Column(name = "user_id") var userId: Long = 0,
    @Column(name = "report_received_enabled", nullable = false) var reportReceivedEnabled: Boolean = true,
    @Column(name = "report_status_changed_enabled", nullable = false) var reportStatusChangedEnabled: Boolean = true,
    @Column(name = "updated_at", nullable = false) var updatedAt: LocalDateTime = LocalDateTime.now()
)