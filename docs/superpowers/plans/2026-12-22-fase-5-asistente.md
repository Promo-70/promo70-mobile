# Fase 5 — Asistente de repuestos · Plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Que el cliente o el visitante describa el repuesto por texto, reciba la respuesta del asistente del backend (hoy siempre contingencia) y, cuando haya candidatos, confirme su elección antes de usarla.

**Architecture:** Un `KarsysAssistantApi` con `askAssistant` y `confirmAssistantCandidate` (públicas, con token opcional). El modelo de respuesta de la app se alinea con el del backend (`fallback`, `lowConfidence`, `clarification`, `queryId`). El modal del asistente agrega un modo `TEXT`; voz y foto siguen sintéticas.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), kotlinx.serialization, OkHttp + MockWebServer, kotlinx-coroutines-test.

**Spec:** `docs/superpowers/specs/2026-12-22-integracion-api-dev-design.md` (secciones 7 y 8 · Fase 5)

**Depende de:** Fase 1 (`SessionTokenProvider.currentAccessToken`), Fase 3 (`PartPriceState`, `toPartItem`, detalle de producto).

## Global Constraints

- RN-02 / RN-03: los candidatos son sugerencias, se muestran con su confianza y fuentes, y separados de las compatibilidades confirmadas. El usuario decide: nada pasa al carrito ni a una cotización sin `confirmAssistantCandidate`.
- Nunca se muestra un error técnico por la contingencia: `fallback = true` es una respuesta normal.
- Texto obligatorio, máximo 1000 caracteres (validar antes de enviar).
- `channel: "MOBILE"`.
- Textos en español neutro; colores solo desde `Color.kt`. Cobertura ≥ 70 %. Pruebas: `.\gradlew.bat testRemoteDebugUnitTest`.

## Review Focus

1. Respuesta de contingencia (`fallback = true`, sin candidatos) → mensaje del servidor y botones "Buscar por código" y "Buscar por vehículo" que cierran el modal y llevan a cada búsqueda (Task 3 `fallback_showsSearchShortcuts`).
2. Texto vacío o de más de 1000 caracteres → validación local, sin llamada (Task 3 `invalidText_blocksRequest`).
3. Elegir un candidato distinto después de haber confirmado otro → `CONFLICT`; se muestra el mensaje del servidor y se mantiene la elección anterior (Task 3 `confirmDifferentCandidate_conflict_keepsPrevious`).
4. Token vencido al preguntar → se pregunta como visitante en lugar de fallar (Task 2 `ask_fallsBackToVisitorWhenSessionExpired`).
5. Sin conexión → el asistente de texto se pausa con el aviso `IA-001` existente (Task 3, prueba existente `openAssistant_offline_showsPausedToast` ampliada a `TEXT`).

---

### Task 1: `KarsysAssistantApi` y modelo alineado

**Files:**
- Create: `app/src/main/kotlin/com/example/promo70/data/remote/assistant/KarsysAssistantModels.kt`
- Create: `app/src/main/kotlin/com/example/promo70/data/remote/assistant/KarsysAssistantApi.kt`
- Modify: `app/src/main/kotlin/com/example/promo70/model/AssistantModels.kt`
- Modify: `app/src/main/kotlin/com/example/promo70/data/repository/KarsysSyntheticCatalog.kt` (respuestas de voz y foto con los campos nuevos)
- Modify: `app/src/main/kotlin/com/example/promo70/data/remote/catalog/PublicProductMapper.kt` (mapeo de `PublicProductSummaryDto`)
- Test: `app/src/test/kotlin/com/example/promo70/data/remote/assistant/KarsysAssistantApiTest.kt`

