# Fase 3 — Búsqueda y precios · Plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Que la búsqueda por vehículo, la tasa y los precios usen solo operaciones públicas (`vehicleBrands`, `vehicleModels`, `vehicleYears`, `searchByVehicle`, `searchByCode`, `currentRate`, `productPrice`), que "Mis Vehículos" quede solo en el dispositivo, y que el catálogo de inicio quede listo para las queries públicas pedidas al backend.

**Architecture:** Un `KarsysCatalogApi` reúne las queries públicas de búsqueda y precio (se mueven allí `searchByCode` y `searchByVehicle`). El selector de vehículo pasa de una lista precargada (`carBrands`/`carModels`/`cars`) a una cascada perezosa marca → modelo → año, y la motorización llega por `VariantRequired`. El catálogo público y las categorías quedan detrás de la bandera `FEATURE_PUBLIC_CATALOG` hasta que el backend publique las queries.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), kotlinx.serialization, OkHttp + MockWebServer, kotlinx-coroutines-test, Preferences DataStore, `BigDecimal`.

**Spec:** `docs/superpowers/specs/2026-12-22-integracion-api-dev-design.md` (secciones 6, 8 · Fase 3 y "Sin conexión")

**Depende de:** Fase 1 (`SessionTokenProvider`), Fase 2 (perfil; `ensurePartnerId` ya no crea partners).

## Global Constraints

- RN-19 / RN-24: solo campos de `PublicProduct` / `PublicPrice`; nunca costo, cantidades ni ubicaciones.
- RN-04 / RN-05: USD es la moneda base; VES = USD × tasa con `BigDecimal`, 2 decimales, `HALF_UP`. Sin tasa no se muestran montos en VES ni se inventa una.
- Código en inglés; textos en español neutro; KDoc en español. Colores solo desde `Color.kt`.
- Cobertura ≥ 70 %. Pruebas: `.\gradlew.bat testRemoteDebugUnitTest`.

## Review Focus

1. `currentRate` responde `null` (no hay tasa registrada) → la app muestra solo USD; nunca la tasa base sintética (Task 1 `currentRate_nullWhenNoRate`, Task 4 `nullRate_hidesVesAmounts`).
2. Modelo/año con varias motorizaciones → aparece la elección de motorización y, al elegir, la búsqueda se repite con `carId` (Task 4 `vehicleSearch_variantRequired_thenRetriesWithCarId`).
3. Producto con `quoteRequired: true` en `productPrice` → se muestra `quoteMessage` y no se puede agregar al carrito (Task 4 `productPrice_quoteRequired_showsMessage`).
4. Token vencido durante `productPrice` → se refresca una vez; si el refresco falla se cae a precio de visitante (sin token), no a un error (Task 3 `productPrice_fallsBackToVisitorWhenSessionExpired`).
5. Vehículos guardados antes de esta fase con `backendId` → siguen apareciendo y se pueden borrar localmente (Task 3 `savedVehicles_legacyBackendIdStillListed`).

---

### Task 1: `KarsysCatalogApi`

**Files:**
- Create: `app/src/main/kotlin/com/example/promo70/data/remote/catalog/KarsysCatalogModels.kt`
- Create: `app/src/main/kotlin/com/example/promo70/data/remote/catalog/KarsysCatalogApi.kt`
- Modify: `app/src/main/kotlin/com/example/promo70/data/remote/KarsysRemoteDataSource.kt` (mover `searchByCode`, `searchByVehicle` y sus queries a `KarsysCatalogApi`; quitar `fetchActiveBcvRate`, `fetchVehicleSpecs`, `RATES_AND_CURRENCIES_QUERY`, `VEHICLE_CATALOG_QUERY`)
- Modify: `app/src/main/kotlin/com/example/promo70/data/remote/KarsysBackendModels.kt` (quitar `CurrencyDto`, `RateDto`, `RatesAndCurrenciesData`, `VehicleCatalogQueryData`, `CarModelSummaryDto`; `BcvRateContext` se reemplaza por `CurrentRateDto`)
- Test: `app/src/test/kotlin/com/example/promo70/data/remote/catalog/KarsysCatalogApiTest.kt`

