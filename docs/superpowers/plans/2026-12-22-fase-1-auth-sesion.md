# Fase 1 — Autenticación y sesión · Plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Que un cliente real se registre, confirme su correo, inicie sesión como `MOBILE`, mantenga la sesión con refresh tokens rotativos y la cierre, sin que la app siga llamando operaciones de ventas que ahora responden `FORBIDDEN`.

**Architecture:** Un cliente de autenticación nuevo (`KarsysAuthApi`) habla con las mutations de auth. Un `SessionTokenProvider` centraliza el token: refresca antes de que venza, serializa los refrescos con un `Mutex` (single-flight) y reintenta una sola vez ante `UNAUTHENTICATED`. El repositorio y el ViewModel dejan de crear sesión al registrar y dejan de enviar pedidos al backend.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), kotlinx.serialization, OkHttp + MockWebServer (`mockwebserver3`), kotlinx-coroutines-test, Jetpack DataStore cifrado.

**Spec:** `docs/superpowers/specs/2026-12-22-integracion-api-dev-design.md` (secciones 4, 7 y 8 · Fase 1)

## Global Constraints

- Código en inglés; textos visibles y mensajes en español neutro; KDoc y comentarios en español.
- Colores solo desde `ui/theme/Color.kt`; nada de literales hexadecimales en otros archivos.
- El refresh token solo se guarda en `AuthSession` (DataStore cifrado AES-256-GCM / Android Keystore). Prohibido `EncryptedSharedPreferences`.
- `login` siempre envía `client: "MOBILE"`.
- Encabezado `x-lang: es` en toda petición (ya lo pone `KarsysGraphQlClient`).
- Cobertura ≥ 70 % en lógica nueva o modificada. Comando de pruebas: `.\gradlew.bat testRemoteDebugUnitTest` (el proyecto tiene flavors `remote`/`local`).
- Rama: `feat/integracion-api-dev` (parte de `origin/dev`).

## Review Focus

1. Dos peticiones que vencen a la vez disparan **un solo** `refreshToken`; la segunda usa el token nuevo (Task 4, prueba `concurrentCalls_triggerSingleRefresh`).
2. Refresh que responde `UNAUTHENTICATED` con `reason: REUSED` limpia la sesión y emite `sessionExpired`, sin reintentar en bucle (Task 4, `refreshReused_clearsSessionAndEmitsExpired`).
3. Sesión guardada con la versión anterior de `AuthSession` (sin `refreshExpiresAtEpochMillis`) se sigue leyendo (Task 2, `decodesLegacySessionWithoutNewFields`).
4. Cerrar sesión sin conexión limpia igual la sesión local (Task 5, `signOut_clearsLocalSessionEvenIfLogoutFails`).
5. Login con contraseña correcta y correo sin confirmar muestra el aviso de verificación con "Reenviar correo", no un error genérico (Task 6, `login_emailNotVerified_showsVerificationNotice`).

---

### Task 1: Extensiones de error del contrato PL-04

**Files:**
- Modify: `app/src/main/kotlin/com/example/promo70/data/remote/KarsysGraphQlClient.kt` (DTOs de error y `KarsysGraphQlException`)
- Test: `app/src/test/kotlin/com/example/promo70/data/remote/KarsysGraphQlClientErrorsTest.kt`

**Interfaces:**
- Produces:
  - `GraphQlErrorExtensions.reason: String? = null` (lee `extensions.reason`).
  - `GraphQlErrorDetail.requote: Boolean? = null` (lee `extensions.details.requote`).
  - `KarsysGraphQlException(message, code, field, reason, lockedUntil, traceId, extensionReason: String? = null, requote: Boolean = false)`; `reason` sigue siendo `details.reason`.

- [ ] **Step 1: Write the failing tests** — con `MockWebServer` y `KarsysGraphQlClient().execute(...)` sobre una query cualquiera:
  - `parsesTopLevelReason`: respuesta `{"errors":[{"message":"x","extensions":{"code":"UNAUTHENTICATED","reason":"REUSED"}}]}` → `ex.code == "UNAUTHENTICATED"`, `ex.extensionReason == "REUSED"`.
  - `parsesRequoteDetail`: `extensions: {code:"CONFLICT", details:{field:"validUntil", requote:true}}` → `ex.field == "validUntil"`, `ex.requote == true`.
  - `parsesLockedUntil`: `extensions: {code:"ACCOUNT_LOCKED", lockedUntil:"2026-12-22T18:30:00.000Z"}` → `ex.lockedUntil == "2026-12-22T18:30:00.000Z"`.
