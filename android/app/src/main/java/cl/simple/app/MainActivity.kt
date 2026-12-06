package cl.simple.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import android.os.Bundle
import com.google.firebase.messaging.FirebaseMessaging
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import com.google.firebase.installations.FirebaseInstallations
import cl.simple.app.notifications.SimpleFirebaseMessagingService
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.simple.app.data.*
import java.util.concurrent.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException


class SimpleViewModel : ViewModel() {
    var notificationNavigationRequest by mutableStateOf(false)
    var token by mutableStateOf<String?>(null)
    var user by mutableStateOf<UserDto?>(null)
    var alerts by mutableStateOf<List<AlertDto>>(emptyList())
    var publicFeed by mutableStateOf<PublicAlertFeedDto?>(null)
    var history by mutableStateOf<List<AlertHistoryDto>>(emptyList())
    var summary by mutableStateOf<ReportSummaryDto?>(null)
    var notifications by mutableStateOf<List<NotificationDto>>(emptyList())
    var unreadNotifications by mutableStateOf(0L)
    var error by mutableStateOf<String?>(null)
    var alertsError by mutableStateOf<String?>(null)
    var summaryError by mutableStateOf<String?>(null)
    var historyError by mutableStateOf<String?>(null)
    var notificationsError by mutableStateOf<String?>(null)
    var createError by mutableStateOf<String?>(null)
    var createSuccess by mutableStateOf<String?>(null)
    var publicFeedError by mutableStateOf<String?>(null)
    var loading by mutableStateOf(false)
    var alertsLoading by mutableStateOf(false)
    var publicFeedLoading by mutableStateOf(false)
    var summaryLoading by mutableStateOf(false)
    var historyLoading by mutableStateOf(false)
    var notificationsLoading by mutableStateOf(false)
    var notificationPreferences by mutableStateOf(NotificationPreferencesDto(true, true))
    var notificationPreferencesLoading by mutableStateOf(false)
    var notificationPreferencesSaving by mutableStateOf(false)
    var notificationPreferencesError by mutableStateOf<String?>(null)

    val dashboardLoading: Boolean
        get() = alertsLoading || publicFeedLoading || summaryLoading || notificationsLoading

    val isBusy: Boolean
        get() = loading || dashboardLoading || historyLoading

    fun login(email: String, password: String) = viewModelScope.launch {
        loading = true
        error = null

        try {
            safeApiCall {
                ApiClient.api.login(LoginRequest(email, password))
            }.onSuccess {
                token = it.token
                user = it.user
                refreshDashboard()
            }.onFailure {
                error = it.toSimpleMessage(
                    fallback = "No fue posible iniciar sesión.",
                    unauthorizedMessage = "El correo o la contraseña no son correctos."
                )
            }
        } finally {
            loading = false
        }
    }

    fun register(name: String, email: String, password: String) =
        viewModelScope.launch {
            loading = true
            error = null

            try {
                safeApiCall {
                    ApiClient.api.register(
                        RegisterRequest(name, email, password, null, null, null)
                    )
                }.onSuccess {
                    token = it.token
                    user = it.user
                    refreshDashboard()
                }.onFailure {
                    error = it.toSimpleMessage("No fue posible registrar la cuenta.")
                }
            } finally {
                loading = false
            }
        }

    fun loadAlerts() = viewModelScope.launch {
        val currentToken = token ?: return@launch
        if (alertsLoading) return@launch
        alertsLoading = true

        try {
            safeApiCall {
                ApiClient.api.alerts("Bearer $currentToken")
            }.onSuccess {
                alerts = it
                alertsError = null
            }.onFailure {
                alertsError = it.toSimpleMessage("No fue posible cargar las alertas.")
            }
        } finally {
            alertsLoading = false
        }
    }

    fun loadSummary() = viewModelScope.launch {
        val currentToken = token ?: return@launch
        if (summaryLoading) return@launch
        val role = user?.role?.uppercase()
        if (role != "INSTITUTION" && role != "ADMIN") {
            summary = null
            summaryError = null
            return@launch
        }
        summaryLoading = true

        try {
            safeApiCall {
                ApiClient.api.summary("Bearer $currentToken")
            }.onSuccess {
                summary = it
                summaryError = null
            }.onFailure {
                summaryError = it.toSimpleMessage(
                    "No fue posible cargar el resumen institucional."
                )
            }
        } finally {
            summaryLoading = false
        }
    }

    fun loadPublicFeed() = viewModelScope.launch {
        if (publicFeedLoading) return@launch
        publicFeedLoading = true

        try {
            safeApiCall {
                ApiClient.api.publicAlerts()
            }.onSuccess {
                publicFeed = it
                publicFeedError = null
            }.onFailure {
                publicFeedError = it.toSimpleMessage("No fue posible consultar los avisos públicos.")
            }
        } finally {
            publicFeedLoading = false
        }
    }

    fun loadNotifications() = viewModelScope.launch {
        val currentToken = token ?: return@launch
        if (notificationsLoading) return@launch
        notificationsLoading = true
        try {
            safeApiCall {
                ApiClient.api.notifications("Bearer $currentToken")
            }.onSuccess {
                notifications = it.items
                unreadNotifications = it.unreadCount
                notificationsError = null
            }.onFailure {
                notificationsError = it.toSimpleMessage("No fue posible cargar los avisos de SIMPLE.")
            }
        } finally {
            notificationsLoading = false
        }
    }

    fun loadNotificationPreferences() = viewModelScope.launch {
        val currentToken = token ?: return@launch
        if (notificationPreferencesLoading) return@launch
        notificationPreferencesLoading = true
        try {
            safeApiCall {
                ApiClient.api.notificationPreferences("Bearer $currentToken")
            }.onSuccess {
                notificationPreferences = it
                notificationPreferencesError = null
            }.onFailure {
                notificationPreferencesError = it.toSimpleMessage("No fue posible cargar las preferencias.")
            }
        } finally {
            notificationPreferencesLoading = false
        }
    }

