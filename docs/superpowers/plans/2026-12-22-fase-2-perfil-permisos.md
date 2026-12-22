# Fase 2 — Perfil y permisos · Plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Que el perfil del cliente salga de `me`, `myPartner` y `myPermissions`, que se pueda editar con `updateMyPartner`, y que la app deje de crear o vincular partners con el CRUD genérico.

**Architecture:** Un `KarsysProfileApi` con las cuatro operaciones. Un `PermissionSet` inmutable resuelve comodines. El repositorio carga el perfil después de cada login o restauración, lo guarda en caché con su fecha en el Preferences DataStore y, en el primer login, completa el RIF pendiente del registro.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), kotlinx.serialization, OkHttp + MockWebServer, kotlinx-coroutines-test, Preferences DataStore.

**Spec:** `docs/superpowers/specs/2026-12-22-integracion-api-dev-design.md` (secciones 8 · Fase 2 y "Sin conexión")

**Depende de:** Fase 1 (`SessionTokenProvider.withAccessToken`, `PendingPartnerDetails`, `AuthSession.partnerId`).

## Global Constraints

- Código en inglés; textos visibles en español neutro; KDoc y comentarios en español.
- Colores solo desde `ui/theme/Color.kt`.
- No se editan crédito, lista de precios ni tipo de partner (no existen en `MyPartnerUpdateInput`).
- `taxId` lo normaliza el backend (sin separadores, mayúsculas); la app no lo reformatea antes de enviarlo.
- Cobertura ≥ 70 %. Pruebas: `.\gradlew.bat testRemoteDebugUnitTest`.

## Review Focus

1. Usuario cuyo partner tiene `customerCategory: null` → perfil "Particular", sin fallar (Task 3, `nullCategory_mapsToParticular`).
2. Guardar el perfil con un RIF ya usado por otro partner → `CONFLICT` en `taxId`; el formulario marca ese campo con el mensaje del servidor (Task 4, `updateProfile_conflict_marksTaxIdField`).
3. Abrir el perfil sin conexión → datos en caché con "Actualizado: <fecha>" (Task 3, `offline_returnsCachedProfileWithTimestamp`).
4. Primer login con RIF pendiente, pero el partner ya tiene RIF → no se sobrescribe (Task 3, `pendingTaxId_notAppliedWhenPartnerHasOne`).
5. Permiso `*.*.read` concede `sales.quote.read` pero no `sales.quote.create` (Task 2).

---

### Task 1: `KarsysProfileApi`

**Files:**
- Create: `app/src/main/kotlin/com/example/promo70/data/remote/profile/KarsysProfileModels.kt`
- Create: `app/src/main/kotlin/com/example/promo70/data/remote/profile/KarsysProfileApi.kt`
- Test: `app/src/test/kotlin/com/example/promo70/data/remote/profile/KarsysProfileApiTest.kt`

**Interfaces:**
- Produces (paquete `com.example.promo70.data.remote.profile`):
  - `@Serializable data class MyPartnerDto(val id: ScalarString, val publicId: String, val taxId: String? = null, val name: String, val email: String? = null, val phone: String? = null, val address: String? = null, val partnerType: String, val customerCategory: String? = null, val acceptsMarketingContact: Boolean = false)`
  - `data class MyPartnerUpdate(val taxId: String? = null, val name: String? = null, val email: String? = null, val phone: String? = null, val address: String? = null)` — solo se envían los campos no nulos.
  - `class KarsysProfileApi(private val client: KarsysGraphQlClient = KarsysGraphQlClient())`:
    - `suspend fun me(baseUrl: String, accessToken: String): MeDto` (reutiliza `MeDto` de la fase 1)
    - `suspend fun myPartner(baseUrl: String, accessToken: String): MyPartnerDto?`
    - `suspend fun updateMyPartner(baseUrl: String, accessToken: String, update: MyPartnerUpdate): MyPartnerDto`
    - `suspend fun myPermissions(baseUrl: String, accessToken: String): List<String>`
  - Nunca se piden `creditLimitUsd` ni `currentBalanceUsd`.

- [ ] **Step 1: Write the failing tests** (MockWebServer):
  - `myPartner_parsesNullableFields`: `taxId:null`, `customerCategory:null` → DTO con nulos.
  - `myPartner_nullWhenNoRecord`: `{"data":{"myPartner":null}}` → `null`.
  - `updateMyPartner_sendsOnlyNonNullFields`: `MyPartnerUpdate(phone = "0414-0000000")` → `variables.input == {"phone":"0414-0000000"}`.
  - `myPermissions_returnsCodes` y `me_sendsBearer`.