**Interfaces:**
- Produces (paquete `com.example.promo70.data.remote.catalog`):
  - `@Serializable data class CurrentRateDto(val rateValue: ScalarString, val effectiveDate: String)`
  - `@Serializable data class ProductPriceDto(val usd: ScalarString? = null, val ves: ScalarString? = null, val rateValue: ScalarString? = null, val rateDate: String? = null, val quoteRequired: Boolean = false, val quoteMessage: String? = null)`
  - `class KarsysCatalogApi(private val client: KarsysGraphQlClient = KarsysGraphQlClient())`:
    - `suspend fun vehicleBrands(baseUrl: String): List<VehicleOptionDto>`
    - `suspend fun vehicleModels(baseUrl: String, brandId: String): List<VehicleOptionDto>`
    - `suspend fun vehicleYears(baseUrl: String, modelId: String): List<Int>`
    - `suspend fun currentRate(baseUrl: String): CurrentRateDto?`
    - `suspend fun productPrice(baseUrl: String, productPublicId: String, quantity: Int, accessToken: String?): ProductPriceDto`
    - `suspend fun searchByCode(baseUrl: String, code: String): ProductSearchResultDto`
    - `suspend fun searchByVehicle(baseUrl: String, input: VehicleSearchRequest): RemoteVehicleSearchOutcome`
  - `data class VehicleSearchRequest(val brandId: String, val modelId: String, val year: Int, val carId: String? = null, val categoryId: String? = null, val determinantValue: String? = null)`
  - `VehicleOptionDto`, `ProductSearchResultDto`, `PublicProductDto`, `PublicProductSummaryDto`, `PublicCompatibilityDto`, `SearchMessageDto`, `VariantOptionDto` y `RemoteVehicleSearchOutcome` se mueven a este paquete sin cambios de forma. `PublicPriceDto` agrega `rateValue` y `quoteMessage`.
  - `mapPublicProductToPartItem` pasa a `app/src/main/kotlin/com/example/promo70/data/remote/catalog/PublicProductMapper.kt` como función de nivel superior `fun PublicProductDto.toPartItem(brandHint: String = "", modelHint: String = "", yearHint: Int? = null, existingPart: PartItem? = null): PartItem`, con el mismo comportamiento.

- [ ] **Step 1: Write the failing tests** (MockWebServer):
  - `vehicleModels_sendsBrandIdAsString`: variables `{"brandId":"3"}`.
  - `vehicleYears_returnsNewestFirst`: `[2027,2026,2000]` se devuelve en ese orden.
  - `currentRate_parsesDecimalString` (`"rateValue":"947.402800"`) y `currentRate_nullWhenNoRate`.
  - `productPrice_withToken_sendsBearer` y `productPrice_withoutToken_omitsAuthorization`; `quantity` viaja como número.
  - `searchByVehicle_mapsVariantRequired` y `searchByVehicle_mapsProducts` (mover desde `KarsysRemoteDataSourceTest`).
- [ ] **Step 2: Run** `.\gradlew.bat testRemoteDebugUnitTest --tests "*KarsysCatalogApiTest*"` → FAIL.
- [ ] **Step 3: Implement**, moviendo código y pruebas existentes; ajustar los imports en el repositorio y el ViewModel (`triggerRemoteVehicleSearch` deja de instanciar `KarsysRemoteDataSource()` y usa `toPartItem`).
- [ ] **Step 4: Run** `.\gradlew.bat testRemoteDebugUnitTest` → PASS.
- [ ] **Step 5: Commit** `git commit -m "feat(catalogo): cliente publico de vehiculos, tasa y precios"`

---

### Task 2: Bandera y contrato del catálogo público

**Files:**
- Modify: `app/build.gradle.kts` (`buildConfigField("boolean", "FEATURE_PUBLIC_CATALOG", resolveLocalConfig("KARSYS_FEATURE_PUBLIC_CATALOG", "false"))` en `defaultConfig`)
- Modify: `.env.example` (documentar `KARSYS_FEATURE_PUBLIC_CATALOG=false`)
- Create: `app/src/main/kotlin/com/example/promo70/data/remote/catalog/PublicCatalogSource.kt`
- Test: `app/src/test/kotlin/com/example/promo70/data/remote/catalog/PublicCatalogSourceTest.kt`