    fun updateNotificationPreferences(updated: NotificationPreferencesDto) = viewModelScope.launch {
        val currentToken = token ?: return@launch
        if (notificationPreferencesSaving) return@launch
        notificationPreferencesSaving = true
        try {
            safeApiCall {
                ApiClient.api.updateNotificationPreferences("Bearer $currentToken", updated)
            }.onSuccess {
                notificationPreferences = it
                notificationPreferencesError = null
            }.onFailure {
                notificationPreferencesError = it.toSimpleMessage("No fue posible guardar la preferencia.")
            }
        } finally {
            notificationPreferencesSaving = false
        }
    }

    fun markNotificationRead(id: Long) = viewModelScope.launch {
        val currentToken = token ?: return@launch
        safeApiCall {
            ApiClient.api.markNotificationRead("Bearer $currentToken", id)
        }.onSuccess { updated ->
            val wasUnread = notifications.any { it.id == updated.id && it.readAt == null }
            notifications = notifications.map { if (it.id == updated.id) updated else it }
            if (wasUnread) unreadNotifications = (unreadNotifications - 1).coerceAtLeast(0)
            notificationsError = null
        }.onFailure {
            notificationsError = it.toSimpleMessage("No fue posible actualizar el aviso.")
        }
    }

    fun refreshDashboard() {
        loadAlerts()
        loadSummary()
        loadPublicFeed()
        loadNotifications()
        loadNotificationPreferences()
    }

    fun registerPushInstallation() = viewModelScope.launch {
        val currentToken = token ?: return@launch
        try {
            registerFirebaseMessaging()
            val fid = currentFirebaseInstallationId()
            safeApiCall {
                ApiClient.api.registerPushInstallation(
                    "Bearer $currentToken",
                    PushInstallationRequest(fid)
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Push is optional; the signed-in session and in-app inbox remain usable.
        }
    }

    fun clearCreateSuccess() {
        createSuccess = null
    }

    fun createAlert(
        type: String,
        message: String,
        latitude: Double?,
        longitude: Double?,
        onSuccess: () -> Unit
    ) =
        viewModelScope.launch {
            val currentToken = token ?: return@launch

            loading = true
            createError = null

            try {
                safeApiCall {
                    ApiClient.api.createAlert(
                        "Bearer $currentToken",
                        AlertRequest(type, message, latitude, longitude)
                    )
                }.onSuccess {
                    val actorRole = user?.role?.uppercase()
                    val locationReceipt = if (latitude != null && longitude != null) {
                        " Ubicación incluida en el reporte."
                    } else {
                        " Reporte enviado sin ubicación."
                    }
                    createSuccess = if (actorRole == "USER") {
                        when (it.type.uppercase()) {
                            "TERREMOTO" -> "Reporte #${it.id} recibido por SIMPLE; aún no está verificado.$locationReceipt"
                            "INCENDIO_FORESTAL", "INCENDIO_ESTRUCTURAL", "INCENDIO" ->
                                "Reporte #${it.id} recibido por SIMPLE; pendiente de revisión. No se ha enviado a organismos de emergencia.$locationReceipt"
                            else -> "Reporte #${it.id} recibido por SIMPLE; pendiente de revisión.$locationReceipt"
                        }
                    } else {
                        "Registro interno #${it.id} guardado. No es un aviso público.$locationReceipt"
                    }
                    onSuccess()
                    refreshDashboard()
                }.onFailure {
                    createError = it.toSimpleMessage("No fue posible crear el reporte.")
                }
            } finally {
                loading = false
            }
        }

    private fun runAlertAction(
        id: Long,
        action: suspend (
            String,
            Long,
            AlertActionRequest
        ) -> AlertDto
    ) = viewModelScope.launch {
        val currentToken = token ?: return@launch

        loading = true
        error = null

        try {
            safeApiCall {
                action(
                    "Bearer $currentToken",
                    id,
                    AlertActionRequest()
                )
            }.onSuccess {
                refreshDashboard()
            }.onFailure {
                error = it.toSimpleMessage("No fue posible actualizar la alerta.")
            }
        } finally {
            loading = false
        }
    }

    fun approveAlert(id: Long) {
        runAlertAction(id) { auth, alertId, body ->
            ApiClient.api.approveAlert(auth, alertId, body)
        }
    }

    fun activateAlert(id: Long) {
        runAlertAction(id) { auth, alertId, body ->
            ApiClient.api.activateAlert(auth, alertId, body)
        }
    }

    fun rejectAlert(id: Long) {
        runAlertAction(id) { auth, alertId, body ->
            ApiClient.api.rejectAlert(auth, alertId, body)
        }
    }

    fun resolveAlert(id: Long) {
        runAlertAction(id) { auth, alertId, body ->
            ApiClient.api.resolveAlert(auth, alertId, body)
        }
    }

    fun loadAlertHistory(id: Long) = viewModelScope.launch {
        val currentToken = token ?: return@launch
        historyLoading = true

        try {
            safeApiCall {
                ApiClient.api.alertHistory("Bearer $currentToken", id)
            }.onSuccess {
                history = it
                historyError = null
            }.onFailure {
                historyError = it.toSimpleMessage("No fue posible consultar el historial.")
            }
        } finally {
            historyLoading = false
        }
    }

    private suspend fun <T> safeApiCall(request: suspend () -> T): Result<T> = try {
        Result.success(request())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        Result.failure(failure)
    }

    fun logout() {
        val currentToken = token
        if (currentToken != null) {
            viewModelScope.launch {
                try {
                    val fid = currentFirebaseInstallationId()
                    ApiClient.api.unregisterPushInstallation("Bearer $currentToken", fid)
                } catch (_: Exception) {
                    // A later sign-in rebinds this installation to the active account.
                }
            }
        }
        token = null
        user = null
        alerts = emptyList()
        publicFeed = null
        history = emptyList()
        summary = null
        notifications = emptyList()
        unreadNotifications = 0
        error = null
        createError = null
        createSuccess = null
        publicFeedError = null
        alertsError = null
        summaryError = null
        historyError = null
        notificationsError = null
        notificationPreferences = NotificationPreferencesDto(true, true)
        notificationPreferencesLoading = false
        notificationPreferencesSaving = false
        notificationPreferencesError = null
    }
}

private suspend fun registerFirebaseMessaging() = suspendCancellableCoroutine<Unit> { continuation ->
    FirebaseMessaging.getInstance().register()
        .addOnSuccessListener {
            if (continuation.isActive) continuation.resume(Unit)
        }
        .addOnFailureListener { failure ->
            if (continuation.isActive) continuation.resumeWithException(failure)
        }
}

private suspend fun currentFirebaseInstallationId(): String = suspendCancellableCoroutine { continuation ->
    FirebaseInstallations.getInstance().id
        .addOnSuccessListener { fid ->
            if (continuation.isActive) continuation.resume(fid)
        }
        .addOnFailureListener { failure ->
            if (continuation.isActive) continuation.resumeWithException(failure)
        }
}

@Composable
fun SimpleApp(vm: SimpleViewModel) {
    var showPublicFeed by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val permissionPreferences = remember {
        context.getSharedPreferences("simple_notification_settings", android.content.Context.MODE_PRIVATE)
    }
    var canPostNotifications by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < 33 ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        )
    }
    var showNotificationPermissionRationale by remember { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> canPostNotifications = granted }