- [ ] **Step 2: Run** `.\gradlew.bat testRemoteDebugUnitTest --tests "*KarsysProfileApiTest*"` → FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** → PASS.
- [ ] **Step 5: Commit** `git commit -m "feat(perfil): cliente para me, myPartner y myPermissions"`

---

### Task 2: `PermissionSet`

**Files:**
- Create: `app/src/main/kotlin/com/example/promo70/domain/PermissionSet.kt`
- Test: `app/src/test/kotlin/com/example/promo70/domain/PermissionSetTest.kt`

**Interfaces:**
- Produces: `@Serializable data class PermissionSet(val codes: Set<String> = emptySet()) { fun allows(code: String): Boolean; companion object { val NONE: PermissionSet } }`.
  Reglas (igual que `src/rbac/wildcards.ts` del backend): `*` concede todo; `<módulo>.*` concede todo código que empiece por `<módulo>.`; `*.*.<acción>` concede todo código de 3 segmentos cuyo tercer segmento sea `<acción>`; si no, coincidencia exacta.

- [ ] **Step 1: Write the failing tests**: `star_allowsAnything`, `moduleWildcard_allowsOnlyThatModule` (`catalog.*` permite `catalog.product.read`, no `sales.quote.read`), `actionWildcard_matchesThirdSegment` (`*.*.read` permite `sales.quote.read`, no `sales.quote.create` ni `rbac.manage`), `exactMatch`, `none_allowsNothing`.
- [ ] **Step 2: Run** `.\gradlew.bat testRemoteDebugUnitTest --tests "*PermissionSetTest*"` → FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** → PASS.
- [ ] **Step 5: Commit** `git commit -m "feat(permisos): resolver permisos con comodines"`

---

### Task 3: Repositorio — perfil desde el backend y caché

