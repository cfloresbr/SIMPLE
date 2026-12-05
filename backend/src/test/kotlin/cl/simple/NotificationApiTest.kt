package cl.simple

import cl.simple.api.NotificationDto
import cl.simple.api.NotificationInboxDto
import cl.simple.api.NotificationController
import cl.simple.api.NotificationService
import cl.simple.repo.UserRepository
import cl.simple.security.JwtService
import cl.simple.security.SecurityConfig
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.security.test.context.support.WithMockUser
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.junit.jupiter.api.Test

@WebMvcTest(
    controllers = [NotificationController::class],
    properties = ["app.jwt.secret=test-only-secret-that-is-long-enough-for-hmac256"]
)
@Import(SecurityConfig::class, JwtService::class)
class NotificationApiTest {
    @Autowired
    private lateinit var mvc: MockMvc

    @MockitoBean
    private lateinit var users: UserRepository

    @MockitoBean
    private lateinit var notificationService: NotificationService

    @Test
    fun `notification inbox requires authentication`() {
        mvc.perform(get("/api/notifications"))
            .andExpect(status().isUnauthorized)
    }

    @Test
    @WithMockUser(username = "user@example.test", roles = ["USER"])
    fun `authenticated account receives its notification inbox`() {
        `when`(notificationService.inbox("user@example.test"))
            .thenReturn(NotificationInboxDto(1, listOf(notification())))

        mvc.perform(get("/api/notifications"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.unreadCount").value(1))
            .andExpect(jsonPath("$.items[0].alertId").value(55))
            .andExpect(jsonPath("$.items[0].title").value("Actualización de tu reporte"))

        verify(notificationService).inbox("user@example.test")
    }

    @Test
    @WithMockUser(username = "user@example.test", roles = ["USER"])
    fun `acknowledgement is scoped to the authenticated account`() {
        `when`(notificationService.markRead("user@example.test", 4)).thenReturn(notification())

        mvc.perform(post("/api/notifications/4/read"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.id").value(4))

        verify(notificationService).markRead("user@example.test", 4)
    }

    private fun notification() = NotificationDto(
        id = 4,
        alertId = 55,
        eventType = "REPORT_STATUS_CHANGED",
        title = "Actualización de tu reporte",
        body = "El estado interno del reporte #55 cambió a rechazado.",
        createdAt = "2026-11-27T12:00:00",
        readAt = null
    )
}