    LaunchedEffect(vm.token, canPostNotifications) {
        if (vm.token == null) return@LaunchedEffect
        if (canPostNotifications) {
            vm.registerPushInstallation()
        } else if (
            Build.VERSION.SDK_INT >= 33 &&
            !permissionPreferences.getBoolean("permission_requested", false)
        ) {
            showNotificationPermissionRationale = true
        }
    }

    if (showNotificationPermissionRationale) {
        AlertDialog(
            onDismissRequest = {
                permissionPreferences.edit().putBoolean("permission_requested", true).apply()
                showNotificationPermissionRationale = false
            },
            title = { Text("Recibe avisos de SIMPLE") },
            text = {
                Text("Puedes recibir una notificación del dispositivo cuando haya una actualización de tus reportes o un nuevo reporte pendiente. Los avisos no son alertas públicas ni reemplazan los canales oficiales.")
            },
            confirmButton = {
                TextButton(onClick = {
                    permissionPreferences.edit().putBoolean("permission_requested", true).apply()
                    showNotificationPermissionRationale = false
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }) { Text("Continuar") }
            },
            dismissButton = {
                TextButton(onClick = {
                    permissionPreferences.edit().putBoolean("permission_requested", true).apply()
                    showNotificationPermissionRationale = false
                }) { Text("Ahora no") }
            }
        )
    }

    MaterialTheme {
        when {
            vm.token != null -> HomeScreen(vm)
            showPublicFeed -> {
                LaunchedEffect(Unit) { vm.loadPublicFeed() }
                PublicAlertsScreen(
                    vm = vm,
                    showMyReports = false,
                    onBack = { showPublicFeed = false }
                )
            }
            else -> LoginScreen(vm, onPublicFeed = { showPublicFeed = true })
        }
    }
}

