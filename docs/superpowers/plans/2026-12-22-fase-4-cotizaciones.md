# Fase 4 — Cotizaciones · Plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Que el cliente solicite una cotización desde el detalle de un producto, vea "Mis cotizaciones" con sus líneas, la convierta en pedido confirmado y la recotice si venció.

**Architecture:** Un `KarsysQuotesApi` con `requestQuote`, `myQuotes`, `quote`, `convertQuoteToOrder` y `requote`. Un modelo de dominio `Quote` desacopla la UI del `Sale` del backend. La lista y el detalle viven en modales nuevos abiertos desde el perfil, sin tocar la pestaña Pedidos ni el carrito. Todo queda detrás de `FEATURE_QUOTES` hasta que el backend acepte el UUID público en `QuoteLineInput`.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), kotlinx.serialization, OkHttp + MockWebServer, kotlinx-coroutines-test, Preferences DataStore, `BigDecimal`, `UuidV7Generator`.

**Spec:** `docs/superpowers/specs/2026-12-22-integracion-api-dev-design.md` (secciones 5, 6, 8 · Fase 4 y "Sin conexión")

**Depende de:** Fase 1 (`SessionTokenProvider.withAccessToken`, `KarsysGraphQlException.requote`), Fase 3 (`PartPriceState` en el detalle de producto).

## Global Constraints

- El cliente nunca envía precios: `RequestQuoteInput` solo lleva `publicId`, `channel: "MOBILE"` y `lines { productId, qty }`.
- `publicId` es un UUIDv7 generado al armar la cotización y reutilizado en cada reintento de red (idempotencia).
- RN-19: en las líneas solo se piden `product { publicId name oemCode }`; nunca `costUsd` ni otros campos internos.
- RN-05: los montos VES de una cotización son los congelados por el backend (`totalVes`, `unitPriceVes`, `exchangeRateVes`); la app no los recalcula.
- Textos en español neutro; colores solo desde `Color.kt`. Cobertura ≥ 70 %. Pruebas: `.\gradlew.bat testRemoteDebugUnitTest`.

## Review Focus

1. Doble toque en "Solicitar cotización" o reintento tras timeout → una sola cotización (mismo `publicId`) (Task 3 `requestQuote_retryReusesPublicId`).
2. Convertir una cotización vencida → `CONFLICT` con `requote: true` → la app ofrece "Recotizar a precios de hoy", no un error genérico (Task 4 `convertExpired_offersRequote`).
3. Cotización que vence mientras la lista está abierta → al convertir se maneja igual que el punto 2 (cubierto por la misma prueba; el backend decide la vigencia).
4. Sin conexión → la lista muestra la caché con "Actualizado: <fecha>" y los botones de escritura quedan deshabilitados (Task 4 `offline_disablesQuoteActions`).
5. Backend todavía sin soporte de UUID (bandera apagada) → el botón muestra "Disponible próximamente" y no se envía nada (Task 4 `quotesDisabled_showsComingSoon`).

---

### Task 1: Modelo de dominio y `KarsysQuotesApi`

**Files:**
- Create: `app/src/main/kotlin/com/example/promo70/model/QuoteModels.kt`
- Create: `app/src/main/kotlin/com/example/promo70/data/remote/quotes/KarsysQuotesModels.kt`
- Create: `app/src/main/kotlin/com/example/promo70/data/remote/quotes/KarsysQuotesApi.kt`
- Test: `app/src/test/kotlin/com/example/promo70/data/remote/quotes/KarsysQuotesApiTest.kt`