**Interfaces:**
- Produces:
  - `@Serializable data class PublicCategoryDto(val id: ScalarString, val name: String, val slug: String, val parentId: ScalarString? = null, val determinantVariableName: String? = null)` (reemplaza `ProductCategoryDto`).
  - `class FeatureUnavailableException(message: String = "Disponible próximamente") : Exception(message)`.
  - `class PublicCatalogSource(private val client: KarsysGraphQlClient = KarsysGraphQlClient(), private val enabled: Boolean = BuildConfig.FEATURE_PUBLIC_CATALOG)`:
    - `suspend fun categories(baseUrl: String): List<PublicCategoryDto>`
    - `suspend fun products(baseUrl: String, categoryId: String? = null, search: String? = null, skip: Int = 0, take: Int = 100): List<PublicProductDto>`
    - Con `enabled == false` ambas lanzan `FeatureUnavailableException` sin tocar la red.
  - Contrato **propuesto** al backend (sección 6 de la spec), en constantes del archivo con un KDoc que diga que es provisional: `publicCategories { id name slug parentId determinantVariableName }` y `publicProducts(categoryId: BigInt, search: String, skip: Int, take: Int) { …campos de PublicProduct… }`. Si el backend entrega otros nombres, solo cambian estas constantes.
- Se borra `fetchCatalogProducts`, `fetchProductCategories`, `mapProductDtoToPartItem`, `PRODUCTS_QUERY`, `PRODUCT_CATEGORIES_QUERY` y los DTOs de `Product` del CRUD.

- [ ] **Step 1: Write the failing tests**: `disabled_throwsWithoutNetwork` (el servidor recibe 0 peticiones), `enabled_parsesCategories`, `enabled_productsSendsFilters`.
- [ ] **Step 2: Run** `.\gradlew.bat testRemoteDebugUnitTest --tests "*PublicCatalogSourceTest*"` → FAIL.
- [ ] **Step 3: Implement** y borrar el código del CRUD de productos con sus pruebas.
- [ ] **Step 4: Run** `.\gradlew.bat testRemoteDebugUnitTest` → PASS.
- [ ] **Step 5: Commit** `git commit -m "feat(catalogo): catalogo publico detras de bandera"`

---

### Task 3: Repositorio — bootstrap público, precio del cliente y vehículos locales

