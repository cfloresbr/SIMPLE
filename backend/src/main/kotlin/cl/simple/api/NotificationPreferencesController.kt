package cl.simple.api

import cl.simple.model.User
import cl.simple.model.UserNotificationPreference
import cl.simple.repo.UserNotificationPreferenceRepository
import cl.simple.repo.UserRepository
import cl.simple.security.currentEmail
import jakarta.transaction.Transactional
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import java.time.LocalDateTime

data class NotificationPreferencesDto(
    val reportReceivedEnabled: Boolean,
    val reportStatusChangedEnabled: Boolean
)

@Service
class NotificationPreferencesService(
    private val preferences: UserNotificationPreferenceRepository,
    private val users: UserRepository
) {
    @Transactional
    fun get(email: String): NotificationPreferencesDto {
        val user = requireUser(email)
        val saved = preferences.findById(user.id).orElse(null)
        return saved?.toDto() ?: NotificationPreferencesDto(
            reportReceivedEnabled = true,
            reportStatusChangedEnabled = true
        )
    }

    @Transactional
    fun update(email: String, request: NotificationPreferencesDto): NotificationPreferencesDto {
        val user = requireUser(email)
        val saved = preferences.findById(user.id).orElse(UserNotificationPreference(userId = user.id))
        saved.reportReceivedEnabled = request.reportReceivedEnabled
        saved.reportStatusChangedEnabled = request.reportStatusChangedEnabled
        saved.updatedAt = LocalDateTime.now()
        return preferences.save(saved).toDto()
    }

    private fun requireUser(email: String): User = users.findByEmail(email)
        ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Cuenta no encontrada")

    private fun UserNotificationPreference.toDto() = NotificationPreferencesDto(
        reportReceivedEnabled = reportReceivedEnabled,
        reportStatusChangedEnabled = reportStatusChangedEnabled
    )
}

@RestController
@RequestMapping("/api/notifications/preferences")
class NotificationPreferencesController(private val service: NotificationPreferencesService) {
    @GetMapping
    fun get(): NotificationPreferencesDto = service.get(authenticatedEmail())

    @PutMapping
    fun update(@RequestBody request: NotificationPreferencesDto): NotificationPreferencesDto =
        service.update(authenticatedEmail(), request)

    private fun authenticatedEmail(): String = currentEmail()
        ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Debes iniciar sesión")
}