# SIMPLE — Etapa 5 checkpoint de inicio y brechas

## Estado de inicio (17-11-2026)

- Rama local: `etapa4`. El árbol de trabajo ya contenía cambios locales de implementación/documentación; se preservan. No se hizo commit ni push en este checkpoint.
- Etapa 4.6 validada localmente: suite backend `BUILD SUCCESSFUL in 1m 10s`; Android `:app:assembleDebug` `BUILD SUCCESSFUL in 53s`; instalación APK `Success`; la persona usuaria confirmó la revisión de solo lectura del feed anónimo, lista propia `USER` y bandeja interna institucional.
- No se modificó ni probó con escrituras la base `simple_db`. Las pruebas backend se ejecutaron con configuración H2 de test.
- Arquitectura aún no equivale a despacho ni publicación oficiales. `INSTITUTION`/`ADMIN` siguen siendo moderadores globales; no hay ámbito por agencia/territorio ni captura GPS cliente.

## Revisión de brechas de etapa 5

| Dato/requisito | Estado actual | Consecuencia y decisión |
|---|---|---|
| Lista institucional de reportes | Parcialmente implementada: `ReportsScreen` muestra lista de alertas y resumen global; el origen es `/api/alerts`, aún no existe entidad/end-point separado de `Report`. | Conservar compatibilidad en este corte; no migrar modelo ni crear tablas sin necesidad definida. |
| Creador/última gestión | Brecha encontrada en la auditoría; el avance 5.1 ya añade los IDs al DTO institucional. | ID de cuenta solo para `INSTITUTION`/`ADMIN`; el DTO de `USER` los deja nulos. No nombres/correos ni otra información personal. |
| Activación/resolución/vencimiento | El DTO y la tarjeta institucional muestran marcas de tiempo registradas. | No inferir expiración ni cambiar estados automáticamente; usuarios confirmaron revisión de los flujos y la suite backend pasó. |
| Nivel | Nuevos registros tienen `SIN_CLASIFICAR`; niveles históricos permanecen. | Presentar como clasificación interna/no oficial. No recalcular legado. |
| Ubicación | Cliente obtiene una sola posición opcional en primer plano; el backend valida pares/rangos. No se guarda exactitud GPS. Para marejadas se exige describir sector y se rechazan coordenadas de teléfono. | No usar coordenadas actuales para despacho ni para afirmar zona afectada; integrar fuentes oficiales/precisión por separado en una etapa futura. |
| Resumen y conteos | `GET /api/reports/summary` restringido a `INSTITUTION`/`ADMIN`, conteos globales desde las alertas existentes. | Mantener lectura únicamente y documentar que no hay segmentación institucional/territorial. |

## Subfases

1. **5.1 Ciclo de vida y actor — implementada y validada previamente:** `AlertDto` expone `createdBy`, `updatedBy`, `updatedAt`, `activatedAt`, `resolvedAt`, `expiresAt`; el backend oculta IDs a `USER`; tarjetas institucionales muestran IDs/fechas existentes. La usuaria reportó suite/build exitosos, instalación APK y comprobación de ambos roles. No exponer correo/nombre del reportante.
2. **5.2 Ubicación optativa — implementada y validada por la usuaria:** captura única en foreground, permiso en contexto, alternativa sin ubicación, cancelación al cerrar/desmarcar y antigüedad máxima 120 segundos. Sin seguimiento de fondo. La usuaria revisó la app tras las correcciones de semántica de ubicación/Marejadas y confirmó que está correcta.
3. **5.3 Coherencia y privacidad — validada:** revisión estática confirma reportes propios para `USER` y IDs de creador/gestor nulos; bandeja global y resumen de solo lectura para `INSTITUTION`/`ADMIN`; transiciones registran actor y fechas disponibles. Suite backend completa con `BUILD SUCCESSFUL` (26-11-2026). No escribir pruebas en `simple_db`.

## Regla de continuación

Actualizar este checkpoint con archivos, decisiones, pruebas/resultados y pendientes por subfase. Preparar commits solo con archivos revisados; excluir secretos, respaldos, cachés del IDE y datos de base local. Antes de cualquier escritura de datos, confirmar alcance y respaldos; si aparece una diferencia, detenerse y registrar evidencia.

## Correcciones durante etapa 5 (22-11-2026)

- Registro de cuenta: Android oculta la contraseña por defecto, permite mostrarla voluntariamente y pide confirmación; valida nombre, correo, mínimo de 8 caracteres, máximo de 72 bytes UTF-8 (límite de BCrypt) y coincidencia antes de enviar. Backend repite las validaciones críticas y normaliza espacios exteriores de nombre/correo. Inicio de sesión no impone reglas nuevas a cuentas existentes.
- Ubicación: la opción se entiende como “Estoy en el lugar del incidente”; se aclara que es una captura única, voluntaria y sin precisión almacenada. Las tarjetas indican que se trata de coordenadas registradas y que no se guardó su precisión. No usar para despacho ni estimar exactitud.
- Marejadas: la interfaz institucional pide zona/sector y oculta la opción GPS; backend responde 400 si se intenta crear el registro con coordenadas, sin guardar alerta ni historial. El sector debe describirse en el texto y el registro sigue siendo interno, no oficial.
- Archivos tocados en esta corrección: `android/app/src/main/java/cl/simple/app/MainActivity.kt`, `backend/src/main/kotlin/cl/simple/api/AuthController.kt`, `backend/src/main/kotlin/cl/simple/api/AlertController.kt`.
- Validación de esta corrección: Android `:app:assembleDebug --offline --no-daemon --max-workers=1 --console=plain` — `BUILD SUCCESSFUL in 1m 12s` (23-11-2026); APK instalada en `emulator-5554` — `Success`. La usuaria confirmó que revisó la app y quedó funcionando correctamente. Suite backend completa también pasó el 26-11-2026. `git diff --check` sin errores. No se hicieron escrituras en `simple_db`.