@Composable
fun LoginScreen(vm: SimpleViewModel, onPublicFeed: () -> Unit) {
    var register by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var confirmPasswordVisible by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("SIMPLE", style = MaterialTheme.typography.displaySmall)
        Text("Sistema de Información y Monitoreo de Prevención y Emergencias")
        if (register) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; validationError = null },
                label = { Text("Nombre") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }
        OutlinedTextField(
            value = email,
            onValueChange = { email = it; validationError = null },
            label = { Text("Correo") },
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            singleLine = true
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it; validationError = null },
            label = { Text("Contraseña") },
            modifier = Modifier.fillMaxWidth(),
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = {
                TextButton(onClick = { passwordVisible = !passwordVisible }) {
                    Text(if (passwordVisible) "Ocultar" else "Mostrar")
                }
            },
            singleLine = true
        )
        if (register) {
            OutlinedTextField(
                value = confirmPassword,
                onValueChange = { confirmPassword = it; validationError = null },
                label = { Text("Confirmar contraseña") },
                modifier = Modifier.fillMaxWidth(),
                visualTransformation = if (confirmPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    TextButton(onClick = { confirmPasswordVisible = !confirmPasswordVisible }) {
                        Text(if (confirmPasswordVisible) "Ocultar" else "Mostrar")
                    }
                },
                singleLine = true
            )
            Text("Usa al menos 8 caracteres.", style = MaterialTheme.typography.bodySmall)
        }
        Button(
            onClick = {
                validationError = when {
                    !register -> null
                    name.isBlank() -> "Ingresa tu nombre."
                    !Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$").matches(email.trim()) -> "Ingresa un correo válido."
                    password.length < 8 -> "La contraseña debe tener al menos 8 caracteres."
                    password.toByteArray(Charsets.UTF_8).size > 72 -> "La contraseña supera el máximo permitido."
                    password != confirmPassword -> "Las contraseñas no coinciden."
                    else -> null
                }
                if (validationError == null) {
                    if (register) vm.register(name.trim(), email.trim(), password)
                    else vm.login(email.trim(), password)
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !vm.loading
        ) { Text(if (register) "Crear cuenta" else "Ingresar") }
        TextButton(onClick = { register = !register }) {
            Text(if (register) "Ya tengo una cuenta" else "Crear cuenta")
        }
        TextButton(onClick = onPublicFeed) {
            Text("Consultar avisos públicos")
        }
        validationError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        vm.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (vm.loading) CircularProgressIndicator()
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: SimpleViewModel) {
    var selectedSection by remember { mutableStateOf(0) }
    var showCreate by remember { mutableStateOf(false) }
    var showNotifications by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var selectedHistoryAlertId by remember { mutableStateOf<Long?>(null) }
    var includeLocation by remember { mutableStateOf(false) }
    var reportLocation by remember { mutableStateOf<Location?>(null) }
    var locationStatus by remember { mutableStateOf<String?>(null) }
    var locationLoading by remember { mutableStateOf(false) }
    var locationJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val locationContext = LocalContext.current
    val locationScope = rememberCoroutineScope()

    LaunchedEffect(vm.notificationNavigationRequest) {
        if (vm.notificationNavigationRequest) {
            showNotifications = true
            vm.loadNotifications()
            vm.notificationNavigationRequest = false
        }
    }

    val requestLocationFix: () -> Unit = {
        locationJob?.cancel()
        locationJob = locationScope.launch {
            locationLoading = true
            locationStatus = "Obteniendo ubicación actual…"
            try {
                val fix = requestFreshDeviceLocation(locationContext)
                reportLocation = fix
                locationStatus = if (fix == null) {
                    "No se obtuvo una ubicación reciente. Reintenta o continúa sin ubicación."
                } else {
                    "Posición actual lista; se adjuntará como ubicación del incidente."
                }
            } finally {
                locationLoading = false
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted && showCreate && includeLocation) {
            requestLocationFix()
        } else if (!granted) {
            includeLocation = false
            reportLocation = null
            locationStatus = "No se concedió el permiso. Puedes enviar el reporte sin ubicación."
        }
    }

    var type by remember { mutableStateOf("Incendio forestal") }
    var message by remember { mutableStateOf("") }

    val role = vm.user?.role?.uppercase()
    val canManageAlerts = role == "INSTITUTION" || role == "ADMIN"
    val isPublicUser = role == "USER"
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(vm.createSuccess) {
        val successMessage = vm.createSuccess ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            message = successMessage,
            withDismissAction = true,
            duration = SnackbarDuration.Long
        )
        vm.clearCreateSuccess()
    }
    val alertTypes = if (canManageAlerts) {
        listOf("Incendio forestal", "Incendio estructural", "Terremoto", "Marejadas")
    } else {
        listOf("Incendio forestal", "Incendio estructural", "Terremoto")
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when {
                            selectedSection == 2 -> "Configuración"
                            selectedSection == 1 && isPublicUser -> "Alertas"
                            selectedSection == 1 -> "Reportes"
                            isPublicUser -> "Información"
                            else -> "SIMPLE"
                        }
                    )
                },
                actions = {
                    TextButton(
                        onClick = {
                            showNotifications = true
                            vm.loadNotifications()
                        },
                        enabled = !vm.notificationsLoading
                    ) {
                        Text(if (vm.unreadNotifications > 0) "Avisos (${vm.unreadNotifications})" else "Avisos")
                    }
                    TextButton(
                        onClick = vm::refreshDashboard,
                        enabled = !vm.dashboardLoading
                    ) {
                        Text("Actualizar")
                    }
                    TextButton(onClick = vm::logout) {
                        Text("Salir")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedSection == 0,
                    onClick = { selectedSection = 0 },
                    icon = { Text(if (isPublicUser) "i" else "⌂") },
                    label = { Text(if (isPublicUser) "Información" else "Inicio") }
                )
                NavigationBarItem(
                    selected = selectedSection == 1,
                    onClick = { selectedSection = 1 },
                    icon = { Text("▤") },
                    label = { Text(if (isPublicUser) "Alertas" else "Reportes") }
                )
                NavigationBarItem(
                    selected = selectedSection == 2,
                    onClick = { selectedSection = 2 },
                    icon = { Text("⚙") },
                    label = { Text("Configuración") }
                )
                if (isPublicUser || canManageAlerts) {
                    NavigationBarItem(
                        selected = false,
                        onClick = {
                            vm.createError = null
                            vm.clearCreateSuccess()
                            showCreate = true
                        },
                        icon = { Text("+") },
                        label = { Text("Reportar") }
                    )
                }
            }
        }
    ) { pad ->
        when (selectedSection) {
            0 -> if (isPublicUser) {
                PublicInformationScreen(Modifier.padding(pad))
            } else LazyColumn(
                modifier = Modifier
                    .padding(pad)
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
            item {
                Text(
                    text = "Hola, ${vm.user?.name ?: "persona usuaria"}",
                    style = MaterialTheme.typography.headlineSmall
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = when (role) {
                        "ADMIN" -> "Panel de administración"
                        "INSTITUTION" -> "Panel institucional de emergencias"
                        else -> "Reporte y consulta de emergencias"
                    },
                    style = MaterialTheme.typography.bodyMedium
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Reportes internos: ${vm.alerts.size}",
                    style = MaterialTheme.typography.titleMedium
                )

                if (vm.isBusy) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                vm.error?.let { errorMessage ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                vm.alertsError?.let { alertsError ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(alertsError, color = MaterialTheme.colorScheme.error)
                    TextButton(
                        onClick = { vm.loadAlerts() },
                        enabled = !vm.alertsLoading
                    ) {
                        Text("Reintentar carga de alertas")
                    }
                }
            }

            if (canManageAlerts) {
                vm.summaryError?.let { summaryError ->
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    summaryError,
                                    color = MaterialTheme.colorScheme.error
                                )
                                TextButton(
                                    onClick = { vm.loadSummary() },
                                    enabled = !vm.summaryLoading
                                ) {
                                    Text("Reintentar resumen")
                                }
                            }
                        }
                    }
                }

                vm.summary?.let { report ->
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("Resumen institucional", style = MaterialTheme.typography.titleMedium)
                                Text("Total de alertas: ${report.totalAlerts}")
                                Text("Pendientes: ${report.pending} · Validadas: ${report.validated}")
                                Text("Activas internamente: ${report.active} · Rechazadas: ${report.rejected}")
                                Text("Resueltas: ${report.resolved} · Vencidas: ${report.expired}")
                            }
                        }
                    }
                }
            }

            if (vm.alerts.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No hay alertas para mostrar.",
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            items(vm.alerts) { alert ->
                Card(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${alertTypeLabel(alert.type)} · ${alertClassificationLabel(alert.level)}",
                            style = MaterialTheme.typography.titleMedium
                        )

                        Text(alert.message)

                        Text(
                            text = "Estado interno: ${reportStatusLabel(alert.status)}",
                            style = MaterialTheme.typography.bodyMedium
                        )

                        Text(
                            text = "Fecha: ${alert.createdAt}",
                            style = MaterialTheme.typography.bodySmall
                        )

                        if (
                            alert.latitude != null &&
                            alert.longitude != null
                        ) {
                            Text(
                                text = "Coordenadas registradas (precisión no almacenada): ${alert.latitude}, ${alert.longitude}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }


                        if (canManageAlerts) {
                            val status = alert.status
                                .trim()
                                .uppercase()

                            HorizontalDivider()

                            Text(
                                text = "Gestión institucional",
                                style = MaterialTheme.typography.titleSmall
                            )

                            when (status) {
                                "PENDING" -> {
                                    TextButton(
                                        onClick = { vm.approveAlert(alert.id) },
                                        enabled = !vm.isBusy
                                    ) {
                                        Text("Aprobar para gestión interna")
                                    }

                                    TextButton(
                                        onClick = { vm.rejectAlert(alert.id) },
                                        enabled = !vm.isBusy
                                    ) {
                                        Text("Rechazar reporte")
                                    }
                                }

                                "VALIDATED" -> {
                                    TextButton(
                                        onClick = { vm.activateAlert(alert.id) },
                                        enabled = !vm.isBusy
                                    ) {
                                        Text("Marcar activa internamente")
                                    }

                                    TextButton(
                                        onClick = { vm.rejectAlert(alert.id) },
                                        enabled = !vm.isBusy
                                    ) {
                                        Text("Rechazar reporte")
                                    }
                                }

                                "ACTIVE" -> {
                                    TextButton(
                                        onClick = { vm.resolveAlert(alert.id) },
                                        enabled = !vm.isBusy
                                    ) {
                                        Text("Marcar como resuelta")
                                    }
                                }

                                "REJECTED", "RESOLVED", "EXPIRED" -> {
                                    // Estados finales: no mostrar acciones adicionales.
                                }

                                else -> {
                                    Text(
                                        text = "Estado sin acciones disponibles",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }

                            // El historial queda disponible en todos los estados.
                            TextButton(
                                onClick = {
                                    vm.history = emptyList()
                                    vm.historyError = null
                                    selectedHistoryAlertId = alert.id
                                    showHistory = true
                                    vm.loadAlertHistory(alert.id)
                                },
                                enabled = !vm.isBusy
                            ) {
                                Text("Consultar historial")
                            }
                        }

                    }
                }
            }
            }
            1 -> if (isPublicUser) {
                PublicAlertsScreen(vm, Modifier.padding(pad))
            } else {
                ReportsScreen(vm, canManageAlerts, Modifier.padding(pad))
            }
            else -> SettingsScreen(vm, Modifier.padding(pad))
        }
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = {
                locationJob?.cancel()
                showCreate = false
                includeLocation = false
                reportLocation = null
                locationStatus = null
            },
            title = { Text("Reportar emergencia") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Describe la emergencia para que pueda ser revisada."
                    )

                    vm.createError?.let { createError ->
                        Text(
                            createError,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    SelectField(
                        label = "Tipo de emergencia",
                        selected = type,
                        options = alertTypes,
                        onSelected = { selectedType ->
                            type = selectedType
                            if (selectedType == "Marejadas") {
                                locationJob?.cancel()
                                includeLocation = false
                                reportLocation = null
                                locationLoading = false
                                locationStatus = null
                            }
                        }
                    )

                    Text(
                        text = when (type) {
                            "Incendio estructural" ->
                                "SIMPLE aún no avisa a Bomberos. Si hay fuego activo, llama al 132."
                            "Incendio forestal" ->
                                "SIMPLE aún no envía avisos. Para un foco, llama al 130 o al 132."
                            "Terremoto" ->
                                "Reporte manual; SIMPLE no detecta sismos por sensores."
                            "Marejadas" ->
                                "Registro interno; no es un aviso oficial."
                            else -> ""
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = message,
                        onValueChange = { message = it },
                        label = {
                            Text(if (type == "Marejadas") "Zona/sector y referencia del aviso" else "Descripción")
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (type == "Marejadas") {
                        Text(
                            "Indica el sector costero afectado. La posición del teléfono no representa la zona de impacto; este registro es interno y no constituye un aviso oficial.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            "La ubicación es opcional y de una sola captura. Actívala solo si estás en el lugar del incidente; si estás en otro sitio, describe el sector en el texto. La precisión depende del dispositivo y no se almacena.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Checkbox(
                                checked = includeLocation,
                                onCheckedChange = { checked ->
                                    includeLocation = checked
                                    reportLocation = null
                                    if (!checked) {
                                        locationJob?.cancel()
                                        locationLoading = false
                                        locationStatus = "El reporte se enviará sin ubicación."
                                    } else {
                                        locationStatus = null
                                        val hasFine = locationContext.checkSelfPermission(
                                            Manifest.permission.ACCESS_FINE_LOCATION
                                        ) == PackageManager.PERMISSION_GRANTED
                                        val hasCoarse = locationContext.checkSelfPermission(
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (hasFine || hasCoarse) {
                                            requestLocationFix()
                                        } else {
                                            locationPermissionLauncher.launch(
                                                arrayOf(
                                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                                    Manifest.permission.ACCESS_FINE_LOCATION
                                                )
                                            )
                                        }
                                    }
                                }
                            )
                            Text("Estoy en el lugar del incidente")
                        }

                    locationStatus?.let { status ->
                        Text(
                            status,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (reportLocation == null && includeLocation && !locationLoading) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }

                    if (locationLoading) {
                        CircularProgressIndicator()
                    } else if (includeLocation && reportLocation == null) {
                        Row {
                            TextButton(onClick = requestLocationFix) { Text("Reintentar ubicación") }
                            TextButton(
                                onClick = {
                                    includeLocation = false
                                    locationStatus = "El reporte se enviará sin ubicación."
                                }
                            ) { Text("Continuar sin ubicación") }
                        }
                    } else if (reportLocation != null) {
                        TextButton(onClick = requestLocationFix) { Text("Actualizar ubicación") }
                    }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (type.isNotBlank() && message.isNotBlank()) {
                            if (includeLocation && reportLocation?.let(::isFreshDeviceLocation) != true) {
                                reportLocation = null
                                locationStatus = "La ubicación ya no es reciente. Actualízala o continúa sin ubicación."
                            } else {
                                vm.createAlert(
                                    type.trim(),
                                    message.trim(),
                                    reportLocation?.latitude.takeIf { includeLocation && type != "Marejadas" },
                                    reportLocation?.longitude.takeIf { includeLocation && type != "Marejadas" }
                                ) {
                                    showCreate = false
                                    message = ""
                                    includeLocation = false
                                    reportLocation = null
                                    locationStatus = null
                                }
                            }
                        }
                    },
                    enabled = !vm.loading && !locationLoading &&
                            type.isNotBlank() &&
                            message.isNotBlank() &&
                            (!includeLocation || reportLocation != null)
                ) {
                    Text(if (vm.createError == null) "Enviar a SIMPLE" else "Reintentar registro")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        locationJob?.cancel()
                        showCreate = false
                        includeLocation = false
                        reportLocation = null
                        locationStatus = null
                    }
                ) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showHistory) {
        AlertDialog(
            onDismissRequest = { showHistory = false },
            title = { Text("Historial de la alerta") },
            text = {
                when {
                    vm.historyLoading -> CircularProgressIndicator()
                    vm.historyError != null -> Column {
                        Text(
                            vm.historyError!!,
                            color = MaterialTheme.colorScheme.error
                        )
                        TextButton(
                            onClick = {
                                selectedHistoryAlertId?.let { alertId ->
                                    vm.loadAlertHistory(alertId)
                                }
                            },
                            enabled = !vm.historyLoading
                        ) {
                            Text("Reintentar")
                        }
                    }
                    vm.history.isEmpty() -> {
                        Text(
                            "No hay registros en el historial de esta alerta."
                        )
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 350.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(vm.history) { entry ->
                                Column(
                                    verticalArrangement =
                                        Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "${entry.previousStatus ?: "Sin estado previo"} → ${entry.newStatus}",
                                        style = MaterialTheme.typography.titleSmall
                                    )

                                    Text("Responsable: ${entry.changedBy}")
                                    Text("Fecha: ${entry.changedAt}")

                                    if (entry.comment.isNotBlank()) {
                                        Text("Comentario: ${entry.comment}")
                                    }

                                    HorizontalDivider()
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showHistory = false }
                ) {
                    Text("Cerrar")
                }
            }
        )
    }

    if (showNotifications) {
        AlertDialog(
            onDismissRequest = { showNotifications = false },
            title = { Text("Avisos de SIMPLE") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        when (vm.user?.role?.uppercase()) {
                            "USER" -> "Avisos privados de SIMPLE sobre el estado de tus reportes. No son alertas públicas ni confirman que organismos externos hayan recibido el reporte."
                            "INSTITUTION", "ADMIN" -> "Avisos internos de SIMPLE sobre reportes pendientes de revisión. No son alertas públicas ni confirman despacho a organismos externos."
                            else -> "Avisos de SIMPLE sobre reportes. No son alertas públicas ni confirman contacto con organismos externos."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    TextButton(
                        onClick = vm::loadNotifications,
                        enabled = !vm.notificationsLoading
                    ) { Text("Actualizar avisos") }
                    vm.notificationsError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                    if (vm.notificationsLoading) {
                        CircularProgressIndicator()
                    } else if (vm.notifications.isEmpty() && vm.notificationsError == null) {
                        Text("No tienes avisos por ahora.")
                    }
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(vm.notifications, key = { it.id }) { notice ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(notice.title, style = MaterialTheme.typography.titleSmall)
                                    Text(notice.body)
                                    Text(notice.createdAt, style = MaterialTheme.typography.bodySmall)
                                    if (notice.readAt == null) {
                                        TextButton(
                                            onClick = { vm.markNotificationRead(notice.id) },
                                            enabled = !vm.notificationsLoading
                                        ) { Text("Marcar como leído") }
                                    } else {
                                        Text("Leído", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNotifications = false }) { Text("Cerrar") }
            }
        )
    }
}

private data class SafetyArticle(
    val title: String,
    val introduction: String,
    val recommendations: List<String>,
    val sourceName: String,
    val sourceUrl: String
)

private val safetyArticles = listOf(
    SafetyArticle(
        title = "Sismos: protégete durante el movimiento",
        introduction = "Identifica de antemano un lugar de protección sísmica y mantén la calma.",
        recommendations = listOf(
            "Protégete y afírmate debajo de un elemento firme; si no puedes, ubícate junto a él.",
            "En la calle, aléjate de edificios, postes y cables eléctricos.",
            "Si estás en la costa y el sismo te dificulta mantenerte en pie, evacúa de inmediato hacia un punto de encuentro o área de seguridad."
        ),
        sourceName = "SENAPRED · Sismos",
        sourceUrl = "https://www.senapred.cl/sismos/"
    ),
    SafetyArticle(
        title = "Incendios forestales: prevén y aléjate del fuego",
        introduction = "El fuego puede propagarse rápidamente. No intentes exponerte para combatirlo.",
        recommendations = listOf(
            "Aléjate del avance del fuego y del humo, y sigue las instrucciones de las autoridades.",
            "Si debes evacuar, SENAPRED recomienda hacerlo a pie cuando sea posible.",
            "Ante un foco, avisa a CONAF (130), Bomberos (132) o Carabineros (133); no supongas que otra persona ya llamó."
        ),
        sourceName = "SENAPRED · Incendios forestales",
        sourceUrl = "https://www.senapred.cl/incendios-forestales/"
    ),
    SafetyArticle(
        title = "Marejadas: mantén distancia del borde costero",
        introduction = "El oleaje y las rompientes pueden alcanzar roqueríos, playas y paseos costeros.",
        recommendations = listOf(
            "No te acerques a roqueríos ni interactúes con las rompientes.",
            "No ingreses al mar ni realices actividades náuticas o deportivas sin autorización.",
            "Infórmate por los avisos de la Autoridad Marítima y respeta cierres y señalizaciones."
        ),
        sourceName = "DIRECTEMAR · Seguridad ante marejadas",
        sourceUrl = "https://www.directemar.cl/temporada-estival-2024-2025-autoridad-maritima-llama-a-la-prevencion-y"
    ),
    SafetyArticle(
        title = "Prepara a tu familia antes de una emergencia",
        introduction = "Un plan acordado ayuda a que cada persona sepa qué hacer y dónde reunirse.",
        recommendations = listOf(
            "Reconoce las amenazas de tu entorno y define zonas seguras y rutas de evacuación.",
            "Acuerda roles, contactos y un punto de encuentro familiar.",
            "Prepara un kit de emergencia y practica el plan periódicamente."
        ),
        sourceName = "SENAPRED · Familia Preparada",
        sourceUrl = "https://www.senapred.cl/familia-preparada/"
    )
)

@Composable
private fun PublicInformationScreen(modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Infórmate y prepárate", style = MaterialTheme.typography.headlineSmall)
            Text("Recomendaciones para actuar antes y durante una emergencia.")
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Este contenido es educativo y preventivo; no constituye una alerta oficial. En una emergencia, sigue las instrucciones de las autoridades y consulta sus canales vigentes.",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        items(safetyArticles) { article ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(article.title, style = MaterialTheme.typography.titleMedium)
                    Text(article.introduction)
                    article.recommendations.forEach { recommendation ->
                        Text("• $recommendation")
                    }
                    HorizontalDivider()
                    Text(article.sourceName, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { uriHandler.openUri(article.sourceUrl) }) {
                        Text("Consultar fuente oficial")
                    }
                }
            }
        }
    }
}

@Composable
private fun PublicAlertsScreen(
    vm: SimpleViewModel,
    modifier: Modifier = Modifier,
    showMyReports: Boolean = true,
    onBack: (() -> Unit)? = null
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            onBack?.let { back ->
                TextButton(onClick = back) { Text("Volver") }
            }
            Text("Avisos públicos", style = MaterialTheme.typography.headlineSmall)
            Text(
                if (showMyReports) "Los avisos públicos y tus reportes tienen estados distintos."
                else "Avisos oficiales vigentes; no necesitas iniciar sesión para consultarlos."
            )
            TextButton(
                onClick = vm::loadPublicFeed,
                enabled = !vm.publicFeedLoading
            ) { Text("Actualizar avisos") }
        }

        if (vm.publicFeedLoading) item { CircularProgressIndicator() }

        vm.publicFeedError?.let { error ->
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(error, color = MaterialTheme.colorScheme.error)
                        TextButton(
                            onClick = vm::loadPublicFeed,
                            enabled = !vm.publicFeedLoading
                        ) { Text("Reintentar avisos públicos") }
                    }
                }
            }
        }

        vm.publicFeed?.let { feed ->
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (feed.state == "NOT_CONNECTED") {
                            Text("Fuentes oficiales no conectadas")
                        } else if (feed.alerts.isEmpty()) {
                            Text("No hay avisos públicos vigentes.")
                        }
                        Text(feed.message, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        vm.publicFeed?.alerts?.let { notices ->
            items(notices) { notice ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("${alertTypeLabel(notice.type)} · ${notice.title}", style = MaterialTheme.typography.titleMedium)
                        Text(notice.message)
                        Text("Fuente: ${notice.source}", style = MaterialTheme.typography.bodySmall)
                        Text("Cobertura: ${notice.area}", style = MaterialTheme.typography.bodySmall)
                        Text("Publicado: ${notice.publishedAt}", style = MaterialTheme.typography.bodySmall)
                        notice.validUntil?.let { Text("Vigente hasta: $it", style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }

        if (showMyReports) {
            item {
                HorizontalDivider()
                Text("Mis reportes", style = MaterialTheme.typography.titleLarge)
                Text("Solo tú y el equipo interno autorizado pueden ver estos reportes.")
            }

            if (vm.alertsLoading) item { CircularProgressIndicator() }

            vm.alertsError?.let { error ->
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text(error, color = MaterialTheme.colorScheme.error)
                            TextButton(
                                onClick = vm::loadAlerts,
                                enabled = !vm.alertsLoading
                            ) { Text("Reintentar mis reportes") }
                        }
                    }
                }
            }

            if (vm.alerts.isEmpty() && !vm.alertsLoading) {
                item { Text("Aún no has enviado reportes.") }
            }

            items(vm.alerts) { alert ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("${alertTypeLabel(alert.type)} · ${alertClassificationLabel(alert.level)}", style = MaterialTheme.typography.titleMedium)
                        Text("Estado del reporte: ${reportStatusLabel(alert.status)}")
                        Text("Fecha: ${alert.createdAt}", style = MaterialTheme.typography.bodySmall)
                        Text(alert.message)
                        if (alert.latitude != null && alert.longitude != null) {
                            Text("Coordenadas registradas (precisión no almacenada): ${alert.latitude}, ${alert.longitude}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportsScreen(
    vm: SimpleViewModel,
    canManageAlerts: Boolean,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Reportes de emergencias", style = MaterialTheme.typography.headlineSmall)
            Text("Reportes internos: ${vm.alerts.size}")
        }

        if (canManageAlerts) {
            vm.summaryError?.let { error ->
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text(error, color = MaterialTheme.colorScheme.error)
                            TextButton(
                                onClick = vm::loadSummary,
                                enabled = !vm.summaryLoading
                            ) { Text("Reintentar resumen") }
                        }
                    }
                }
            }

            vm.summary?.let { summary ->
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Resumen institucional", style = MaterialTheme.typography.titleMedium)
                            Text("Pendientes: ${summary.pending} · Validadas: ${summary.validated}")
                            Text("Activas internamente: ${summary.active} · Rechazadas: ${summary.rejected}")
                            Text("Resueltas: ${summary.resolved} · Vencidas: ${summary.expired}")
                            Text("Total: ${summary.totalAlerts}")
                        }
                    }
                }
            }
        }

        if (vm.alertsLoading) {
            item { CircularProgressIndicator() }
        }

        vm.alertsError?.let { error ->
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(error, color = MaterialTheme.colorScheme.error)
                        TextButton(
                            onClick = vm::loadAlerts,
                            enabled = !vm.alertsLoading
                        ) { Text("Reintentar carga de reportes") }
                    }
                }
            }
        }

        if (vm.alerts.isEmpty() && !vm.alertsLoading) {
            item { Text("No hay reportes disponibles.") }
        }

        items(vm.alerts) { alert ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("${alertTypeLabel(alert.type)} · ${alertClassificationLabel(alert.level)}", style = MaterialTheme.typography.titleMedium)
                    Text("Estado interno: ${reportStatusLabel(alert.status)}")
                    Text("Fecha: ${alert.createdAt}", style = MaterialTheme.typography.bodySmall)
                        alert.createdBy?.let {
                            Text("Registrado por cuenta #$it", style = MaterialTheme.typography.bodySmall)
                        }
                        if (alert.updatedBy != null && alert.updatedBy != alert.createdBy) {
                            Text("Última gestión por cuenta #${alert.updatedBy}", style = MaterialTheme.typography.bodySmall)
                        }
                        alert.updatedAt?.takeIf { it != alert.createdAt }?.let {
                            Text("Última actualización: $it", style = MaterialTheme.typography.bodySmall)
                        }
                        alert.activatedAt?.let {
                            Text("Activada en flujo interno: $it", style = MaterialTheme.typography.bodySmall)
                        }
                        alert.resolvedAt?.let {
                            Text("Resuelta: $it", style = MaterialTheme.typography.bodySmall)
                        }
                        alert.expiresAt?.let {
                            Text("Vigencia registrada hasta: $it", style = MaterialTheme.typography.bodySmall)
                        }
                    Text(alert.message)
                    if (alert.latitude != null && alert.longitude != null) {
                        Text("Coordenadas registradas (precisión no almacenada): ${alert.latitude}, ${alert.longitude}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(vm: SimpleViewModel, modifier: Modifier = Modifier) {
    val user = vm.user
    val role = user?.role?.uppercase()
    val isModerator = role == "INSTITUTION" || role == "ADMIN"
    val preferences = vm.notificationPreferences
    val enabled = if (isModerator) preferences.reportReceivedEnabled else preferences.reportStatusChangedEnabled
    val title = if (isModerator) "Nuevos reportes ciudadanos" else "Cambios en tus reportes"
    val description = if (isModerator) {
        "Recibir una notificación del dispositivo cuando llegue un reporte pendiente de revisión interna."
    } else {
        "Recibir una notificación del dispositivo cuando cambie el estado interno de uno de tus reportes."
    }

    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Configuración", style = MaterialTheme.typography.headlineSmall)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Cuenta", style = MaterialTheme.typography.titleMedium)
                Text("Nombre: ${user?.name.orEmpty()}")
                Text("Correo: ${user?.email.orEmpty()}")
                Text(
                    "Rol: ${when (role) {
                        "INSTITUTION" -> "Institución"
                        "ADMIN" -> "Administración"
                        "USER" -> "Público"
                        else -> "No disponible"
                    }}"
                )
            }
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Notificaciones del dispositivo", style = MaterialTheme.typography.titleMedium)
                if (vm.notificationPreferencesLoading) {
                    CircularProgressIndicator()
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(title, modifier = Modifier.weight(1f))
                        Switch(
                            checked = enabled,
                            onCheckedChange = { newValue ->
                                val updated = if (isModerator) {
                                    preferences.copy(reportReceivedEnabled = newValue)
                                } else {
                                    preferences.copy(reportStatusChangedEnabled = newValue)
                                }
                                vm.updateNotificationPreferences(updated)
                            },
                            enabled = !vm.notificationPreferencesSaving
                        )
                    }
                    Text(description, style = MaterialTheme.typography.bodyMedium)
                }
                Text(
                    "Esta opción solo controla las notificaciones del dispositivo. Los avisos se conservan en SIMPLE. Si Android bloquea el permiso, no aparecerá el aviso del sistema.",
                    style = MaterialTheme.typography.bodySmall
                )
                if (vm.notificationPreferencesSaving) {
                    Text("Guardando preferencia…", style = MaterialTheme.typography.bodySmall)
                }
                vm.notificationPreferencesError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