- [ ] **Step 2: Run** `.\gradlew.bat testRemoteDebugUnitTest --tests "*KarsysGraphQlClientErrorsTest*"` → FAIL (propiedades inexistentes).
- [ ] **Step 3: Implement** los campos nuevos y propagarlos al construir la excepción en `execute`.
- [ ] **Step 4: Run** el mismo comando → PASS.
- [ ] **Step 5: Commit** `git commit -m "feat(red): leer reason y requote de errores GraphQL"`

---

### Task 2: Sesión con refresh token real

**Files:**
- Modify: `app/src/main/kotlin/com/example/promo70/model/AuthSession.kt`
- Modify: `app/src/main/kotlin/com/example/promo70/data/repository/SessionRepository.kt` (interfaz y `DataStoreSessionRepository`)
- Modify: `app/src/main/kotlin/com/example/promo70/data/repository/KarsysClientRepository.kt` (`InMemorySessionRepository`)
- Test: `app/src/test/kotlin/com/example/promo70/data/local/datastore/SessionDataStoreTest.kt`

**Interfaces:**
- Produces:
  - `AuthSession.refreshExpiresAtEpochMillis: Long? = null`.
  - `AuthSession.hasRemoteTokens: Boolean` — `true` si `accessToken` y `refreshToken` no son nulos y `accessToken` no empieza por `"karsys_jwt_"` (prefijo de sesiones demo locales).
  - `SessionRepository.updateTokens(accessToken: String, refreshToken: String? = null, expiresAtEpochMillis: Long? = null, refreshExpiresAtEpochMillis: Long? = null)`.

- [ ] **Step 1: Write the failing tests** en `SessionDataStoreTest`:
  - `persistsRefreshTokenAndExpiry`: guardar `AuthSession(accessToken="a", refreshToken="r", refreshExpiresAtEpochMillis=123L)`, releer → mismos valores.
  - `decodesLegacySessionWithoutNewFields`: decodificar con el serializer el JSON `{"accessToken":"a","userId":"u"}` → `refreshExpiresAtEpochMillis == null`, `accessToken == "a"`.
  - `updateTokens_keepsRefreshExpiryWhenNull`: `updateTokens("a2", null, null, null)` conserva `refreshToken` y `refreshExpiresAtEpochMillis` previos.
  - `hasRemoteTokens_falseForDemoSession`: `AuthSession(accessToken="karsys_jwt_x", refreshToken="karsys_refresh_x").hasRemoteTokens == false`.
- [ ] **Step 2: Run** `.\gradlew.bat testRemoteDebugUnitTest --tests "*SessionDataStoreTest*"` → FAIL.
- [ ] **Step 3: Implement** el campo, la propiedad y el parámetro nuevo en ambas implementaciones de `SessionRepository`.
- [ ] **Step 4: Run** → PASS.
- [ ] **Step 5: Commit** `git commit -m "feat(sesion): guardar refresh token y su vencimiento"`

---

### Task 3: `KarsysAuthApi`

**Files:**
- Create: `app/src/main/kotlin/com/example/promo70/data/remote/auth/KarsysAuthModels.kt`
- Create: `app/src/main/kotlin/com/example/promo70/data/remote/auth/KarsysAuthApi.kt`
- Modify: `app/src/main/kotlin/com/example/promo70/data/remote/KarsysBackendModels.kt` (quitar `AuthUserDto`, `AuthPayloadDto`, `LoginMutationData`, `RegisterMutationData`, `MeQueryData`)
- Modify: `app/src/main/kotlin/com/example/promo70/data/remote/KarsysRemoteDataSource.kt` (quitar `login`, `register`, `LOGIN_MUTATION`, `REGISTER_MUTATION`)
- Test: `app/src/test/kotlin/com/example/promo70/data/remote/auth/KarsysAuthApiTest.kt`