**Files:**
- Modify: `app/src/main/kotlin/com/example/promo70/model/CommercialModels.kt` (`CustomerProfile`)
- Modify: `app/src/main/kotlin/com/example/promo70/data/repository/KarsysClientRepository.kt`
- Modify: `app/src/main/kotlin/com/example/promo70/data/remote/KarsysRemoteDataSource.kt` (quitar `ensurePartnerForAuthenticatedUser`, `findUserByPublicId`, `findPartnerByEmail`, `findPartnerByTaxId`, `ensurePartner`, `linkUserToPartner` y sus queries)
- Modify: `app/src/main/kotlin/com/example/promo70/data/remote/KarsysBackendModels.kt` (quitar `PartnerDto`, `UserRecordDto`, `UsersQueryData`, `PartnersQueryData`, `CreatePartnerData`, `UpdateUserData`)
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/KarsysClientScreen.kt` (inyectar `KarsysProfileApi`)
- Test: `app/src/test/kotlin/com/example/promo70/data/repository/KarsysClientRepositoryProfileTest.kt`

**Interfaces:**
- Consumes: Task 1, Task 2, `SessionTokenProvider.withAccessToken` y `PendingPartnerDetails` (fase 1).
- Produces:
  - `CustomerProfile` agrega `contactEmail: String = ""`, `phone: String = ""`, `address: String = ""`. `email` sigue siendo el correo de la cuenta (`Me.email`). `documentId` toma `taxId ?: ""`.
  - `data class ProfileSnapshot(val profile: CustomerProfile, val permissions: PermissionSet, val updatedAtEpochMillis: Long, val fromCache: Boolean)` en `model/AuthOutcomes.kt`.
  - `KarsysClientRepository`:
    - `suspend fun loadProfile(): Result<ProfileSnapshot>` — `me` + `myPartner` + `myPermissions`; guarda en caché; si hay `KarsysNetworkException` devuelve la caché con `fromCache = true` o el error si no hay caché.
    - `suspend fun updateProfile(update: MyPartnerUpdate): Result<ProfileSnapshot>`.
  - Mapeo de `accountType`: `customerCategory` `WORKSHOP_MECHANIC` o `FLEET` → `AccountType.WORKSHOP`; `PARTICULAR` o `null` → `AccountType.PARTICULAR`.
  - Caché: clave `karsys_profile_<userPublicId>` en el Preferences DataStore, JSON con `CustomerProfile`, `PermissionSet` y `updatedAtEpochMillis`.
  - RIF pendiente: en `loadProfile`, si existe `karsys_pending_partner_<email>` y `myPartner.taxId` es nulo o vacío, llamar `updateMyPartner(MyPartnerUpdate(taxId = pending.taxId))` y borrar la clave; si el partner ya tiene RIF, solo borrar la clave.
  - `signInWithCredentials` y `restoreAuthenticatedWorkspace` llaman `loadProfile()` y usan su `profile`; `ensurePartnerId` usa `session.partnerId` (de `me`) y deja de crear partners.

- [ ] **Step 1: Write the failing tests** (MockWebServer encolando `me`, `myPartner`, `myPermissions`):
  - `loadProfile_mapsPartnerFieldsAndPermissions`: `customerCategory:"WORKSHOP_MECHANIC"` → `accountType == WORKSHOP`; `phone`, `address`, `contactEmail` mapeados; `permissions.allows("x")` según la lista.
  - `nullCategory_mapsToParticular`.
  - `offline_returnsCachedProfileWithTimestamp`: primera carga OK, luego servidor cerrado → `fromCache == true` y el mismo `updatedAtEpochMillis`.
  - `pendingTaxId_appliedOnFirstLoad`: el servidor recibe `UpdateMyPartner` con `taxId:"V12345678"` y la clave pendiente desaparece.
  - `pendingTaxId_notAppliedWhenPartnerHasOne`: no se envía `UpdateMyPartner`.
  - `noGenericCrudCalls`: en todo el login, ninguna petición contiene `users(`, `partners(`, `createPartner` ni `updateUser`.
- [ ] **Step 2: Run** `.\gradlew.bat testRemoteDebugUnitTest --tests "*KarsysClientRepositoryProfileTest*"` → FAIL.
- [ ] **Step 3: Implement** y borrar el código y las pruebas del enlace manual de partners.
- [ ] **Step 4: Run** `.\gradlew.bat testRemoteDebugUnitTest` → PASS.
- [ ] **Step 5: Commit** `git commit -m "feat(perfil): perfil y permisos desde el backend con cache"`

---

### Task 4: ViewModel y modal de perfil editable

**Files:**
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/KarsysClientUiState.kt`
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/KarsysClientViewModel.kt`
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/components/KarsysModals.kt` (modal `AccountProfile`)
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/KarsysClientScreen.kt`
- Test: `app/src/test/kotlin/com/example/promo70/ui/karsys/KarsysClientViewModelTest.kt`

**Interfaces:**
- Consumes: Task 3.
- Produces:
  - Estado: `permissions: PermissionSet = PermissionSet.NONE`, `profileUpdatedAtLabel: String? = null`, `profileForm: ProfileFormState? = null`, donde `data class ProfileFormState(val taxId: String, val name: String, val contactEmail: String, val phone: String, val address: String, val isSaving: Boolean = false, val fieldErrors: Map<String, String> = emptyMap())`.
  - Eventos: `startProfileEdit()`, `updateProfileForm(transform: (ProfileFormState) -> ProfileFormState)`, `saveProfile()`, `cancelProfileEdit()`.
  - `saveProfile` envía solo los campos que cambiaron respecto al perfil actual. Un `KarsysGraphQlException` con `field` (`VAL-001` o `CONFLICT`) va a `fieldErrors[field] = message`; otro error va a toast.
  - El modal muestra el correo de la cuenta como solo lectura ("Correo de la cuenta") y el editable como "Correo de contacto". Si `profileUpdatedAtLabel` viene de caché, muestra "Actualizado: <fecha>".
  - Formato de fecha: `dd/MM/yyyy HH:mm` en la zona del dispositivo.

- [ ] **Step 1: Write the failing tests**:
  - `login_loadsPermissionsIntoState`.
  - `saveProfile_sendsOnlyChangedFields`: cambiar solo `phone` → el repo falso recibe `MyPartnerUpdate(phone = "0414-1111111")` con los demás campos en `null`.
  - `updateProfile_conflict_marksTaxIdField`: el repo devuelve `CONFLICT` con `field = "taxId"` → `profileForm.fieldErrors["taxId"]` contiene el mensaje.
  - `cachedProfile_showsUpdatedLabel`.
- [ ] **Step 2: Run** `.\gradlew.bat testRemoteDebugUnitTest --tests "*KarsysClientViewModelTest*"` → FAIL.
- [ ] **Step 3: Implement** estado, eventos y formulario.
- [ ] **Step 4: Run** `.\gradlew.bat testRemoteDebugUnitTest` → PASS; `.\gradlew.bat assembleRemoteDebug` → BUILD SUCCESSFUL.
- [ ] **Step 5: Commit** `git commit -m "feat(ui): perfil editable con updateMyPartner"`

---

### Task 5: Verificación contra Dev

- [ ] **Step 1:** Con una cuenta recién confirmada (registrada con cédula en la fase 1), iniciar sesión → el perfil muestra la cédula ya aplicada.
- [ ] **Step 2:** Editar teléfono y dirección, cerrar y reabrir la app → los cambios persisten.
- [ ] **Step 3:** Modo avión → el perfil abre con "Actualizado: <fecha>".