**Interfaces:**
- Produces:
  - En `model/QuoteModels.kt`:
    - `@Serializable enum class QuoteStatus(val displayLabel: String) { ACTIVE("Vigente"), EXPIRED("Vencida"), CONFIRMED("Confirmada"), CANCELLED("Cancelada") }`
    - `@Serializable data class QuoteLine(val productPublicId: String, val name: String, val oemCode: String, val quantity: String, val unitPriceUsd: String, val unitPriceVes: String, val subtotalUsd: String, val subtotalVes: String)`
    - `@Serializable data class Quote(val publicId: String, val orderNumber: String, val status: QuoteStatus, val validUntil: String?, val confirmedAt: String?, val exchangeRateVes: String, val totalUsd: String, val totalVes: String, val lines: List<QuoteLine>)`
  - En `data/remote/quotes`:
    - `@Serializable data class SaleQuoteDto(...)` con `publicId`, `orderNumber`, `status`, `validUntil?`, `quoteExpired?`, `confirmedAt?`, `exchangeRateVes`, `totalUsd`, `totalVes`, `saleLines: List<SaleQuoteLineDto> = emptyList()`.
    - `@Serializable data class SaleQuoteLineDto(val qty: ScalarString, val unitPriceUsd: ScalarString, val unitPriceVes: ScalarString, val subtotalUsd: ScalarString, val subtotalVes: ScalarString, val product: QuoteProductRefDto)` y `QuoteProductRefDto(publicId, name, oemCode)`.
    - `fun SaleQuoteDto.toQuote(): Quote` — `status`: `QUOTATION` + `quoteExpired == true` → `EXPIRED`; `QUOTATION` → `ACTIVE`; `CONFIRMED` → `CONFIRMED`; `CANCELLED` → `CANCELLED`.
    - `data class QuoteLineRequest(val productPublicId: String, val quantity: Int)`.
    - `class KarsysQuotesApi(private val client: KarsysGraphQlClient = KarsysGraphQlClient())`:
      - `suspend fun requestQuote(baseUrl: String, accessToken: String, publicId: String, lines: List<QuoteLineRequest>): Quote`
      - `suspend fun myQuotes(baseUrl: String, accessToken: String, take: Int = 50): List<Quote>`
      - `suspend fun quote(baseUrl: String, accessToken: String, publicId: String): Quote`
      - `suspend fun convert(baseUrl: String, accessToken: String, publicId: String): Quote`
      - `suspend fun requote(baseUrl: String, accessToken: String, publicId: String, newPublicId: String): Quote`
  - `requestQuote` envía `lines[].productId = productPublicId` (contrato pedido al backend) y `qty` como texto (`"2"`).

- [ ] **Step 1: Write the failing tests** (MockWebServer):
  - `requestQuote_sendsMobileChannelAndPublicIds`: variables `input.channel == "MOBILE"`, `input.publicId == "<uuid>"`, `input.lines[0] == {"productId":"<uuid-producto>","qty":"2"}`; el cuerpo enviado no contiene `unitPrice`.
  - `toQuote_mapsStatuses`: los cuatro casos de estado.
  - `myQuotes_parsesLinesWithoutCost`: la query enviada no contiene `costUsd`.
  - `convert_conflictCarriesRequote`: respuesta `CONFLICT` con `details.requote: true` → `KarsysGraphQlException.requote == true`.
  - `requote_sendsBothIds`.
- [ ] **Step 2: Run** `.\gradlew.bat testRemoteDebugUnitTest --tests "*KarsysQuotesApiTest*"` → FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** → PASS.
- [ ] **Step 5: Commit** `git commit -m "feat(cotizaciones): modelo y cliente GraphQL de cotizaciones"`

---

### Task 2: Bandera `FEATURE_QUOTES`

**Files:**
- Modify: `app/build.gradle.kts` (`buildConfigField("boolean", "FEATURE_QUOTES", resolveLocalConfig("KARSYS_FEATURE_QUOTES", "false"))`)
- Modify: `.env.example` (`KARSYS_FEATURE_QUOTES=false`)

- [ ] **Step 1:** Agregar el campo y documentarlo.
- [ ] **Step 2: Run** `.\gradlew.bat assembleRemoteDebug` → BUILD SUCCESSFUL y `BuildConfig.FEATURE_QUOTES` existe.
- [ ] **Step 3: Commit** `git commit -m "chore: bandera FEATURE_QUOTES"`