**Interfaces:**
- Produces (paquete `com.example.promo70.data.remote.auth`):
  - `@Serializable data class MeDto(val id: String, val username: String, val email: String, val fullName: String, val emailVerified: Boolean = false, val roles: List<String> = emptyList(), val partnerId: ScalarString? = null)`
  - `@Serializable data class AuthPayloadDto(val accessToken: String, val expiresIn: Int, val refreshToken: String, val refreshExpiresIn: Int, val user: MeDto)`
  - `@Serializable data class RegisterResultDto(val user: MeDto, val verificationSent: Boolean)`
  - `class KarsysAuthApi(private val client: KarsysGraphQlClient = KarsysGraphQlClient())` con:
    - `suspend fun login(baseUrl: String, login: String, password: String): AuthPayloadDto`
    - `suspend fun register(baseUrl: String, username: String, email: String, fullName: String, password: String): RegisterResultDto`
    - `suspend fun refresh(baseUrl: String, refreshToken: String): AuthPayloadDto`
    - `suspend fun logout(baseUrl: String, accessToken: String, refreshToken: String): Boolean`
    - `suspend fun logoutAll(baseUrl: String, accessToken: String): Boolean`
    - `suspend fun resendVerificationEmail(baseUrl: String, email: String): Boolean`
    - `suspend fun requestPasswordReset(baseUrl: String, email: String): Boolean`
  - Las queries replican las de `docs/bruno/Auth` del backend (`user { id username email fullName emailVerified roles partnerId }`).

- [ ] **Step 1: Write the failing tests** (MockWebServer, patrón de `KarsysRemoteDataSourceTest`):
  - `login_sendsMobileClientAndParsesTokens`: el cuerpo enviado contiene `"client":"MOBILE"` y `"login":"taller.prueba@example.test"` (recortado); la respuesta con `refreshToken:"r1"`, `refreshExpiresIn:2592000`, `user.partnerId:"42"` se refleja en el DTO.
  - `register_returnsVerificationSentWithoutTokens`: respuesta `{"data":{"register":{"verificationSent":true,"user":{...,"emailVerified":false}}}}` → `verificationSent == true`; el username enviado está en minúsculas y el email en minúsculas.
  - `refresh_sendsTokenVariable`: variables `{"token":"r1"}`; devuelve el par nuevo.
  - `logout_sendsBearerAndRefreshToken`: encabezado `Authorization: Bearer a1` y variable `refreshToken:"r1"`.
  - `logoutAll_sendsBearer`.
  - `resendVerification_and_requestReset_returnTrue`.
- [ ] **Step 2: Run** `.\gradlew.bat testRemoteDebugUnitTest --tests "*KarsysAuthApiTest*"` → FAIL.
- [ ] **Step 3: Implement** `KarsysAuthApi` y sus DTOs; borrar los DTOs y métodos viejos. Borrar de `KarsysRemoteDataSourceTest` el caso que usaba `dataSource.login(...)` (Task 1 ya cubre el parseo de errores). Para que el módulo siga compilando, en `DefaultKarsysClientRepository` reemplazar `remote.login`/`remote.register` por un `KarsysAuthApi` creado internamente, manteniendo el comportamiento actual; Task 5 lo rehace.
- [ ] **Step 4: Run** `.\gradlew.bat testRemoteDebugUnitTest` → PASS.
- [ ] **Step 5: Commit** `git commit -m "feat(auth): cliente de autenticacion con refresh, logout y recuperacion"`

---

### Task 4: `SessionTokenProvider` (refresco single-flight)

**Files:**
- Create: `app/src/main/kotlin/com/example/promo70/data/repository/SessionTokenProvider.kt`
- Test: `app/src/test/kotlin/com/example/promo70/data/repository/SessionTokenProviderTest.kt`

**Interfaces:**
- Consumes: `KarsysAuthApi.refresh` (Task 3), `SessionRepository.updateTokens` y `AuthSession.hasRemoteTokens` (Task 2), `KarsysGraphQlException.extensionReason` (Task 1).
- Produces:
  ```kotlin
  class SessionTokenProvider(
      private val sessionRepository: SessionRepository,
      private val authApi: KarsysAuthApi,
      private val baseUrlProvider: suspend () -> String,
      private val nowMillis: () -> Long = System::currentTimeMillis,
      private val refreshSkewMillis: Long = 60_000L
  ) {
      val sessionExpired: SharedFlow<Unit>
      suspend fun currentAccessToken(): String?
      suspend fun <T> withAccessToken(block: suspend (accessToken: String?) -> T): T
  }
  ```
  - `currentAccessToken()`: `null` si la sesión no tiene tokens remotos; refresca si `expiresAtEpochMillis - now <= refreshSkewMillis`.
  - Refresco protegido por `Mutex`: dentro del lock se relee la sesión y, si el `accessToken` ya cambió respecto al que motivó el refresco, se usa ese sin llamar al backend.
  - `withAccessToken`: ejecuta `block(token)`; si lanza `KarsysGraphQlException` con `code == "UNAUTHENTICATED"` y había token, refresca **una vez** y reintenta **una vez**.
  - Si el refresco falla con `KarsysGraphQlException` (cualquier `UNAUTHENTICATED`, incluido `REUSED` o `SESSION_IDLE`): `sessionRepository.clearSession()`, emitir `sessionExpired` y relanzar. Un `KarsysNetworkException` se relanza sin limpiar la sesión.
  - Tras refrescar: `updateTokens(access, refresh, now + expiresIn*1000, now + refreshExpiresIn*1000)`.

