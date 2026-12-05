# SIMPLE — Etapa 6: checkpoint de inicio y avance

## Validación FCM con la app cerrada (05-12-2026)

- Se confirmó con `simple_push_stage.push_notification_outbox` que el evento `id=1` terminó en `SENT`, `attempts=5`; la usuaria confirmó que la notificación llegó al emulador mientras SIMPLE estaba cerrada desde recientes.
- El intento anterior había terminado en `FAILED` con `UNKNOWN`. Se reintentó el mismo evento existente en la base aislada; no se creó otra alerta. Tras reiniciar el backend para cargar el registro diagnóstico, el evento se entregó correctamente. El resultado es compatible con un fallo transitorio; no demuestra que cerrar la app causara el error.
- Se validaron recepción con SIMPLE abierta, en segundo plano y cerrada, y apertura de la bandeja Avisos al tocar la notificación. Son pruebas de staging; no prueban entrega garantizada ni despacho público.
- Se validó también `REPORT_STATUS_CHANGED`: el reporte sintético `alerts.id=1` (creado por `USER` id 1) pasó de `PENDING` a `ACTIVE` mediante la cuenta institucional de prueba; la usuaria confirmó la notificación en el emulador. La fila `push_notification_outbox.id=2` quedó `SENT`, `recipient_id=1`, `attempts=1`. El cambio es parte del flujo interno y no publica una alerta oficial.
- El backend registra desde este cambio únicamente código seguro y estado HTTP de fallos FCM (`code`/`http`), sin FID, token, credenciales ni contenido. No se reprodujo el fallo después de añadir el estado HTTP.
- Pendiente de etapa 6: permiso denegado; reconexión y token/instalación rotados; recuperación de outbox e idempotencia; preferencias por categoría; revisar privacidad/configuración y el diff de Git. Confirmar la disposición de datos sintéticos antes de cualquier limpieza. No activar push contra `simple_db`.

## Validación de entrega push FCM en staging (03-12-2026)

- Compilación Android posterior al cambio de registro FID: `:app:assembleDebug` — `BUILD SUCCESSFUL` en 47 s; APK instalado en el emulador (`adb install -r` → `Success`).
- Causa del fallo inicial: FCM respondió `UNREGISTERED`; Android obtenía el FID desde Firebase Installations sin registrar explícitamente la instalación con Firebase Messaging. Se añadió `firebase_messaging_installation_id_enabled=true` al manifiesto y se invoca `FirebaseMessaging.register()` antes de enviar el FID al backend.
- La cuenta de prueba `INSTITUTION` quedó con una instalación registrada (`user_id=2`) después de instalar y abrir la app actualizada. El FID no se copia en el checkpoint.
- En `simple_push_stage` se usó una cuenta `USER` sintética (`id=1`) para un único reporte forestal de prueba (`alert id=1`, `PENDING`). Este generó el evento privado `REPORT_RECEIVED` para la cuenta moderadora (`id=2`). La usuaria confirmó que recibió la notificación del dispositivo y que al tocarla se abrió SIMPLE en el modal/bandeja Avisos.
- `push_notification_outbox` para el evento `id=1` quedó `SENT` (`attempts=5` tras los reintentos controlados). El backend se inició con `APP_PUSH_ENABLED=true` y credencial Firebase externa al repositorio. La notificación apareció en Ajustes; permiso Android y canal estaban habilitados.
- Alcance: esta es una validación exitosa de envío y navegación en **staging**, no una notificación pública ni una validación de disponibilidad para emergencias. `simple_db` no se usó para generar el reporte de prueba.
- Pendiente en ese momento: revisar entrega con app en segundo plano/cerrada, reconexión y recuperación de instalaciones vencidas/rotadas. La prueba posterior del 05-12-2026 confirma recepción con la app cerrada; ver el checkpoint superior.
- La clase `PushOutboxDispatcher` ahora registra únicamente el código/clase segura del error FCM, sin imprimir FID, token ni contenido.

## Configuración e implementación inicial de FCM (01-12-2026)

