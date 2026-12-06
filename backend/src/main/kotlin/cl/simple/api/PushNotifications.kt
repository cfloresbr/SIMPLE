package cl.simple.api

import cl.simple.model.PushDeliveryStatus
import cl.simple.model.PushInstallation
import cl.simple.model.PushNotificationOutbox
import cl.simple.model.User
import cl.simple.repo.PushInstallationRepository
import cl.simple.repo.PushNotificationOutboxRepository
import cl.simple.repo.UserRepository
import cl.simple.repo.UserNotificationPreferenceRepository
import com.google.auth.oauth2.GoogleCredentials
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.AndroidConfig
import com.google.firebase.messaging.AndroidNotification
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingException
import com.google.firebase.messaging.MessagingErrorCode
import com.google.firebase.messaging.Message
import com.google.firebase.messaging.Notification
import jakarta.transaction.Transactional
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.data.domain.PageRequest
import org.springframework.http.HttpStatus
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.stereotype.Service
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import java.time.LocalDateTime

data class PushInstallationRequest(val fid: String)
data class PushInstallationResponse(val registered: Boolean)

@Service
class PushInstallationService(
    private val installations: PushInstallationRepository,
    private val users: UserRepository
) {
    @Transactional
    fun register(email: String, fid: String): PushInstallationResponse {
        if (!fid.matches(Regex("^[A-Za-z0-9_-]{10,128}$"))) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Identificador de instalación no válido")
        }
        val user = requireUser(email)
        val installation = installations.findByFid(fid)
        if (installation == null) {
            installations.save(PushInstallation(fid = fid, userId = user.id, updatedAt = LocalDateTime.now()))
        } else if (installation.userId != user.id) {
            // A shared device is rebound to the account that just authenticated.
            installation.userId = user.id
            installation.updatedAt = LocalDateTime.now()
            installations.save(installation)
        } else {
            installation.updatedAt = LocalDateTime.now()
            installations.save(installation)
        }
        return PushInstallationResponse(registered = true)
    }

    @Transactional
    fun unregister(email: String, fid: String) {
        val user = requireUser(email)
        installations.deleteByFidAndUserId(fid, user.id)
    }

    private fun requireUser(email: String): User = users.findByEmail(email)
        ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Cuenta no encontrada")
}

@RestController
@RequestMapping("/api/notifications/devices")
class PushInstallationController(private val service: PushInstallationService) {
    @PostMapping
    fun register(@RequestBody request: PushInstallationRequest): PushInstallationResponse =
        service.register(authenticatedEmail(), request.fid)

    @DeleteMapping("/{fid}")
    fun unregister(@PathVariable fid: String) {
        service.unregister(authenticatedEmail(), fid)
    }

    private fun authenticatedEmail(): String = cl.simple.security.currentEmail()
        ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Debes iniciar sesión")
}

interface PushSender {
    fun send(fid: String, eventType: String, deliveryId: Long)
}

@Configuration
@ConditionalOnProperty(prefix = "app.push", name = ["enabled"], havingValue = "true")
class FirebasePushConfiguration {
    @Bean
    fun simpleFirebaseApp(@Value("\${app.push.firebase.project-id}") projectId: String): FirebaseApp {
        val existing = FirebaseApp.getApps().firstOrNull { it.name == FIREBASE_APP_NAME }
        if (existing != null) return existing
        val options = FirebaseOptions.builder()
            .setCredentials(GoogleCredentials.getApplicationDefault())
            .setProjectId(projectId)
            .build()
        return FirebaseApp.initializeApp(options, FIREBASE_APP_NAME)
    }

    @Bean
    fun simpleFirebaseMessaging(firebaseApp: FirebaseApp): FirebaseMessaging =
        FirebaseMessaging.getInstance(firebaseApp)

    @Bean
    fun firebasePushSender(messaging: FirebaseMessaging): PushSender = FirebaseAdminPushSender(messaging)

    companion object {
        private const val FIREBASE_APP_NAME = "SIMPLE_PUSH"
    }
}

class FirebaseAdminPushSender(private val messaging: FirebaseMessaging) : PushSender {
    override fun send(fid: String, eventType: String, deliveryId: Long) {
        val (title, body) = when (eventType) {
            "REPORT_RECEIVED" -> "Nuevo reporte pendiente" to "Ingresa a SIMPLE para revisar un nuevo reporte."
            "REPORT_STATUS_CHANGED" -> "Actualización de SIMPLE" to
                "Hay una actualización sobre uno de tus reportes. Inicia sesión para revisarla."
            else -> "Aviso de SIMPLE" to "Ingresa a SIMPLE para revisar tus avisos."
        }
        val message = Message.builder()
            .setFid(fid)
            .setNotification(Notification.builder().setTitle(title).setBody(body).build())
            .putData("eventType", eventType)
            .putData("screen", "notifications")
            .putData("deliveryId", deliveryId.toString())
            .setAndroidConfig(
                AndroidConfig.builder()
                    .setPriority(AndroidConfig.Priority.NORMAL)
                    .setTtl(7L * 24 * 60 * 60 * 1000)
                    .setNotification(
                        AndroidNotification.builder()
                            .setTag("simple-delivery-$deliveryId")
                            .build()
                    )
                    .build()
            )
            .build()
        messaging.send(message)
    }
}