## Acceso a reportes desde menú fijo (24-11-2026)

- Se retiró el botón flotante `+` y se agregó la opción fija `+ Reportar` al menú inferior para `USER`, `INSTITUTION` y `ADMIN`. Abre el mismo formulario desde cualquiera de las secciones, sin cambiar la sección seleccionada ni el flujo de envío.
- La usuaria confirmó que pudo abrir y revisar la app tras el reinicio; después informó que compiló el cambio de menú y quedó correcto. No se modificó backend ni base de datos.

## Continuación y checkpoint (26-11-2026)

- La usuaria indicó que compiló/revisó la app y que el acceso fijo `+ Reportar` quedó correcto.
- La revisión estática de 5.3 sigue confirmando reportes propios para `USER`, bandeja/resumen global solo para `INSTITUTION`/`ADMIN`, transiciones con actor y fechas, y conteos sin escrituras.
- La suite backend terminó con `BUILD SUCCESSFUL in 42s` y `6 actionable tasks: 3 executed, 3 up-to-date`. Se ejecutó en el proyecto backend; no se detuvo ni se escribió en MySQL.
- Estado de etapa 5: desarrollo, compilación Android, instalación/revisión de la usuaria y suite backend están validados localmente. El árbol sigue en `etapa4` con cambios sin commit ni push; queda la revisión final del diff y decidir el commit de cierre.

## Avance 5.1 (17-11-2026)

- Cambios locales: `backend/src/main/kotlin/cl/simple/api/AlertController.kt`, `android/app/src/main/java/cl/simple/app/data/Api.kt`, `android/app/src/main/java/cl/simple/app/MainActivity.kt` y `backend/src/test/kotlin/cl/simple/AlertApiTest.kt`.
- El rol institucional recibe IDs de cuenta y marcas de tiempo ya almacenadas; `USER` no recibe IDs del creador/gestor. La tarjeta no infiere vencimiento ni publica registros.
- Al registrar este avance, pruebas y compilación estaban pendientes; posteriormente se validaron y la usuaria confirmó la revisión de los roles. No hubo cambios de esquema ni escrituras de base de datos.

## Avance 5.2 (18-11-2026)

- `android/app/src/main/java/cl/simple/app/DeviceLocation.kt`: solicitud de ubicación única con `LocationManager.getCurrentLocation` en API 30+; compatibilidad API 26–29 mediante una solicitud única con timeout de 20 segundos. Solo se acepta un fix reciente (hasta 120 segundos); se cancela la solicitud si el usuario cierra/retira la opción.
- `MainActivity.kt`: opción voluntaria dentro del formulario, explicación visible, solicitud de permiso al activarla, posibilidad de reintentar o continuar sin ubicación, botón de actualización antes de enviar y acuse que informa si el reporte se guardó con coordenadas o sin ellas.
- El manifiesto conserva permisos de ubicación coarse/fine en primer plano; no declara `ACCESS_BACKGROUND_LOCATION`, servicio de ubicación, ni seguimiento continuo. API backend/esquema MySQL no cambiaron.
- Android `:app:assembleDebug --offline --no-daemon --max-workers=1 --console=plain` — `BUILD SUCCESSFUL in 1m 28s` (37 tareas); advertencia preexistente de `Modifier.menuAnchor()` en `MainActivity.kt:1391`. Instalación del APK en `emulator-5554` — `Success`.
- Al registrar este avance, no se ejecutó backend test porque el backend no cambió. Posteriormente la usuaria confirmó que revisó la app y quedó funcionando correctamente. No se escribieron reportes de prueba en `simple_db`.

## Cobertura adicional de reglas de registro y marejadas (27-11-2026)

- Se añadieron pruebas de controlador para registro: contraseña menor a 8 caracteres, contraseña que supera 72 bytes UTF-8, correo con formato inválido y normalización de espacios exteriores en nombre/correo.
- Se añadió una prueba institucional que confirma que un reporte de marejadas con coordenadas del teléfono responde 400 y no guarda ni alerta ni historial.
- Archivo de prueba: `backend/src/test/kotlin/cl/simple/AlertApiTest.kt` (casos añadidos en el contexto web existente para reutilizar sus mocks).
- Compilación de pruebas: `:compileTestKotlin` terminó correctamente.
- Prueba selectiva de `AlertApiTest` ejecutada por la usuaria: `BUILD SUCCESSFUL in 24s`. El informe XML refleja 26 casos, 0 fallos, 0 errores y 0 omitidos; incluye los casos de registro y marejadas añadidos.
- Suite backend completa ejecutada por la usuaria: `BUILD SUCCESSFUL in 33s`. Los informes XML registran 66 casos en total: `AlertApiTest` 26, `AlertPersistenceIntegrationTest` 1, `AlertTransitionMatrixTest` 30 y `JwtSecurityTest` 9; 0 fallos, 0 errores y 0 omitidos. Incluye las pruebas nuevas de registro y marejadas.
- El informe maestro se actualizó en una copia fechada `Informe_Maestro_Actualizado_SIMPLE_2026-11-27.docx`; el archivo fuente del 20-10-2026 se conservó intacto.
- Sin escrituras en `simple_db`. `git diff --check` sin errores. Este cierre quedó publicado en `etapa5` mediante `532575d` (27-11-2026); la rama local/remota quedó sincronizada antes de iniciar etapa 6.