private fun alertTypeLabel(type: String): String = when (type.trim().uppercase()) {
    "INCENDIO" -> "Incendio (subtipo no especificado)"
    "INCENDIO_FORESTAL" -> "Incendio forestal"
    "INCENDIO_ESTRUCTURAL" -> "Incendio estructural"
    "TERREMOTO" -> "Terremoto"
    "MAREJADAS" -> "Marejadas"
    else -> type.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
}

private fun alertClassificationLabel(level: String): String = when (level.trim().uppercase()) {
    "SIN_CLASIFICAR" -> "Sin clasificación oficial"
    else -> "Nivel legado: ${level.replace('_', ' ').lowercase()} (fuente no verificada)"
}

private fun reportStatusLabel(status: String): String = when (status.trim().uppercase()) {
    "PENDING" -> "Pendiente de revisión interna"
    "VALIDATED" -> "Revisado en SIMPLE"
    "ACTIVE" -> "Activo en flujo interno; no publicado"
    "REJECTED" -> "Rechazado en SIMPLE"
    "RESOLVED" -> "Cerrado en SIMPLE"
    "EXPIRED" -> "Vencido en SIMPLE; registro conservado"
    else -> status
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectField(
    label: String,
    selected: String,
    options: List<String>,
    onSelected: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it }
    ) {
        OutlinedTextField(
            value = selected,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            singleLine = true,
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            modifier = Modifier
                .menuAnchor()
                .fillMaxWidth()
        )

        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        onSelected(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

class MainActivity : ComponentActivity() {
    private lateinit var simpleViewModel: SimpleViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SimpleFirebaseMessagingService.ensureChannel(this)
        simpleViewModel = SimpleViewModel()
        consumeNotificationIntent(intent)
        setContent { SimpleApp(simpleViewModel) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeNotificationIntent(intent)
    }

    private fun consumeNotificationIntent(intent: Intent?) {
        val shouldOpenInbox = intent?.getBooleanExtra(
            SimpleFirebaseMessagingService.EXTRA_OPEN_NOTIFICATIONS,
            false
        ) == true || intent?.getStringExtra("screen") == "notifications"
        if (shouldOpenInbox && ::simpleViewModel.isInitialized) {
            simpleViewModel.notificationNavigationRequest = true
        }
    }
}