- La usuaria confirmó que guardó `android/app/google-services.json`. La configuración cliente corresponde al proyecto Firebase `simple-f9a41` y al paquete `cl.simple.app`; el archivo se parseó y sus identificadores coinciden. No es una credencial privada del servidor. Puede formar parte del repositorio para que el plugin Google Services configure la app en otros equipos.
- Android ya integra el plugin Google Services, Firebase Messaging e Installations, permiso contextual de notificaciones en Android 13+, canal `Avisos de SIMPLE` y apertura de la bandeja al tocar una notificación.
- El backend contiene registro/eliminación autenticados de instalaciones, cola durable outbox y envío Firebase Admin con mensajes genéricos de prioridad normal. Solo considera los eventos privados `REPORT_RECEIVED` y `REPORT_STATUS_CHANGED`; no publica estados de reporte como alertas públicas.
- **El envío de backend sigue apagado por defecto** (`APP_PUSH_ENABLED=false`). Para encenderlo falta configurar en el equipo/entorno del backend las credenciales de Firebase Admin mediante `GOOGLE_APPLICATION_CREDENTIALS`; el archivo de cuenta de servicio no debe copiarse al repo ni compartirse en el chat. Verificar también que la API de Cloud Messaging esté habilitada en Firebase.
- El backend agrega las tablas `push_installations` y `push_notification_outbox` al iniciar porque `spring.jpa.hibernate.ddl-auto=update` aplica cambios al esquema aun con push apagado. Antes de iniciar la nueva versión contra MySQL, confirmar un respaldo reciente y válido; el respaldo registrado del 27-11-2026 es anterior a estas tablas.
- Estado de validación de esta reanudación: inspección estática y correspondencia de configuración realizadas; no se compiló ni ejecutó la app/backend ni se probó entrega FCM en esta sesión. No hacer commit/push hasta compilar, probar el flujo con staging aislado y actualizar la evidencia.
- `android/app/google-services.json` no contiene una clave de cuenta de servicio ni contraseña, pero revisar diff/archivos antes del commit y mantener excluidos cualquier JSON de Admin SDK, keystore, tokens, `.env`, logs y respaldos.

## Inicio y auditoría (27-11-2026)

- Checkout: `C:\Users\cflor\Desktop\kotlin\SIMPLE`.
- Rama base `etapa5`, limpia y sincronizada con `origin/etapa5` en `532575d` (`Etapa 5: cubrir validaciones de registro y marejadas`). Se abrió la rama local `etapa6`; no tiene remoto configurado ni se ha publicado.
- La hoja de ruta aún marcaba la etapa 5 en curso pese al checkpoint, commit y push ya completados. Se actualizó `HOJA_DE_RUTA_SIMPLE.md` con el cierre de etapa 5 y el estado real de etapa 6.
- Brecha confirmada: no existían modelo, almacenamiento ni endpoints de notificaciones. Android tenía declarado `POST_NOTIFICATIONS`, pero no generaba notificaciones del sistema. No había preferencias funcionales.
- Se conserva la decisión de moderación interna: reportes públicos de incendios/terremotos requieren revisión interna; SIMPLE no despacha ni publica avisos oficiales.

## Primer corte: avisos dentro de SIMPLE

- Aviso interno persistente a cuentas `INSTITUTION`/`ADMIN` cuando entra un reporte de una cuenta `USER`.
- Aviso al reportante `USER` cuando una cuenta moderadora cambia el estado de su reporte.
- Consulta autenticada por cuenta y acuse de lectura individual. Los usuarios no pueden consultar ni marcar avisos de otra cuenta.
- Mostrar en Android un contador de no leídos y una bandeja dentro de la app.
- Este primer corte no incluye notificaciones push/Android, correo/SMS, entrega a Bomberos/CONAF ni publicación pública. La prioridad posterior de push se registra en el ajuste del 29-11-2026.

## Avance de implementación (27-11-2026)

- Backend: se añadió la entidad `UserNotification` en `user_notifications`, clave única destinatario/evento e índice por destinatario/fecha. Los avisos quedan ligados transaccionalmente al alta o cambio de estado. El API expone bandeja de los últimos 100 y operación idempotente de lectura.
- Privacidad: la bandeja se resuelve desde la identidad autenticada; los reportes propios siguen siendo el único origen de avisos de estado para `USER`. A moderadores se muestra solo tipo y folio, sin nombre/correo del reportante.
- Android: botón superior “Avisos”, contador, listado, reintento de carga y marca de leído. Se retiró el permiso Android `POST_NOTIFICATIONS` porque este corte es solo dentro de la app.
- Pruebas backend: `BUILD SUCCESSFUL` con H2. XML: 75 casos, 0 fallos, 0 errores, 0 omitidos (AlertApiTest 26, AlertPersistenceIntegrationTest 1, AlertTransitionMatrixTest 30, JwtSecurityTest 9, NotificationApiTest 3, NotificationServiceTest 6). La integración H2 persistió y recargó el nuevo registro de aviso.
- Android: `:app:assembleDebug --offline --no-daemon --max-workers=1 --console=plain` — `BUILD SUCCESSFUL` en 59 s; persiste advertencia preexistente de `Modifier.menuAnchor()`.
- 28-11-2026: a partir de la observación de la usuaria, el texto explicativo de la bandeja distingue avisos privados de `USER` y avisos de revisión para `INSTITUTION`/`ADMIN`. Se corrigió un error tipográfico en el import de `verticalScroll`; la compilación fallida antes de corregirlo no afectó backend. APK final compilado e instalado en `emulator-5554` (`adb install -r` → `Success`); revisión visual de la nueva redacción pendiente.
- `git diff --check` sin errores de whitespace; Git informó conversiones LF/CRLF habituales. El backend inició correctamente con MySQL después del respaldo del 27-11-2026; Hibernate actualizó el esquema al incorporar `user_notifications`. No se crearon reportes de prueba.