- [ ] **Step 1: Write the failing tests** (con `InMemorySessionRepository` y un `KarsysAuthApi` apuntando a `MockWebServer`; reloj falso):
  - `freshToken_noRefresh`: sesión con vencimiento en 10 min → devuelve el token y el servidor recibe 0 peticiones.
  - `nearExpiry_refreshesAndPersists`: vence en 30 s → 1 petición `RefreshToken`; la sesión queda con `accessToken == "a2"`, `refreshToken == "r2"`.
  - `concurrentCalls_triggerSingleRefresh`: dos `async { currentAccessToken() }` con el token vencido → el servidor recibe exactamente 1 petición; ambos obtienen `"a2"`.
  - `unauthenticatedInBlock_refreshesAndRetriesOnce`: el bloque lanza `UNAUTHENTICATED` la primera vez → se refresca y el bloque corre 2 veces en total; si vuelve a fallar, se propaga sin tercer intento.
  - `refreshReused_clearsSessionAndEmitsExpired`: refresh responde `UNAUTHENTICATED` + `reason: REUSED` → sesión vacía, `sessionExpired` emitió 1 vez, se lanza la excepción.
  - `networkErrorOnRefresh_keepsSession`: el servidor se cierra → `KarsysNetworkException`, la sesión conserva los tokens.
  - `demoSession_returnsNull`.
- [ ] **Step 2: Run** `.\gradlew.bat testRemoteDebugUnitTest --tests "*SessionTokenProviderTest*"` → FAIL.
- [ ] **Step 3: Implement** `SessionTokenProvider` según las reglas de arriba (`MutableSharedFlow(extraBufferCapacity = 1)` para `sessionExpired`).
- [ ] **Step 4: Run** → PASS.
- [ ] **Step 5: Commit** `git commit -m "feat(sesion): refresco de token serializado con reintento unico"`

---

### Task 5: Repositorio — registro sin sesión, logout y pedidos solo locales