---

### Task 3: Repositorio de cotizaciones con caché

**Files:**
- Modify: `app/src/main/kotlin/com/example/promo70/data/repository/KarsysClientRepository.kt`
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/KarsysClientScreen.kt` (inyectar `KarsysQuotesApi`)
- Test: `app/src/test/kotlin/com/example/promo70/data/repository/KarsysClientRepositoryQuotesTest.kt`

**Interfaces:**
- Consumes: Task 1, `SessionTokenProvider.withAccessToken` (fase 1).
- Produces:
  - `data class QuotesSnapshot(val quotes: List<Quote>, val updatedAtEpochMillis: Long, val fromCache: Boolean)` en `model/QuoteModels.kt`.
  - `KarsysClientRepository`:
    - `suspend fun requestQuote(publicId: String, lines: List<QuoteLineRequest>): Result<Quote>` — el `publicId` lo pasa quien llama (el ViewModel lo genera una vez por intento de cotizar).
    - `suspend fun loadMyQuotes(): Result<QuotesSnapshot>` — guarda en caché; ante `KarsysNetworkException` devuelve la caché con `fromCache = true`.
    - `suspend fun loadQuote(publicId: String): Result<Quote>`
    - `suspend fun convertQuote(publicId: String): Result<Quote>`
    - `suspend fun requote(publicId: String): Result<Quote>` — genera `newPublicId` con `UuidV7Generator.generate()`.
  - Caché: clave `karsys_quotes_<userPublicId>` (JSON de `QuotesSnapshot`). Tras `requestQuote`, `convertQuote` o `requote` exitosos se actualiza la entrada correspondiente en la caché.

- [ ] **Step 1: Write the failing tests**:
  - `requestQuote_retryReusesPublicId`: primera llamada con timeout del servidor, segunda llamada con el mismo `publicId` → ambas peticiones llevan el mismo `input.publicId`.
  - `loadMyQuotes_offline_returnsCache`.
  - `convertQuote_updatesCachedStatus`: tras convertir, `loadMyQuotes` sin red devuelve la cotización como `CONFIRMED`.
  - `requote_generatesNewUuidV7`: `newPublicId` pasa `UuidV7Generator.isValidUuidV7`.
- [ ] **Step 2: Run** `.\gradlew.bat testRemoteDebugUnitTest --tests "*KarsysClientRepositoryQuotesTest*"` → FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** → PASS.
- [ ] **Step 5: Commit** `git commit -m "feat(cotizaciones): repositorio con cache e idempotencia"`

---

### Task 4: ViewModel y UI de cotizaciones

**Files:**
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/KarsysClientUiState.kt`
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/KarsysClientViewModel.kt` (reemplaza `requestQuoteForPart`)
- Create: `app/src/main/kotlin/com/example/promo70/ui/karsys/components/QuoteComponents.kt` (lista, tarjeta y detalle)
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/components/KarsysModals.kt` (botón en `PartDetail`, entrada en `AccountProfile`)
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/KarsysClientScreen.kt`
- Test: `app/src/test/kotlin/com/example/promo70/ui/karsys/KarsysClientViewModelTest.kt`

**Interfaces:**
- Consumes: Task 3, `PartPriceState` (fase 3).
- Produces:
  - `KarsysActiveModal.Quotes` y `KarsysActiveModal.QuoteDetail(val publicId: String)`.
  - `data class QuotesState(val quotes: List<Quote> = emptyList(), val updatedAtLabel: String? = null, val fromCache: Boolean = false, val isLoading: Boolean = false, val busyQuoteId: String? = null, val requoteOfferFor: String? = null)` y `KarsysClientUiState.quotesState: QuotesState`.
  - `KarsysClientUiState.quotesEnabled: Boolean` = `BuildConfig.FEATURE_QUOTES` (inyectable en el constructor del ViewModel como `quotesEnabled: Boolean = BuildConfig.FEATURE_QUOTES` para las pruebas).
  - Eventos: `requestQuoteForPart(partId: String)` (usa `partPrice.quantity`), `openQuotes()`, `openQuoteDetail(publicId: String)`, `convertQuote(publicId: String)`, `requoteQuote(publicId: String)`, `dismissRequoteOffer()`.
  - Reglas:
    - Invitado → abrir el modal de auth (agregar `PendingAuthAction.REQUEST_QUOTE`) y, tras iniciar sesión, continuar con la cotización.
    - El `publicId` de la cotización se genera al tocar el botón y se conserva en el estado (`pendingQuotePublicId`) hasta que la petición termine con éxito o con un error que no sea de red; un reintento tras error de red reutiliza el mismo.
    - `convertQuote` con `KarsysGraphQlException.requote == true` → `requoteOfferFor = publicId` (tarjeta "Esta cotización venció. ¿Recotizar a precios de hoy?").
    - Sin conexión: botones "Solicitar cotización", "Convertir en pedido" y "Recotizar" deshabilitados con el texto "Requiere conexión".
    - Con `quotesEnabled == false`: el botón del detalle muestra "Cotizaciones disponibles próximamente" deshabilitado y no aparece la entrada "Mis cotizaciones".
  - Textos fijos: éxito al cotizar "Cotización <orderNumber> solicitada. Vigente hasta <dd/MM/yyyy HH:mm>."; éxito al convertir "Cotización <orderNumber> confirmada como pedido.".
  - La tarjeta de la lista muestra número, estado (`displayLabel`), vigencia, total USD y total VES con la tasa congelada (`exchangeRateVes`).

- [ ] **Step 1: Write the failing tests** (repositorio falso):
  - `requestQuote_guest_opensAuthWithPendingAction`.
  - `requestQuote_usesSelectedQuantity`: con `partPrice.quantity == 3` → el repo recibe `QuoteLineRequest(publicId, 3)`.
  - `requestQuote_networkRetryReusesPublicId`.
  - `convertExpired_offersRequote`: el repo devuelve `CONFLICT` con `requote = true` → `quotesState.requoteOfferFor == publicId`; `requoteQuote(publicId)` agrega la nueva cotización al inicio de la lista.
  - `offline_disablesQuoteActions`.
  - `quotesDisabled_showsComingSoon`: con `quotesEnabled = false`, `requestQuoteForPart` no llama al repo.
- [ ] **Step 2: Run** `.\gradlew.bat testRemoteDebugUnitTest --tests "*KarsysClientViewModelTest*"` → FAIL.
- [ ] **Step 3: Implement** estado, eventos y componentes.
- [ ] **Step 4: Run** `.\gradlew.bat testRemoteDebugUnitTest` → PASS; `.\gradlew.bat assembleRemoteDebug` → BUILD SUCCESSFUL.
- [ ] **Step 5: Commit** `git commit -m "feat(ui): solicitar, ver, convertir y recotizar cotizaciones"`

---

### Task 5: Verificación contra Dev (cuando el backend confirme el UUID)

- [ ] **Step 1:** Confirmar con Bruno (`docs/bruno/Sales/01 Request quote.bru`) que `lines[].productId` acepta el UUID de `searchByCode`. Si el backend eligió otro campo (por ejemplo, `productPublicId`), ajustar solo la query de `KarsysQuotesApi.requestQuote` y su prueba.
- [ ] **Step 2:** Verificar que un cliente puede leer `saleLines { product { publicId name oemCode } }` en `myQuotes`. Si responde `FORBIDDEN`, quitar las líneas de la query, mostrar solo el encabezado y avisar al backend.
- [ ] **Step 3:** Con `KARSYS_FEATURE_QUOTES=true`: cotizar, ver la lista, convertir; y, con una cotización vencida (`expiredQuotePublicId` de Bruno), comprobar la oferta de recotizar.
