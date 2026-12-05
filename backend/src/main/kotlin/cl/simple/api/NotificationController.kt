package cl.simple.api

import cl.simple.model.Alert
import cl.simple.model.AlertStatus
import cl.simple.model.Role
import cl.simple.model.User
import cl.simple.model.UserNotification
import cl.simple.model.PushNotificationOutbox
import cl.simple.repo.UserNotificationRepository
import cl.simple.repo.PushNotificationOutboxRepository
import cl.simple.repo.UserRepository
import jakarta.transaction.Transactional
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.beans.factory.annotation.Value
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import java.time.LocalDateTime

data class NotificationDto(
    val id: Long,
    val alertId: Long,
    val eventType: String,
    val title: String,
    val body: String,
    val createdAt: String,
    val readAt: String?
)

data class NotificationInboxDto(
    val unreadCount: Long,
    val items: List<NotificationDto>
)

@Service
class NotificationService(
    private val notifications: UserNotificationRepository,
    private val users: UserRepository,
    private val pushOutbox: PushNotificationOutboxRepository,
    @Value("\${app.push.enabled:false}") private val pushEnabled: Boolean
) {
    @Transactional
    fun notifyModeratorsOfReport(alert: Alert) {
        val moderators = users.findAllByRoleIn(setOf(Role.INSTITUTION, Role.ADMIN))
        moderators.forEach { moderator ->
            val eventKey = "alert:${alert.id}:received:user:${moderator.id}"
            if (!notifications.existsByRecipientIdAndEventKey(moderator.id, eventKey)) {
                saveNotification(
                    UserNotification(
                        recipientId = moderator.id,
                        alertId = alert.id,
                        eventKey = eventKey,
                        eventType = "REPORT_RECEIVED",
                        title = "Nuevo reporte interno",
                        body = "${alert.type} · Reporte #${alert.id} pendiente de revisión.",
                        createdAt = LocalDateTime.now()
                    )
                )
            }
        }
    }

    @Transactional
    fun notifyReporterOfStatus(alert: Alert, status: AlertStatus, actorId: Long) {
        val reporterId = alert.createdBy ?: return
        if (reporterId == actorId) return
        val reporter = users.findById(reporterId).orElse(null) ?: return
        if (reporter.role != Role.USER) return

        val eventKey = "alert:${alert.id}:status:${status.name}:user:${reporter.id}"
        if (!notifications.existsByRecipientIdAndEventKey(reporter.id, eventKey)) {
                saveNotification(
                UserNotification(
                    recipientId = reporter.id,
                    alertId = alert.id,
                    eventKey = eventKey,
                    eventType = "REPORT_STATUS_CHANGED",
                    title = "Actualización de tu reporte",
                    body = "El estado interno del reporte #${alert.id} cambió a ${statusLabel(status)}.",
                    createdAt = LocalDateTime.now()
                )
            )
        }
    }

    @Transactional(Transactional.TxType.SUPPORTS)
    fun inbox(email: String): NotificationInboxDto {
        val recipient = requireUser(email)
        return NotificationInboxDto(
            unreadCount = notifications.countByRecipientIdAndReadAtIsNull(recipient.id),
            items = notifications.findTop100ByRecipientIdOrderByCreatedAtDesc(recipient.id).map(::dto)
        )
    }

    @Transactional
    fun markRead(email: String, notificationId: Long): NotificationDto {
        val recipient = requireUser(email)
        val notification = notifications.findByIdAndRecipientId(notificationId, recipient.id)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Aviso no encontrado")
        if (notification.readAt == null) {
            notification.readAt = LocalDateTime.now()
            notifications.save(notification)
        }
        return dto(notification)
    }

    private fun requireUser(email: String): User = users.findByEmail(email)
        ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Cuenta no encontrada")

    private fun saveNotification(notification: UserNotification): UserNotification {
        val saved = notifications.save(notification)
        if (pushEnabled) {
            pushOutbox.save(
                PushNotificationOutbox(
                    notificationId = saved.id,
                    recipientId = saved.recipientId,
                    eventType = saved.eventType,
                    createdAt = saved.createdAt,
                    nextAttemptAt = saved.createdAt
                )
            )
        }
        return saved
    }

    private fun dto(notification: UserNotification) = NotificationDto(
        id = notification.id,
        alertId = notification.alertId,
        eventType = notification.eventType,
        title = notification.title,
        body = notification.body,
        createdAt = notification.createdAt.toString(),
        readAt = notification.readAt?.toString()
    )

    private fun statusLabel(status: AlertStatus): String = when (status) {
        AlertStatus.PENDING -> "pendiente"
        AlertStatus.VALIDATED -> "validado para revisión interna"
        AlertStatus.ACTIVE -> "activo en el flujo interno"
        AlertStatus.REJECTED -> "rechazado"
        AlertStatus.RESOLVED -> "resuelto"
        AlertStatus.EXPIRED -> "vencido"
    }
}

@RestController
@RequestMapping("/api/notifications")
class NotificationController(private val notificationService: NotificationService) {
    @GetMapping
    fun inbox(): NotificationInboxDto = notificationService.inbox(authenticatedEmail())

    @PostMapping("/{id}/read")
    fun markRead(@PathVariable id: Long): NotificationDto =
        notificationService.markRead(authenticatedEmail(), id)

    private fun authenticatedEmail(): String = cl.simple.security.currentEmail()
        ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Debes iniciar sesión")
}