## Seguridad del esquema y siguientes validaciones

- `backend/src/main/resources/application.properties` usa `spring.jpa.hibernate.ddl-auto=update` y apunta por defecto a `simple_db`. El inicio confirmado del 27-11-2026 ocurrió después de validar un respaldo actual (`C:\Users\cflor\Documents\SIMPLE-backups\simple_db-etapa6-20261127-234856.sql`, 10.481 bytes); Hibernate actualizó el esquema. No se hicieron escrituras de alertas de prueba.
- Las pruebas automatizadas con H2 no modificaron la base local compartida. No generar reportes de prueba en `simple_db`; los flujos de FCM se validarán en staging aislado.
- Falta revisar visualmente el APK ya instalado: botón, contador, estado vacío, error/reintento, acuse de lectura y texto según cada rol. El backend inició tras validar un respaldo reciente; la tabla `user_notifications` se añadió mediante `ddl-auto=update`.
- No crear un reporte de prueba ni cambiar su estado en `simple_db`. La prueba de flujo completo con datos sintéticos requiere un entorno aislado separado del MySQL local; los servicios, permisos y persistencia están cubiertos por la suite H2.
- Aún no se implementan preferencias, expiración/retención configurable, push, reintentos de entrega externa ni outbox. La persistencia transaccional actual solo cubre el registro interno.
- No preparar commit ni push hasta revisión manual y diff final. Excluir cachés, compilados, logs de crash, secretos y respaldos; mantener el informe maestro fuera de Git.

## Ajuste de prioridad solicitado (29-11-2026)

- Mantener la bandeja “Avisos” tal como está: mensajes privados de SIMPLE, con lectura/acuse; no convertir “leído” en cierre o cambio de estado del reporte.
- Nueva prioridad: avisos visibles del dispositivo cuando SIMPLE esté en segundo plano o cerrada. Para eventos originados en backend, la opción elegida para evaluar es Firebase Cloud Messaging (FCM), más notificación Android local en un canal de categoría. Una alarma exacta de `AlarmManager` no puede conocer por sí sola un cambio remoto y está diseñada para acciones locales con hora precisa.
- Android tiene `targetSdk=35`; el manifiesto actual no contiene `POST_NOTIFICATIONS`. El módulo no incluye Firebase SDK, plugin Google Services, `google-services.json`, servicio receptor ni registro de tokens. Hay que obtener/configurar un proyecto Firebase para `cl.simple.app` y proteger las credenciales de servidor fuera de Git antes de programar la entrega.
- Eventos iniciales posibles: (a) moderador interno recibe un reporte ciudadano nuevo; (b) reportante recibe cambio de estado de su propio reporte. Son notificaciones privadas, no alerta pública ni constancia de respuesta humana.
- Push para la población queda diferido hasta que exista entidad independiente de alerta pública, fuente/operador oficial autorizado, zona y vigencia. No enviar como emergencia pública el estado `ACTIVE` actual del flujo interno.
- Criterio técnico: pedir permiso Android 13+ en contexto, crear canales comprensibles y respetar preferencias; usar prioridad FCM alta solo para contenido visible urgente que justifique interrupción. No prometer entrega garantizada; probar Doze, dispositivo offline, token inválido y reintentos en staging. Mantener fallback de canales oficiales de emergencia.
- Fuentes primarias: [permiso Android 13+](https://developer.android.com/develop/ui/views/notifications/notification-permission), [canales Android](https://developer.android.com/develop/ui/views/notifications/channels), [prioridad FCM](https://firebase.google.com/docs/cloud-messaging/android-message-priority), [recepción Android](https://firebase.google.com/docs/cloud-messaging/android/receive-messages), [Firebase Admin SDK](https://firebase.google.com/docs/admin/setup), [FCM HTTP v1](https://firebase.google.com/docs/cloud-messaging/send/v1-api) y [alarmas Android](https://developer.android.com/develop/background-work/services/alarms).
