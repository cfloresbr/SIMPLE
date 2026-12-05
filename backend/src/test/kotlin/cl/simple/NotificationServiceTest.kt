package cl.simple

import cl.simple.api.NotificationService
import cl.simple.model.Alert
import cl.simple.model.AlertStatus
import cl.simple.model.Role
import cl.simple.model.User
import cl.simple.model.UserNotification
import cl.simple.repo.UserNotificationRepository
import cl.simple.repo.UserRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.any
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock
import org.springframework.web.server.ResponseStatusException

class NotificationServiceTest {
    private val notifications = mock(UserNotificationRepository::class.java)
    private val users = mock(UserRepository::class.java)
    private val service = NotificationService(notifications, users)

    @Test
    fun `new user report creates one inbox item for each internal moderator`() {
        val institution = User(id = 10, email = "institution@example.test", role = Role.INSTITUTION)
        val admin = User(id = 11, email = "admin@example.test", role = Role.ADMIN)
        `when`(users.findAllByRoleIn(setOf(Role.INSTITUTION, Role.ADMIN)))
            .thenReturn(listOf(institution, admin))
        `when`(notifications.save(any(UserNotification::class.java)))
            .thenAnswer { it.getArgument<UserNotification>(0) }

        service.notifyModeratorsOfReport(Alert(id = 55, type = "INCENDIO_FORESTAL"))

        val captor = ArgumentCaptor.forClass(UserNotification::class.java)
        verify(notifications, times(2)).save(captor.capture())
        assertEquals(setOf(10L, 11L), captor.allValues.map { it.recipientId }.toSet())
        assertEquals(setOf("alert:55:received:user:10", "alert:55:received:user:11"), captor.allValues.map { it.eventKey }.toSet())
    }

    @Test
    fun `repeated receipt event does not create a duplicate inbox row`() {
        val moderator = User(id = 10, email = "institution@example.test", role = Role.INSTITUTION)
        `when`(users.findAllByRoleIn(setOf(Role.INSTITUTION, Role.ADMIN))).thenReturn(listOf(moderator))
        `when`(notifications.existsByRecipientIdAndEventKey(10, "alert:55:received:user:10")).thenReturn(true)

        service.notifyModeratorsOfReport(Alert(id = 55, type = "INCENDIO_FORESTAL"))

        verify(notifications, never()).save(any(UserNotification::class.java))
    }

    @Test
    fun `inbox reads only the authenticated account notification rows`() {
        `when`(users.findByEmail("user@example.test"))
            .thenReturn(User(id = 7, email = "user@example.test", role = Role.USER))
        `when`(notifications.countByRecipientIdAndReadAtIsNull(7)).thenReturn(1L)
        `when`(notifications.findTop100ByRecipientIdOrderByCreatedAtDesc(7)).thenReturn(
            listOf(UserNotification(id = 4, recipientId = 7, alertId = 55, title = "Actualización"))
        )

        val inbox = service.inbox("user@example.test")

        assertEquals(1L, inbox.unreadCount)
        assertEquals(listOf(4L), inbox.items.map { it.id })
        verify(notifications).findTop100ByRecipientIdOrderByCreatedAtDesc(7)
        verify(notifications, never()).findTop100ByRecipientIdOrderByCreatedAtDesc(8)
    }

    @Test
    fun `account cannot mark another accounts notification as read`() {
        `when`(users.findByEmail("user@example.test"))
            .thenReturn(User(id = 7, email = "user@example.test", role = Role.USER))
        `when`(notifications.findByIdAndRecipientId(4, 7)).thenReturn(null)

        assertThrows(ResponseStatusException::class.java) {
            service.markRead("user@example.test", 4)
        }
        verify(notifications, never()).save(any(UserNotification::class.java))
    }

    @Test
    fun `marking a notification as read repeatedly does not rewrite its read time`() {
        val notification = UserNotification(id = 4, recipientId = 7, alertId = 55)
        `when`(users.findByEmail("user@example.test"))
            .thenReturn(User(id = 7, email = "user@example.test", role = Role.USER))
        `when`(notifications.findByIdAndRecipientId(4, 7)).thenReturn(notification)
        `when`(notifications.save(any(UserNotification::class.java)))
            .thenAnswer { it.getArgument<UserNotification>(0) }

        service.markRead("user@example.test", 4)
        val firstReadAt = notification.readAt
        service.markRead("user@example.test", 4)

        assertNotNull(firstReadAt)
        assertEquals(firstReadAt, notification.readAt)
        verify(notifications, times(1)).save(notification)
    }

    @Test
    fun `report status change notifies only its public reporter`() {
        val reporter = User(id = 7, email = "user@example.test", role = Role.USER)
        `when`(users.findById(7)).thenReturn(java.util.Optional.of(reporter))
        `when`(notifications.save(any(UserNotification::class.java)))
            .thenAnswer { it.getArgument<UserNotification>(0) }

        service.notifyReporterOfStatus(
            Alert(id = 55, type = "INCENDIO_FORESTAL", createdBy = 7),
            AlertStatus.REJECTED,
            actorId = 10
        )

        val captor = ArgumentCaptor.forClass(UserNotification::class.java)
        verify(notifications).save(captor.capture())
        assertEquals(7L, captor.value.recipientId)
        assertEquals("REPORT_STATUS_CHANGED", captor.value.eventType)
        assertEquals("El estado interno del reporte #55 cambió a rechazado.", captor.value.body)
    }
}