**Interfaces:**
- Produces:
  - En `model/AssistantModels.kt`:
    - `AssistantInputMode { TEXT, VOICE, PHOTO }`.
    - `AssistantResponseStatus { ANSWER, CLARIFY, ABSTAIN }` con KDoc corregido: `CLARIFY` = el asistente pregunta antes de proponer piezas; la banda 0,50–0,70 es `lowConfidence`.
    - `AssistantCandidate` agrega `sources: List<String> = emptyList()` y `isSuggestion: Boolean = true`; se elimina `requiresPreventiveWarning` (el aviso depende de `AssistantQueryResponse.lowConfidence`).
    - `AssistantQueryResponse` agrega `queryId: String? = null`, `message: String? = null`, `clarification: String? = null`, `lowConfidence: Boolean = false`, `fallback: Boolean = false`, `fallbackOperations: List<String> = emptyList()`, `candidateParts: List<PartItem> = emptyList()` (una pieza por candidato, mismo orden, con `id == candidate.partId`); `question` pasa a `clarification`.
  - En `data/remote/assistant`:
    - DTOs `AssistantAnswerDto`, `AssistantCandidateDto(confidence: Double, suggestion: Boolean, product: PublicProductSummaryDto, sources: List<AssistantSourceDto>)`, `AssistantSourceDto(title, version, page: Double? = null, section: String? = null)`, `AssistantConfirmationDto(queryId, productId, confirmed)`.
    - `class KarsysAssistantApi(private val client: KarsysGraphQlClient = KarsysGraphQlClient())`:
      - `suspend fun ask(baseUrl: String, text: String, carId: String?, vehicleText: String?, accessToken: String?): AssistantAnswerDto`
      - `suspend fun confirm(baseUrl: String, queryId: String, productPublicId: String, accessToken: String?): AssistantConfirmationDto`
    - `fun AssistantAnswerDto.toResponse(mode: AssistantInputMode): AssistantQueryResponse` — fuente con formato `"<title> v<version>"` y, si hay página, `" · p. <page>"` (página sin decimales si es entera).
    - En `data/remote/catalog/PublicProductMapper.kt` (fase 3): `fun PublicProductSummaryDto.toPartItem(): PartItem` — mismo criterio que `PublicProductDto.toPartItem()` con los campos disponibles (sin categoría: `PartCategory.ALL`; `technicalSource` = primera fuente del candidato si se pasa, si no `"Sugerencia del asistente"`). Firma: `fun PublicProductSummaryDto.toPartItem(technicalSource: String? = null): PartItem`.

- [ ] **Step 1: Write the failing tests** (MockWebServer, con la respuesta de contingencia real de Bruno):
  - `ask_sendsMobileChannelAndOptionalVehicle`: con `carId = "13"` → `input == {"text":"…","channel":"MOBILE","carId":"13"}`; sin vehículo no viajan `carId` ni `vehicleText`.
  - `ask_parsesFallback`: `fallback:true`, `fallbackOperations:["searchByCode","searchByVehicle"]`, `candidates:[]`, `status:"ABSTAIN"` → `toResponse` con `fallback == true` y sin candidatos.
  - `ask_parsesCandidatesWithSources`: un candidato con `confidence: 0.62`, `lowConfidence: true` y una fuente con página → `candidates[0].sources == listOf("Manual Toyota v3 · p. 12")`, `lowConfidence == true`, `candidateParts[0].id == candidates[0].partId`.
  - `confirm_sendsIds`.
- [ ] **Step 2: Run** `.\gradlew.bat testRemoteDebugUnitTest --tests "*KarsysAssistantApiTest*"` → FAIL.
- [ ] **Step 3: Implement** y adaptar `KarsysSyntheticCatalog.buildVoiceAssistantResponse`/`buildPhotoAssistantResponse` a los campos nuevos (sus candidatos con confianza entre 0,50 y 0,70 pasan a `lowConfidence = true`).
- [ ] **Step 4: Run** `.\gradlew.bat testRemoteDebugUnitTest` → PASS (ajustar pruebas existentes que usaban `requiresPreventiveWarning` o `question`).
- [ ] **Step 5: Commit** `git commit -m "feat(asistente): cliente askAssistant y modelo alineado al backend"`

---

### Task 2: Repositorio del asistente