**Files:**
- Create: `app/src/main/kotlin/com/example/promo70/model/AuthOutcomes.kt`
- Modify: `app/src/main/kotlin/com/example/promo70/data/repository/KarsysClientRepository.kt`
- Modify: `app/src/main/kotlin/com/example/promo70/data/remote/KarsysRemoteDataSource.kt` (quitar `fetchSales`, `createSaleIdempotent`, `cancelSale`, `findSaleByPublicId`, `findProductBackendIdByOem` y sus queries)
- Modify: `app/src/main/kotlin/com/example/promo70/data/remote/KarsysBackendModels.kt` (quitar `RemoteSessionBundle`, DTOs de `Sale`/`SaleLine`)
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/KarsysClientScreen.kt:96-101` (construir `KarsysAuthApi` y `SessionTokenProvider` y pasarlos al repositorio)
- Test: `app/src/test/kotlin/com/example/promo70/data/repository/KarsysClientRepositoryAuthTest.kt`

**Interfaces:**
- Consumes: Tasks 2–4.
- Produces:
  - `data class RegistrationOutcome(val email: String, val verificationSent: Boolean)` en `model/AuthOutcomes.kt`.
  - `@Serializable data class PendingPartnerDetails(val email: String, val taxId: String)` en el mismo archivo (lo consume la fase 2).
  - Constructor: `DefaultKarsysClientRepository(sessionRepository, preferencesDataStore, remoteDataSource, authApi: KarsysAuthApi? = null, tokenProvider: SessionTokenProvider? = null)`.
  - Cambios en `KarsysClientRepository`:
    - `suspend fun registerAccount(name: String, documentId: String, email: String, password: String, username: String = ""): RegistrationOutcome` (sin `accountType`: el backend no lo recibe).
    - `suspend fun resendVerificationEmail(email: String): Result<Unit>`
    - `suspend fun requestPasswordReset(email: String): Result<Unit>`
    - `suspend fun signOut()` — llama `logout` si hay tokens remotos, ignora su error y siempre limpia la sesión.
    - `suspend fun signOutEverywhere(): Result<Unit>` — `logoutAll` y limpieza local.
    - `val sessionExpired: Flow<Unit>` — reexpone `tokenProvider.sessionExpired` (o `emptyFlow()` si no hay).
    - Se **eliminan** `syncOrderToBackend` y `cancelRemoteOrder`.
  - `signInWithCredentials` guarda `AuthSession` con `refreshToken`, `expiresAtEpochMillis` y `refreshExpiresAtEpochMillis` desde `AuthPayloadDto`; `partnerId` desde `user.partnerId`; `userNumericId` queda `null`.
  - `registerAccount` guarda `PendingPartnerDetails(email, documentId)` en el Preferences DataStore bajo la clave `karsys_pending_partner_<email en minúsculas>` y **no** guarda sesión.
  - `signInDemoAccount`: intenta `login`; ante cualquier excepción usa el modo demo local (sin `register`).
  - `loadRemoteWorkspace` deja de pedir ventas; los pedidos vienen solo del workspace local.
  - Todas las llamadas remotas autenticadas que quedan usan `tokenProvider.withAccessToken { token -> ... }` en lugar de `currentAccessTokenOrNull()`.

- [ ] **Step 1: Write the failing tests** (MockWebServer + `InMemorySessionRepository`):
  - `register_doesNotCreateSession_andStoresPendingTaxId`: tras `registerAccount(...)` → `sessionFlow.first().isAuthenticated == false`, resultado `verificationSent == true`, y la clave `karsys_pending_partner_ana@example.test` contiene `taxId = "V12345678"` (con un `PreferenceDataStoreFactory` sobre un archivo temporal).
  - `login_persistsRefreshTokenAndPartnerId`: sesión resultante con `refreshToken == "r1"` y `partnerId == "42"`.
  - `signOut_callsLogoutAndClearsSession`: el servidor recibe `Logout` con `refreshToken:"r1"`; la sesión queda vacía.
  - `signOut_clearsLocalSessionEvenIfLogoutFails`: servidor caído → la sesión queda vacía igual.
  - `signOutEverywhere_callsLogoutAll`.
  - `demoSignIn_fallsBackToLocalWhenLoginRejected`: login responde `EMAIL_NOT_VERIFIED` → devuelve el perfil demo local y no se envía ninguna petición `Register`.
- [ ] **Step 2: Run** `.\gradlew.bat testRemoteDebugUnitTest --tests "*KarsysClientRepositoryAuthTest*"` → FAIL.
- [ ] **Step 3: Implement** los cambios de interfaz e implementación; borrar el código de ventas del data source y sus pruebas en `KarsysRemoteDataSourceTest`.
- [ ] **Step 4: Run** `.\gradlew.bat testRemoteDebugUnitTest` → PASS en todo el módulo (ajustar las pruebas del ViewModel que dependían de `syncOrderToBackend` en el Task 6).
- [ ] **Step 5: Commit** `git commit -m "feat(auth): registro con verificacion, logout y pedidos solo locales"`

---

### Task 6: ViewModel y UI de autenticación

**Files:**
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/KarsysClientUiState.kt` (`AuthSheetTab`, `AuthNotice`, estado)
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/KarsysClientViewModel.kt` (auth, sincronización y cancelación de pedidos)
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/components/KarsysModals.kt` (modal `Auth` y `AccountProfile`)
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/KarsysClientScreen.kt` (cablear eventos nuevos)
- Modify: `app/src/main/kotlin/com/example/promo70/model/CommercialModels.kt` (texto de `OrderSyncStatus.PENDING_OFFLINE`)
- Test: `app/src/test/kotlin/com/example/promo70/ui/karsys/KarsysClientViewModelTest.kt`

**Interfaces:**
- Consumes: Task 5.
- Produces:
  - `AuthSheetTab { LOGIN, REGISTER, FORGOT_PASSWORD }`.
  - `sealed interface AuthNotice { data class VerificationPending(val email: String, val verificationSent: Boolean) : AuthNotice; data class PasswordResetSent(val email: String) : AuthNotice }` y `KarsysClientUiState.authNotice: AuthNotice? = null`.
  - ViewModel: `submitRegistration(name: String, documentId: String, email: String, password: String, username: String = "")`, `resendVerificationEmail(email: String)`, `requestPasswordReset(email: String)`, `signOutEverywhere()`.
  - Textos fijos:
    - Registro OK: "Te enviamos un enlace a <email>. Confírmalo y luego inicia sesión."
    - Registro sin correo enviado (`verificationSent == false`): "No pudimos enviar el correo de confirmación. Toca «Reenviar correo»."
    - Reenvío: toast "Si la cuenta existe y no está confirmada, te enviamos un nuevo enlace."
    - Recuperación: "Si el correo está registrado, recibirás un enlace para restablecer tu contraseña (vence en 30 minutos)."
    - `ACCOUNT_LOCKED`: "Cuenta bloqueada por intentos fallidos hasta las HH:mm." (hora local desde `lockedUntil`).
    - Sesión vencida (`sessionExpired`): toast "Tu sesión expiró. Inicia sesión de nuevo." y estado de invitado.
    - `OrderSyncStatus.PENDING_OFFLINE.displayLabel` = "Pendiente · se enviará cuando los pedidos en línea estén disponibles".
  - Comportamiento:
    - `EMAIL_NOT_VERIFIED` en login → `authNotice = VerificationPending(email, true)` y `authErrorMessage` con el mensaje del servidor.
    - El formulario de registro pierde el selector de tipo de cuenta (Particular/Taller); conserva nombre, cédula/RIF, correo, usuario opcional y contraseña.
    - `submitQuickOrder` con sesión guarda el pedido como `PENDING_OFFLINE` sin llamadas remotas; `syncPendingOrdersAndRefresh` solo refresca el bootstrap; `confirmOrderCancellation` solo cambia el estado local.
    - El modal `AccountProfile` agrega "Cerrar sesión en todos los dispositivos".
    - El ViewModel recolecta `repository.sessionExpired` en `init`.

- [ ] **Step 1: Write the failing tests** (patrón actual con `UnconfinedTestDispatcher` y un repositorio falso que implementa `KarsysClientRepository`):
  - `register_showsVerificationNotice_andStaysGuest`: tras `submitRegistration(...)` → `isGuest == true`, `authNotice is VerificationPending`.
  - `login_emailNotVerified_showsVerificationNotice`: el repo lanza `KarsysGraphQlException(code = "EMAIL_NOT_VERIFIED")` → `authNotice is VerificationPending`.
  - `login_accountLocked_showsLocalTime`: `lockedUntil = "2026-12-22T18:30:00.000Z"` con zona `America/Caracas` → mensaje contiene "14:30".
  - `forgotPassword_showsResetNotice`.
  - `sessionExpired_returnsToGuestWithToast`.
  - `checkout_keepsOrderPendingWithoutRemoteCall`: tras `submitQuickOrder()` con cliente autenticado → primer pedido con `status == PENDING_OFFLINE` y el repo falso registra 0 llamadas remotas de pedidos.
  - Actualizar/borrar las pruebas existentes que esperaban `RESERVED` o `PENDING_CONFLICT` al confirmar.
- [ ] **Step 2: Run** `.\gradlew.bat testRemoteDebugUnitTest --tests "*KarsysClientViewModelTest*"` → FAIL.
- [ ] **Step 3: Implement** estado, eventos y UI (pestaña "¿Olvidaste tu contraseña?" dentro del modal de auth; tarjeta de aviso con botón "Reenviar correo").
- [ ] **Step 4: Run** `.\gradlew.bat testRemoteDebugUnitTest` → PASS; `.\gradlew.bat assembleRemoteDebug` → BUILD SUCCESSFUL.
- [ ] **Step 5: Commit** `git commit -m "feat(ui): verificacion de correo, recuperacion de contrasena y sesion vencida"`

---

### Task 7: Verificación contra Dev

- [ ] **Step 1:** Instalar `remoteDebug` en un emulador y, contra `https://promo70api.amoreno.online`, registrar una cuenta nueva → aparece el aviso de verificación.
- [ ] **Step 2:** Iniciar sesión sin confirmar → aviso con "Reenviar correo".
- [ ] **Step 3:** Con una cuenta confirmada: iniciar sesión, cerrar sesión y volver a entrar; "Cerrar sesión en todos los dispositivos" deja también sin sesión a un segundo emulador en su siguiente petición.
- [ ] **Step 4:** Anotar en el PR cualquier diferencia con el contrato de la spec.