data class ClaimedPushDelivery(
    val id: Long,
    val recipientId: Long,
    val eventType: String,
    val attempts: Int
)

@Service
class PushOutboxTransactions(
    private val outbox: PushNotificationOutboxRepository
) {
    @Transactional
    fun claimDue(): List<ClaimedPushDelivery> {
        val now = LocalDateTime.now()
        val due = outbox.lockDue(
            setOf(PushDeliveryStatus.PENDING, PushDeliveryStatus.PROCESSING),
            now,
            PageRequest.of(0, 20)
        )
        due.forEach {
            it.status = PushDeliveryStatus.PROCESSING
            it.attempts += 1
            // A crashed sender releases the row for retry after this lease expires.
            it.nextAttemptAt = now.plusMinutes(5)
        }
        outbox.saveAll(due)
        return due.map { ClaimedPushDelivery(it.id, it.recipientId, it.eventType, it.attempts) }
    }

    @Transactional
    fun finish(id: Long, status: PushDeliveryStatus, nextAttemptAt: LocalDateTime? = null) {
        val item = outbox.findById(id).orElse(null) ?: return
        item.status = status
        item.nextAttemptAt = nextAttemptAt ?: LocalDateTime.now()
        outbox.save(item)
    }
}

@Component
@ConditionalOnProperty(prefix = "app.push", name = ["enabled"], havingValue = "true")
class PushOutboxDispatcher(
    private val transactions: PushOutboxTransactions,
    private val installations: PushInstallationRepository,
    private val preferences: UserNotificationPreferenceRepository,
    private val sender: PushSender
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @Scheduled(fixedDelayString = "\${app.push.dispatch-interval-ms:15000}")
    fun dispatchDue() {
        transactions.claimDue().forEach { delivery ->
            val savedPreferences = preferences.findById(delivery.recipientId).orElse(null)
            val pushEnabledForEvent = when (delivery.eventType) {
                "REPORT_RECEIVED" -> savedPreferences?.reportReceivedEnabled ?: true
                "REPORT_STATUS_CHANGED" -> savedPreferences?.reportStatusChangedEnabled ?: true
                else -> false
            }
            if (!pushEnabledForEvent) {
                transactions.finish(delivery.id, PushDeliveryStatus.SKIPPED)
                return@forEach
            }
            val recipients = installations.findAllByUserId(delivery.recipientId)
            if (recipients.isEmpty()) {
                transactions.finish(delivery.id, PushDeliveryStatus.SKIPPED)
                return@forEach
            }

            var sentCount = 0
            var invalidInstallationCount = 0
            var retryableFailure: Exception? = null

            recipients.forEach { installation ->
                try {
                    sender.send(installation.fid, delivery.eventType, delivery.id)
                    sentCount += 1
                } catch (failure: FirebaseMessagingException) {
                    if (failure.messagingErrorCode == MessagingErrorCode.UNREGISTERED) {
                        invalidInstallationCount += installations.deleteByFidAndUserId(
                            installation.fid,
                            delivery.recipientId
                        ).toInt()
                    } else if (retryableFailure == null) {
                        retryableFailure = failure
                    }
                } catch (failure: Exception) {
                    if (retryableFailure == null) retryableFailure = failure
                }
            }

            if (invalidInstallationCount > 0) {
                logger.warn(
                    "SIMPLE removed {} unregistered FCM installation(s) for push delivery {}.",
                    invalidInstallationCount,
                    delivery.id
                )
            }

            val failure = retryableFailure
            if (failure == null) {
                val finalStatus = if (sentCount > 0) PushDeliveryStatus.SENT else PushDeliveryStatus.SKIPPED
                transactions.finish(delivery.id, finalStatus)
                return@forEach
            }

            val retryAt = if (delivery.attempts < MAX_ATTEMPTS) {
                LocalDateTime.now().plusSeconds((30L shl (delivery.attempts - 1).coerceIn(0, 7)))
            } else null
            val state = if (retryAt == null) PushDeliveryStatus.FAILED else PushDeliveryStatus.PENDING
            transactions.finish(delivery.id, state, retryAt)
            val safeErrorCode = when (failure) {
                is FirebaseMessagingException ->
                    failure.messagingErrorCode?.name ?: failure.errorCode.toString()
                else -> failure.javaClass.simpleName
            }
            val safeHttpStatus = (failure as? FirebaseMessagingException)
                ?.httpResponse
                ?.statusCode
                ?.toString() ?: "n/a"
            logger.warn(
                "SIMPLE push delivery {} failed on attempt {} (code={}, http={}).",
                delivery.id,
                delivery.attempts,
                safeErrorCode,
                safeHttpStatus
            )
        }
    }

    companion object {
        private const val MAX_ATTEMPTS = 5
    }
}