**Files:**
- Modify: `app/src/main/kotlin/com/example/promo70/data/repository/KarsysClientRepository.kt`
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/KarsysClientScreen.kt` (inyectar `KarsysAssistantApi`)
- Test: `app/src/test/kotlin/com/example/promo70/data/repository/KarsysClientRepositoryAssistantTest.kt`

**Interfaces:**
- Consumes: Task 1, `SessionTokenProvider.currentAccessToken` (fase 1).
- Produces:
  - `suspend fun askAssistant(text: String, carId: String?, vehicleText: String?): Result<AssistantQueryResponse>` — usa el token si hay sesión; si el refresco falla, pregunta sin token.
  - `suspend fun confirmAssistantCandidate(queryId: String, productPublicId: String): Result<Unit>` — mismo manejo de token (el backend exige el token del dueño si la pregunta se hizo con sesión).
  - `queryAssistant(mode)` sigue existiendo solo para `VOICE` y `PHOTO`.

- [ ] **Step 1: Write the failing tests**: `ask_withSession_sendsBearer`, `ask_fallsBackToVisitorWhenSessionExpired`, `confirm_conflict_returnsFailureWithServerMessage`.
- [ ] **Step 2: Run** `.\gradlew.bat testRemoteDebugUnitTest --tests "*KarsysClientRepositoryAssistantTest*"` → FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** → PASS.
- [ ] **Step 5: Commit** `git commit -m "feat(asistente): repositorio con token opcional"`

---

### Task 3: ViewModel y modal del asistente con texto

**Files:**
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/KarsysClientUiState.kt`
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/KarsysClientViewModel.kt`
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/components/KarsysModals.kt` (modal `Assistant`)
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/components/CatalogComponents.kt` (tercer acceso "Describir" junto a voz y foto)
- Test: `app/src/test/kotlin/com/example/promo70/ui/karsys/KarsysClientViewModelTest.kt`

**Interfaces:**
- Consumes: Task 2; detalle de producto y `toPartItem` (fase 3).
- Produces:
  - `KarsysActiveModal.Assistant` agrega `draftText: String = ""`, `validationError: String? = null`, `confirmedProductId: String? = null`.
  - `KarsysClientUiState.assistantParts: List<PartItem> = emptyList()`; `findPartById` también busca allí.
  - Eventos: `updateAssistantText(text: String)`, `submitAssistantText()`, `answerAssistantClarification(text: String)` (nueva consulta con el texto original + la respuesta), `chooseAssistantCandidate(candidate: AssistantCandidate)`, `goToSearchFromAssistant(operation: String)`.
  - Reglas:
    - `submitAssistantText`: texto recortado vacío → `validationError = "Describe el repuesto que buscas."`; más de 1000 caracteres → `"Máximo 1000 caracteres."`; en ambos casos no hay llamada.
    - Vehículo: si hay filtro activo con `carId`, se envía `carId`; si no, y hay filtro, se envía `vehicleText = filter.fullReferenceLabel`.
    - `chooseAssistantCandidate` (solo para respuestas remotas con `queryId`): llama `confirmAssistantCandidate`; si va bien, guarda `confirmedProductId`, agrega la pieza correspondiente de `response.candidateParts` a `assistantParts` y abre `PartDetail(partId)`, donde el cliente puede agregar al carrito o cotizar. Si falla, toast con el mensaje del servidor y `confirmedProductId` no cambia.
    - Respuestas sintéticas de voz/foto (sin `queryId`) mantienen el comportamiento actual de `addAssistantCandidateToCart`.
    - `goToSearchFromAssistant("searchByCode")` cierra el modal y enfoca la barra de búsqueda (`searchQuery` vacío y pestaña Catálogo); `"searchByVehicle"` abre `VehiclePicker`.
  - UI del modal en `TEXT`: campo multilínea con contador `n/1000`, botón "Consultar"; resultados:
    - `fallback` → `message` y dos botones con los textos "Buscar por código" y "Buscar por vehículo".
    - `CLARIFY` → `clarification` y un campo para responder.
    - `ABSTAIN` → `message` sin piezas.
    - `ANSWER` → candidatos con la etiqueta "Sugerencia", porcentaje de confianza y fuentes; si `lowConfidence`, aviso "Confianza baja: verifica la compatibilidad antes de comprar." en `KarsysBurgundy`.

- [ ] **Step 1: Write the failing tests** (repositorio falso):
  - `fallback_showsSearchShortcuts`: respuesta con `fallback = true` → `modal.response.fallback == true`; `goToSearchFromAssistant("searchByVehicle")` deja `activeModal == VehiclePicker`.
  - `invalidText_blocksRequest`: texto vacío y texto de 1001 caracteres → `validationError` con los mensajes fijados y 0 llamadas al repo.
  - `submit_sendsCarIdFromActiveFilter`.
  - `chooseCandidate_confirmsThenOpensDetail`: tras confirmar → `activeModal == PartDetail(candidateId)` y `findPartById(candidateId) != null`.
  - `confirmDifferentCandidate_conflict_keepsPrevious`.
  - `openAssistant_offline_showsPausedToast` para `TEXT`.
- [ ] **Step 2: Run** `.\gradlew.bat testRemoteDebugUnitTest --tests "*KarsysClientViewModelTest*"` → FAIL.
- [ ] **Step 3: Implement** estado, eventos y UI.
- [ ] **Step 4: Run** `.\gradlew.bat testRemoteDebugUnitTest` → PASS; `.\gradlew.bat assembleRemoteDebug` → BUILD SUCCESSFUL.
- [ ] **Step 5: Commit** `git commit -m "feat(ui): asistente por texto con contingencia y confirmacion de candidato"`

---

### Task 4: Verificación contra Dev

- [ ] **Step 1:** Como invitado, escribir "pastillas de freno delanteras para Corolla 2008 1.8" → mensaje de contingencia y los dos botones; cada botón lleva a su búsqueda.
- [ ] **Step 2:** Con sesión iniciada, repetir → misma respuesta, y la consulta queda asociada al usuario (verificable por el backend en `assistantQueries`).
- [ ] **Step 3:** Cuando el equipo de IA entregue su gateway, repetir con una consulta que devuelva candidatos y comprobar confirmación, aviso de confianza baja y fuentes.