**Files:**
- Modify: `app/src/main/kotlin/com/example/promo70/data/repository/KarsysClientRepository.kt`
- Modify: `app/src/main/kotlin/com/example/promo70/data/remote/KarsysRemoteDataSource.kt` (quitar `fetchClientCars`, `createClientCar`, `deactivateClientCar` y sus queries; si el archivo queda vacío, borrarlo)
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/KarsysClientScreen.kt` (inyectar `KarsysCatalogApi` y `PublicCatalogSource`)
- Test: `app/src/test/kotlin/com/example/promo70/data/repository/KarsysClientRepositoryCatalogTest.kt`

**Interfaces:**
- Consumes: Tasks 1–2, `SessionTokenProvider` (fase 1).
- Produces:
  - `data class RateSnapshot(val rateValue: String, val effectiveDate: String, val fetchedAtEpochMillis: Long, val fromCache: Boolean)` en `model/AuthOutcomes.kt`.
  - `BackendBootstrapData(val parts: List<PartItem>, val categories: List<PublicCategoryDto>, val vehicleBrands: List<VehicleOptionDto>, val rate: RateSnapshot?, val catalogAvailable: Boolean)`.
  - `KarsysClientRepository`:
    - `suspend fun fetchRemoteBootstrap(): Result<BackendBootstrapData>` — `currentRate` + `vehicleBrands` siempre; catálogo y categorías vía `PublicCatalogSource`; `FeatureUnavailableException` o cualquier `KarsysGraphQlException` del catálogo (por ejemplo, la query aún no existe en el esquema) → `parts = emptyList()`, `categories = emptyList()`, `catalogAvailable = false`, sin hacer fallar el bootstrap.
    - `suspend fun fetchVehicleModels(brandId: String): Result<List<VehicleOptionDto>>`
    - `suspend fun fetchVehicleYears(modelId: String): Result<List<Int>>`
    - `suspend fun fetchProductPrice(productPublicId: String, quantity: Int): Result<ProductPriceDto>` — usa `tokenProvider.currentAccessToken()`; si el refresco falla (sesión vencida) reintenta sin token.
    - `searchRemoteByVehicle(request: VehicleSearchRequest): Result<RemoteVehicleSearchOutcome>` y `searchRemoteByCode(code: String): Result<List<PartItem>>` sin token (son públicas).
    - Se **eliminan** `getVehicleCatalog`, `createRemoteVehicle`, `deleteRemoteVehicle` y `searchRemoteCatalog`.
  - Tasa en caché: clave `karsys_current_rate` en el Preferences DataStore (`RateSnapshot` en JSON). Sin red, `fetchRemoteBootstrap` falla pero `cachedRate(): RateSnapshot?` devuelve la caché con `fromCache = true`.
  - "Mis Vehículos": `loadRemoteWorkspace` deja de pedir `clientCars`; los vehículos viven en `PersistedCustomerWorkspace.vehicles`. `SavedVehicle.backendId` se conserva para no romper datos guardados, pero no se usa.

- [ ] **Step 1: Write the failing tests**:
  - `bootstrap_catalogDisabled_returnsRateAndBrandsOnly`: `catalogAvailable == false`, `vehicleBrands` no vacío, `rate.rateValue == "947.402800"`.
  - `bootstrap_offline_usesCachedRate`.
  - `productPrice_withSession_sendsBearer`.
  - `productPrice_fallsBackToVisitorWhenSessionExpired`: el refresh responde `REUSED` → segunda petición `ProductPrice` sin `Authorization`, y el resultado es exitoso.
  - `noForbiddenCrudCalls`: en bootstrap + login, ninguna petición contiene `products(`, `productCategories(`, `carBrands(`, `cars(`, `clientCars(`, `rates(` ni `currencies(`.
  - `savedVehicles_legacyBackendIdStillListed`.
- [ ] **Step 2: Run** `.\gradlew.bat testRemoteDebugUnitTest --tests "*KarsysClientRepositoryCatalogTest*"` → FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** `.\gradlew.bat testRemoteDebugUnitTest` → PASS.
- [ ] **Step 5: Commit** `git commit -m "feat(catalogo): bootstrap publico, precio del cliente y vehiculos locales"`

---

### Task 4: ViewModel y UI — selector en cascada, tasa y precio en el detalle

**Files:**
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/KarsysClientUiState.kt`
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/KarsysClientViewModel.kt`
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/components/KarsysModals.kt` (`VehiclePicker`, `AddVehicle`, `PartDetail`)
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/components/CatalogComponents.kt` (aviso de catálogo y montos VES)
- Modify: `app/src/main/kotlin/com/example/promo70/ui/karsys/components/KarsysTopBars.kt` (tasa con fecha)
- Test: `app/src/test/kotlin/com/example/promo70/ui/karsys/KarsysClientViewModelTest.kt`

**Interfaces:**
- Consumes: Task 3.
- Produces:
  - `data class VehicleSelectorState(val brands: List<VehicleOptionDto> = emptyList(), val models: List<VehicleOptionDto> = emptyList(), val years: List<Int> = emptyList(), val selectedBrand: VehicleOptionDto? = null, val selectedModel: VehicleOptionDto? = null, val selectedYear: Int? = null, val isLoading: Boolean = false)`.
  - `data class PartPriceState(val partId: String, val quantity: Int = 1, val price: ProductPriceDto? = null, val isLoading: Boolean = false, val errorMessage: String? = null)`.
  - Estado: `vehicleSelector: VehicleSelectorState`, `partPrice: PartPriceState? = null`, `currentBcvRate: String?` (pasa a nulable; `null` = sin tasa), `rateEffectiveDateLabel: String? = null`, `rateFromCache: Boolean = false`, `catalogAvailable: Boolean = true`.
  - Eventos: `selectVehicleBrand(brand: VehicleOptionDto)`, `selectVehicleModel(model: VehicleOptionDto)`, `selectVehicleYear(year: Int)`, `applySelectedVehicle()`, `updatePartPriceQuantity(delta: Int)`. `openPartDetailModal(partId)` dispara `fetchProductPrice(publicId, 1)`.
  - `applySelectedVehicle()` construye `ActiveVehicleFilter(source = QUICK, brand, model, year, brandId, modelId)` y llama `triggerRemoteVehicleSearch`; la motorización llega por `pendingVariantPrompt` (ya existe) y `resolveVehicleSearchVariantPrompt` guarda `carId` y la etiqueta. `findVehicleSpecInState` y los usos de `vehicleCatalog` en vivo se eliminan; `vehicleCatalog` sintético queda solo para el modo sin repositorio remoto.
  - Guardar un vehículo (`saveNewVehicle`, `saveActiveQuickFilterToVehicles`) usa el filtro activo (incluido `carId` resuelto) y lo guarda solo en el workspace local.
  - Montos: `formattedTotalCartVes` y los precios VES devuelven `null` si `currentBcvRate == null`, y la UI oculta esa línea. El encabezado muestra "Tasa BCV <valor> · <dd/MM/yyyy>" y, si `rateFromCache`, "(sin conexión)".
  - Con `catalogAvailable == false` y sin búsqueda activa, el catálogo muestra "Catálogo disponible próximamente. Busca por código o por vehículo." en lugar de la lista.

- [ ] **Step 1: Write the failing tests** (repositorio falso):
  - `vehicleSelector_cascadesBrandModelYear`: elegir marca carga modelos; elegir modelo carga años; cambiar de marca limpia modelo y año.
  - `vehicleSearch_variantRequired_thenRetriesWithCarId`: primera búsqueda responde `VariantRequired(field = "carId")`, `resolveVehicleSearchVariantPrompt(option("13","1.8L …"))` → segunda búsqueda con `carId == "13"` y el filtro queda con `variantValue == "1.8L …"`.
  - `nullRate_hidesVesAmounts`: bootstrap con `rate = null` → `formattedTotalCartVes == null`.
  - `productPrice_quoteRequired_showsMessage`: `partPrice.price.quoteRequired == true` y `addPartToCart` no agrega.
  - `catalogUnavailable_setsFlag`.
  - `saveVehicle_staysLocal`: el repo falso registra 0 llamadas remotas y `savedVehicles` crece en 1.
  - Ajustar las pruebas existentes que dependían de `VehicleModelSpec`/`carVariants` para el modo remoto.
- [ ] **Step 2: Run** `.\gradlew.bat testRemoteDebugUnitTest --tests "*KarsysClientViewModelTest*"` → FAIL.
- [ ] **Step 3: Implement** estado, eventos y UI.
- [ ] **Step 4: Run** `.\gradlew.bat testRemoteDebugUnitTest` → PASS; `.\gradlew.bat assembleRemoteDebug` → BUILD SUCCESSFUL.
- [ ] **Step 5: Commit** `git commit -m "feat(ui): selector de vehiculo en cascada, tasa vigente y precio del cliente"`

---

### Task 5: Verificación contra Dev

- [ ] **Step 1:** Como invitado: elegir marca → modelo → año de un vehículo con varias motorizaciones (por ejemplo, el `carId: 13` de Bruno) → aparece la elección de motorización y luego resultados con su nivel de compatibilidad.
- [ ] **Step 2:** Buscar `04465-02220` por código → resultados; buscar `NO-EXISTE-0000` → "La búsqueda finalizó con cero coincidencias…".
- [ ] **Step 3:** Abrir el detalle de un producto como invitado y como cliente con lista de precios → el precio puede diferir y ambos muestran USD y VES con la tasa del día.
- [ ] **Step 4:** Con `KARSYS_FEATURE_PUBLIC_CATALOG=true` y el backend aún sin las queries → la app no se cae: muestra el aviso y anota el error en el log. Volver a `false`.
