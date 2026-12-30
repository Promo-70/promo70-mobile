package com.example.promo70.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.promo70.BuildConfig
import com.example.promo70.data.remote.KarsysGraphQlClient
import com.example.promo70.data.remote.KarsysGraphQlException
import com.example.promo70.data.remote.KarsysNetworkException
import com.example.promo70.data.remote.KarsysRemoteDataSource
import com.example.promo70.data.remote.catalog.FeatureUnavailableException
import com.example.promo70.data.remote.catalog.KarsysCatalogApi
import com.example.promo70.data.remote.catalog.ProductPriceDto
import com.example.promo70.data.remote.catalog.PublicCatalogSource
import com.example.promo70.data.remote.catalog.PublicCategoryDto
import com.example.promo70.data.remote.catalog.RemoteVehicleSearchOutcome
import com.example.promo70.data.remote.catalog.VehicleOptionDto
import com.example.promo70.data.remote.catalog.VehicleSearchRequest
import com.example.promo70.data.remote.catalog.toPartItem
import com.example.promo70.data.remote.assistant.KarsysAssistantApi
import com.example.promo70.data.remote.assistant.toResponse
import com.example.promo70.data.remote.auth.AuthPayloadDto
import com.example.promo70.data.remote.auth.KarsysAuthApi
import com.example.promo70.data.remote.auth.MeDto
import com.example.promo70.data.remote.orders.KarsysOrdersApi
import com.example.promo70.data.remote.orders.OrderLineInputRequest
import com.example.promo70.data.remote.orders.PlaceOrderRequest
import com.example.promo70.data.remote.profile.KarsysProfileApi
import com.example.promo70.data.remote.profile.MyPartnerDto
import com.example.promo70.data.remote.profile.MyPartnerUpdate
import com.example.promo70.data.remote.quotes.KarsysQuotesApi
import com.example.promo70.data.remote.quotes.QuoteLineRequest
import com.example.promo70.domain.PermissionSet
import com.example.promo70.domain.UuidV7Generator
import com.example.promo70.model.CustomerOrder
import com.example.promo70.model.CustomerOrdersSnapshot
import com.example.promo70.model.CustomerReceipt
import com.example.promo70.model.OrderDraft
import com.example.promo70.model.PlacedOrderSummary
import com.example.promo70.model.PurchaseHistorySnapshot
import com.example.promo70.model.Quote
import com.example.promo70.model.QuotesSnapshot
import com.example.promo70.model.AccountType
import com.example.promo70.model.AssistantInputMode
import com.example.promo70.model.AssistantQueryResponse
import com.example.promo70.model.AuthSession
import com.example.promo70.model.CustomerProfile
import com.example.promo70.model.PartItem
import com.example.promo70.model.PendingPartnerDetails
import com.example.promo70.model.ProfileSnapshot
import com.example.promo70.model.RateSnapshot
import com.example.promo70.model.RegistrationOutcome
import com.example.promo70.model.RepeatPurchaseRecord
import com.example.promo70.model.SalesOrder
import com.example.promo70.model.SavedVehicle
import com.example.promo70.model.VehicleModelSpec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Instantánea persistida localmente por usuario para continuidad operativa sin conexión
 * sobre Jetpack DataStore.
 */
@Serializable
data class PersistedCustomerWorkspace(
    val vehicles: List<SavedVehicle> = emptyList(),
    val repeatHistory: List<RepeatPurchaseRecord> = emptyList(),
    val orders: List<SalesOrder> = emptyList()
)

/**
 * Copia local del perfil y los permisos, con la fecha de la última carga remota.
 */
@Serializable
internal data class CachedProfile(
    val profile: CustomerProfile,
    val permissions: PermissionSet,
    val updatedAtEpochMillis: Long
)

data class BackendBootstrapData(
    val parts: List<PartItem>,
    val categories: List<PublicCategoryDto>,
    val vehicleBrands: List<VehicleOptionDto>,
    val rate: RateSnapshot?,
    val catalogAvailable: Boolean
)

/**
 * Contrato del repositorio principal de clientes Karsys.
 */
interface KarsysClientRepository {
    val sessionFlow: Flow<AuthSession>

    /** Emite cuando el backend rechazó el refresh token y la sesión se cerró. */
    val sessionExpired: Flow<Unit>

    fun getPartsCatalog(): List<PartItem>
    fun getVehicleCatalog(): List<VehicleModelSpec>
    fun queryAssistant(mode: AssistantInputMode): AssistantQueryResponse

    /** Pregunta al asistente. Si el refresco de sesión falla, consulta como visitante. */
    suspend fun askAssistant(
        text: String,
        carId: String?,
        vehicleText: String?
    ): Result<AssistantQueryResponse>

    /** Confirma el candidato elegido. Mismo manejo de token opcional que [askAssistant]. */
    suspend fun confirmAssistantCandidate(queryId: String, productPublicId: String): Result<Unit>

    suspend fun getServerBaseUrl(): String
    suspend fun setServerBaseUrl(url: String): String
    suspend fun checkServerReadiness(): Boolean
    suspend fun fetchRemoteBootstrap(): Result<BackendBootstrapData>
    suspend fun cachedRate(): RateSnapshot?
    suspend fun fetchVehicleModels(brandId: String): Result<List<VehicleOptionDto>>
    suspend fun fetchVehicleYears(modelId: String): Result<List<Int>>
    suspend fun fetchProductPrice(productPublicId: String, quantity: Int): Result<ProductPriceDto>
    suspend fun searchRemoteByCode(code: String): Result<List<PartItem>>
    suspend fun searchRemoteByVehicle(request: VehicleSearchRequest): Result<RemoteVehicleSearchOutcome>

    suspend fun signInDemoAccount(demoKey: String): Pair<CustomerProfile, PersistedCustomerWorkspace>
    suspend fun signInWithCredentials(
        emailOrPhone: String,
        password: String = ""
    ): Pair<CustomerProfile, PersistedCustomerWorkspace>

    /**
     * Crea la cuenta pendiente de confirmar el correo. No abre sesión: el usuario confirma el
     * enlace del correo (en la web) y luego inicia sesión.
     */
    suspend fun registerAccount(
        name: String,
        documentId: String,
        email: String,
        password: String,
        username: String = ""
    ): RegistrationOutcome

    suspend fun resendVerificationEmail(email: String): Result<Unit>
    suspend fun requestPasswordReset(email: String): Result<Unit>

    suspend fun restoreAuthenticatedWorkspace(session: AuthSession): Pair<CustomerProfile, PersistedCustomerWorkspace>?
    suspend fun persistWorkspace(userId: String, workspace: PersistedCustomerWorkspace)

    /** Cierra la sesión en este dispositivo; la sesión local se limpia aunque falle la red. */
    suspend fun signOut()

    /** Cierra todas las sesiones del usuario en todos sus dispositivos. */
    suspend fun signOutEverywhere(): Result<Unit>

    /**
     * Carga `me`, `myPartner` y `myPermissions`. Sin conexión devuelve la caché con
     * [ProfileSnapshot.fromCache] o el error si no hay copia local.
     */
    suspend fun loadProfile(): Result<ProfileSnapshot>

    /** Actualiza la ficha de partner y vuelve a cargar el perfil. */
    suspend fun updateProfile(update: MyPartnerUpdate): Result<ProfileSnapshot>

    /** Pide una cotización. El [publicId] lo genera quien llama y se reutiliza en cada reintento. */
    suspend fun requestQuote(publicId: String, lines: List<QuoteLineRequest>): Result<Quote>

    /** Lista las cotizaciones del cliente. Sin red devuelve la caché con [QuotesSnapshot.fromCache]. */
    suspend fun loadMyQuotes(): Result<QuotesSnapshot>

    suspend fun loadQuote(publicId: String): Result<Quote>

    suspend fun convertQuote(publicId: String): Result<Quote>

    /** Recotiza a precios de hoy. Genera un `newPublicId` UUIDv7 nuevo. */
    suspend fun requote(publicId: String): Result<Quote>

    /** Lista los pedidos en línea del cliente (`GC-08`). Sin conexión devuelve la caché local. */
    suspend fun loadMyOrders(status: String? = null): Result<CustomerOrdersSnapshot>

    /** Consulta el detalle actualizado de un pedido propio (`GC-08`). */
    suspend fun loadMyOrder(publicId: String): Result<CustomerOrder>

    /** Cancela un pedido propio sin envío ni pago verificado (`GC-09`). */
    suspend fun cancelMyOrder(publicId: String): Result<CustomerOrder>

    /** Obtiene el comprobante interno FC de una venta del cliente (`AF-06`). */
    suspend fun loadMyReceipt(salePublicId: String): Result<CustomerReceipt>

    /** Lista el historial de repuestos comprados para recompra rápida (`GC-06`). */
    suspend fun loadMyPurchaseHistory(): Result<PurchaseHistorySnapshot>

    /** Calcula disponibilidad, precios vigentes e impuestos de un borrador de pedido (`GC-06`). */
    suspend fun loadOrderDraft(lines: List<OrderLineInputRequest>): Result<OrderDraft>

    /** Confirma un pedido en línea desde líneas o desde una cotización vigente (`GC-05`). */
    suspend fun placeOrder(request: PlaceOrderRequest): Result<PlacedOrderSummary>
}

/**
 * Implementación en memoria de [SessionRepository] para Previews y pruebas unitarias JVM.
 */
class InMemorySessionRepository(
    initialSession: AuthSession = AuthSession()
) : SessionRepository {
    private val state = MutableStateFlow(initialSession)

    override val sessionFlow: Flow<AuthSession> = state
    override val accessTokenFlow: Flow<String?> = state.map { it.accessToken }
    override val isAuthenticatedFlow: Flow<Boolean> = state.map { it.isAuthenticated }

    override suspend fun saveSession(session: AuthSession) {
        state.value = session
    }

    override suspend fun updateTokens(
        accessToken: String,
        refreshToken: String?,
        expiresAtEpochMillis: Long?,
        refreshExpiresAtEpochMillis: Long?
    ) {
        state.value = state.value.copy(
            accessToken = accessToken,
            refreshToken = refreshToken ?: state.value.refreshToken,
            expiresAtEpochMillis = expiresAtEpochMillis ?: state.value.expiresAtEpochMillis,
            refreshExpiresAtEpochMillis = refreshExpiresAtEpochMillis ?: state.value.refreshExpiresAtEpochMillis
        )
    }

    override suspend fun clearSession() {
        state.value = AuthSession()
    }
}

/**
 * Implementación de [KarsysClientRepository] que integra:
 * - [KarsysAuthApi] y [SessionTokenProvider] para la sesión remota con refresh tokens rotativos.
 * - [KarsysRemoteDataSource] para el catálogo y los vehículos del backend NestJS + GraphQL.
 * - [SessionRepository] (Jetpack DataStore cifrado con Android Keystore para los tokens).
 * - [Preferences] DataStore opcional para el workspace local (vehículos, recompra y pedidos).
 *
 * Los pedidos se guardan solo en el dispositivo hasta que existan los pedidos en línea (GC-05).
 */
class DefaultKarsysClientRepository(
    private val sessionRepository: SessionRepository = InMemorySessionRepository(),
    private val preferencesDataStore: DataStore<Preferences>? = null,
    private val remoteDataSource: KarsysRemoteDataSource? = null,
    private val authApi: KarsysAuthApi? = null,
    tokenProvider: SessionTokenProvider? = null,
    private val profileApi: KarsysProfileApi? = null,
    private val catalogApi: KarsysCatalogApi? = null,
    private val publicCatalogSource: PublicCatalogSource? = null,
    private val quotesApi: KarsysQuotesApi? = null,
    private val assistantApi: KarsysAssistantApi? = null,
    private val ordersApi: KarsysOrdersApi? = null,
    private val nowMillis: () -> Long = System::currentTimeMillis
) : KarsysClientRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val tokenProvider: SessionTokenProvider? = tokenProvider
        ?: authApi?.let { api -> SessionTokenProvider(sessionRepository, api, ::getServerBaseUrl, nowMillis) }

    private val inMemoryWorkspaces = mutableMapOf<String, PersistedCustomerWorkspace>()
    private val inMemoryPendingPartners = mutableMapOf<String, PendingPartnerDetails>()
    private val inMemoryProfiles = mutableMapOf<String, CachedProfile>()
    private val inMemoryQuotes = mutableMapOf<String, QuotesSnapshot>()
    private val inMemoryOrders = mutableMapOf<String, CustomerOrdersSnapshot>()
    private val inMemoryPurchaseHistory = mutableMapOf<String, PurchaseHistorySnapshot>()
    private var inMemoryServerUrl: String = KarsysGraphQlClient.normalizeBaseUrl(BuildConfig.API_BASE_URL)
    private var cachedRateSnapshot: RateSnapshot? = null
    private var lastAssistantAskUsedSession: Boolean = false

    override val sessionFlow: Flow<AuthSession> = sessionRepository.sessionFlow

    override val sessionExpired: Flow<Unit> = this.tokenProvider?.sessionExpired ?: emptyFlow()

    override fun getPartsCatalog(): List<PartItem> = KarsysSyntheticCatalog.partsCatalog

    override fun getVehicleCatalog(): List<VehicleModelSpec> = KarsysSyntheticCatalog.vehicleCatalog

    override fun queryAssistant(mode: AssistantInputMode): AssistantQueryResponse {
        return when (mode) {
            AssistantInputMode.VOICE -> KarsysSyntheticCatalog.buildVoiceAssistantResponse()
            AssistantInputMode.PHOTO -> KarsysSyntheticCatalog.buildPhotoAssistantResponse()
            AssistantInputMode.TEXT -> error("El asistente de texto usa askAssistant.")
        }
    }

    override suspend fun askAssistant(
        text: String,
        carId: String?,
        vehicleText: String?
    ): Result<AssistantQueryResponse> {
        val api = assistantApi
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        return try {
            val token = assistantAccessToken()
            lastAssistantAskUsedSession = !token.isNullOrBlank()
            val answer = api.ask(
                baseUrl = getServerBaseUrl(),
                text = text,
                carId = carId,
                vehicleText = vehicleText,
                accessToken = token
            )
            Result.success(answer.toResponse(AssistantInputMode.TEXT))
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    override suspend fun confirmAssistantCandidate(
        queryId: String,
        productPublicId: String
    ): Result<Unit> {
        val api = assistantApi
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        return try {
            val token = assistantAccessToken()
            if (lastAssistantAskUsedSession && token.isNullOrBlank()) {
                return Result.failure(
                    KarsysGraphQlException("Inicia sesión de nuevo para confirmar la pieza.")
                )
            }
            api.confirm(
                baseUrl = getServerBaseUrl(),
                queryId = queryId,
                productPublicId = productPublicId,
                accessToken = token
            )
            Result.success(Unit)
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    /** Token vigente, o null si no hay sesión o el refresco falló. */
    private suspend fun assistantAccessToken(): String? {
        return try {
            tokenProvider?.currentAccessToken()
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun getServerBaseUrl(): String {
        val store = preferencesDataStore ?: return inMemoryServerUrl
        val saved = store.data.first()[SERVER_URL_PREF_KEY]
        if (!saved.isNullOrBlank()) {
            inMemoryServerUrl = KarsysGraphQlClient.normalizeBaseUrl(saved)
        }
        return inMemoryServerUrl
    }

    override suspend fun setServerBaseUrl(url: String): String {
        val normalized = KarsysGraphQlClient.normalizeBaseUrl(url)
        inMemoryServerUrl = normalized
        preferencesDataStore?.edit { prefs ->
            prefs[SERVER_URL_PREF_KEY] = normalized
        }
        return normalized
    }

    override suspend fun checkServerReadiness(): Boolean {
        val remote = remoteDataSource ?: return false
        val baseUrl = getServerBaseUrl()
        return runCatching { remote.checkReadiness(baseUrl) }.getOrDefault(false)
    }

    override suspend fun fetchRemoteBootstrap(): Result<BackendBootstrapData> {
        val catalog = catalogApi
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        val baseUrl = getServerBaseUrl()

        return runCatching {
            val current = catalog.currentRate(baseUrl)
            val rate = current?.let {
                RateSnapshot(
                    rateValue = it.rateValue,
                    effectiveDate = it.effectiveDate,
                    fetchedAtEpochMillis = nowMillis(),
                    fromCache = false
                ).also { snapshot -> writeCachedRate(snapshot) }
            }
            val brands = catalog.vehicleBrands(baseUrl)
            val catalogLoad = loadPublicCatalog(baseUrl)
            BackendBootstrapData(
                parts = catalogLoad.parts,
                categories = catalogLoad.categories,
                vehicleBrands = brands,
                rate = rate,
                catalogAvailable = catalogLoad.available
            )
        }
    }

    override suspend fun cachedRate(): RateSnapshot? {
        cachedRateSnapshot?.let { return it.copy(fromCache = true) }
        val store = preferencesDataStore ?: return null
        val raw = store.data.first()[RATE_CACHE_KEY] ?: return null
        return runCatching {
            json.decodeFromString(RateSnapshot.serializer(), raw).copy(fromCache = true)
        }.getOrNull()?.also { cachedRateSnapshot = it }
    }

    override suspend fun fetchVehicleModels(brandId: String): Result<List<VehicleOptionDto>> {
        val catalog = catalogApi
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        return runCatching { catalog.vehicleModels(getServerBaseUrl(), brandId) }
    }

    override suspend fun fetchVehicleYears(modelId: String): Result<List<Int>> {
        val catalog = catalogApi
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        return runCatching { catalog.vehicleYears(getServerBaseUrl(), modelId) }
    }

    override suspend fun fetchProductPrice(
        productPublicId: String,
        quantity: Int
    ): Result<ProductPriceDto> {
        val catalog = catalogApi
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        val baseUrl = getServerBaseUrl()
        val token = runCatching { tokenProvider?.currentAccessToken() }.getOrNull()
        return runCatching { catalog.productPrice(baseUrl, productPublicId, quantity, token) }
    }

    override suspend fun searchRemoteByCode(code: String): Result<List<PartItem>> {
        val catalog = catalogApi
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        val baseUrl = getServerBaseUrl()
        return runCatching {
            catalog.searchByCode(baseUrl, code).items.map { it.toPartItem() }
        }
    }

    override suspend fun searchRemoteByVehicle(
        request: VehicleSearchRequest
    ): Result<RemoteVehicleSearchOutcome> {
        val catalog = catalogApi
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        return runCatching { catalog.searchByVehicle(getServerBaseUrl(), request) }
    }

    private data class PublicCatalogLoad(
        val parts: List<PartItem>,
        val categories: List<PublicCategoryDto>,
        val available: Boolean
    )

    private suspend fun loadPublicCatalog(baseUrl: String): PublicCatalogLoad {
        val source = publicCatalogSource ?: return PublicCatalogLoad(emptyList(), emptyList(), false)
        return try {
            val categories = source.categories(baseUrl)
            val parts = source.products(baseUrl, take = 150).map { it.toPartItem() }
            PublicCatalogLoad(parts, categories, true)
        } catch (_: FeatureUnavailableException) {
            PublicCatalogLoad(emptyList(), emptyList(), false)
        } catch (_: KarsysGraphQlException) {
            PublicCatalogLoad(emptyList(), emptyList(), false)
        }
    }

    private suspend fun writeCachedRate(snapshot: RateSnapshot) {
        cachedRateSnapshot = snapshot
        val store = preferencesDataStore ?: return
        store.edit { prefs ->
            prefs[RATE_CACHE_KEY] = json.encodeToString(RateSnapshot.serializer(), snapshot)
        }
    }

    override suspend fun signInDemoAccount(
        demoKey: String
    ): Pair<CustomerProfile, PersistedCustomerWorkspace> {
        val seed = if (demoKey == "taller") {
            KarsysSyntheticCatalog.workshopSeed
        } else {
            KarsysSyntheticCatalog.particularSeed
        }

        val auth = authApi
        if (auth != null) {
            val payload = runCatching {
                auth.login(getServerBaseUrl(), seed.profile.email.lowercase(), BuildConfig.DEMO_ACCOUNT_PASSWORD)
            }.getOrNull()
            if (payload != null) {
                var profile = payloadToProfile(payload, demoKey = demoKey)
                saveRemoteSession(profile, payload)
                profile = profileFromBackend() ?: profile
                val workspace = loadRemoteWorkspace(profile)
                persistWorkspace(profile.publicId, workspace)
                return profile to workspace
            }
        }

        val existingWorkspace = readWorkspace(seed.profile.publicId)
        val workspace = existingWorkspace ?: PersistedCustomerWorkspace(
            vehicles = seed.vehicles,
            repeatHistory = seed.repeatHistory,
            orders = seed.orders
        )
        persistWorkspace(seed.profile.publicId, workspace)
        saveLocalSession(seed.profile)
        return seed.profile to workspace
    }

    override suspend fun signInWithCredentials(
        emailOrPhone: String,
        password: String
    ): Pair<CustomerProfile, PersistedCustomerWorkspace> {
        val auth = authApi
        if (auth != null) {
            val payload = auth.login(getServerBaseUrl(), emailOrPhone, password)
            var profile = payloadToProfile(payload)
            saveRemoteSession(profile, payload)
            profile = profileFromBackend() ?: profile
            val workspace = loadRemoteWorkspace(profile)
            persistWorkspace(profile.publicId, workspace)
            return profile to workspace
        }

        val normalized = emailOrPhone.trim().lowercase()
        if (normalized.contains("taller") || normalized.contains("carlos")) {
            return signInDemoAccount("taller")
        }
        if (normalized.contains("maria")) {
            return signInDemoAccount("particular")
        }

        val rawAlias = emailOrPhone.trim().substringBefore("@").ifBlank { "Cliente" }
        val formattedName = rawAlias.replaceFirstChar { it.uppercase() }
        val userId = "usr-${normalized.hashCode().toUInt()}"
        val profile = CustomerProfile(
            publicId = userId,
            name = formattedName,
            accountType = AccountType.PARTICULAR,
            documentId = "V-20100200",
            email = emailOrPhone.trim()
        )
        val workspace = readWorkspace(userId) ?: PersistedCustomerWorkspace(
            vehicles = KarsysSyntheticCatalog.particularSeed.vehicles,
            repeatHistory = KarsysSyntheticCatalog.particularSeed.repeatHistory,
            orders = emptyList()
        )
        persistWorkspace(userId, workspace)
        saveLocalSession(profile)
        return profile to workspace
    }

    override suspend fun registerAccount(
        name: String,
        documentId: String,
        email: String,
        password: String,
        username: String
    ): RegistrationOutcome {
        val cleanEmail = email.trim().lowercase()
        val auth = authApi ?: return RegistrationOutcome(email = cleanEmail, verificationSent = false)

        val result = auth.register(
            baseUrl = getServerBaseUrl(),
            username = deriveValidUsername(username, cleanEmail, name),
            email = cleanEmail,
            fullName = name.trim(),
            password = password
        )
        val taxId = documentId.trim().uppercase()
        if (taxId.isNotBlank()) {
            savePendingPartnerDetails(PendingPartnerDetails(email = cleanEmail, taxId = taxId))
        }
        return RegistrationOutcome(email = result.user.email, verificationSent = result.verificationSent)
    }

    override suspend fun resendVerificationEmail(email: String): Result<Unit> {
        val auth = authApi ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        return runCatching { auth.resendVerificationEmail(getServerBaseUrl(), email) }.map { }
    }

    override suspend fun requestPasswordReset(email: String): Result<Unit> {
        val auth = authApi ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        return runCatching { auth.requestPasswordReset(getServerBaseUrl(), email) }.map { }
    }

    override suspend fun restoreAuthenticatedWorkspace(
        session: AuthSession
    ): Pair<CustomerProfile, PersistedCustomerWorkspace>? {
        if (!session.isAuthenticated || session.userId.isNullOrBlank()) return null
        if (tokenProvider?.isSessionUnrecoverable() == true) {
            sessionRepository.clearSession()
            return null
        }

        val accountType = session.accountType?.let { raw ->
            AccountType.entries.firstOrNull { it.name == raw }
        } ?: AccountType.PARTICULAR

        var profile = CustomerProfile(
            publicId = session.userId,
            name = session.customerName ?: "Cliente Karsys",
            accountType = accountType,
            documentId = session.documentId.orEmpty(),
            email = session.email ?: "",
            demoKey = session.demoProfileKey,
            partnerId = session.partnerId,
            userNumericId = session.userNumericId,
            username = session.username
        )

        val tokens = tokenProvider
        if (session.hasRemoteTokens && tokens != null) {
            val token = runCatching { tokens.currentAccessToken() }.getOrNull()
            if (token == null) return null
        }

        if (session.hasRemoteTokens && profileApi != null) {
            profile = profileFromBackend() ?: profile
            val current = sessionRepository.sessionFlow.first()
            if (!current.isAuthenticated || current.userId != session.userId) return null
        }

        val stored = readWorkspace(profile.publicId)
        val fallbackSeed = when (session.demoProfileKey) {
            "taller" -> KarsysSyntheticCatalog.workshopSeed
            "particular" -> KarsysSyntheticCatalog.particularSeed
            else -> null
        }
        val workspace = stored ?: PersistedCustomerWorkspace(
            vehicles = fallbackSeed?.vehicles.orEmpty(),
            repeatHistory = fallbackSeed?.repeatHistory.orEmpty(),
            orders = fallbackSeed?.orders.orEmpty()
        )
        return profile to workspace
    }

    override suspend fun persistWorkspace(
        userId: String,
        workspace: PersistedCustomerWorkspace
    ) {
        inMemoryWorkspaces[userId] = workspace
        val store = preferencesDataStore ?: return
        val prefKey = stringPreferencesKey("karsys_workspace_$userId")
        val encoded = json.encodeToString(PersistedCustomerWorkspace.serializer(), workspace)
        store.edit { prefs ->
            prefs[prefKey] = encoded
        }
    }

    override suspend fun signOut() {
        val session = sessionRepository.sessionFlow.first()
        val auth = authApi
        try {
            if (auth != null && session.hasRemoteTokens) {
                runCatching {
                    withSession { token ->
                        val refreshToken = sessionRepository.sessionFlow.first().refreshToken
                        if (token != null && refreshToken != null) {
                            auth.logout(getServerBaseUrl(), token, refreshToken)
                        }
                    }
                }
            }
        } finally {
            sessionRepository.clearSession()
        }
    }

    override suspend fun signOutEverywhere(): Result<Unit> {
        val auth = authApi ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        val result = runCatching {
            withSession { token ->
                auth.logoutAll(getServerBaseUrl(), token ?: error("Sin sesión remota."))
            }
        }
        if (result.isSuccess) {
            sessionRepository.clearSession()
        }
        return result.map { }
    }

    override suspend fun loadProfile(): Result<ProfileSnapshot> {
        val api = profileApi
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        val session = sessionRepository.sessionFlow.first()
        val userId = session.userId
        if (!session.isAuthenticated || userId.isNullOrBlank() || !session.hasRemoteTokens) {
            return Result.failure(IllegalStateException("No hay una sesión remota activa."))
        }

        return try {
            val snapshot = withSession { token ->
                val accessToken = token ?: error("Sin sesión remota.")
                fetchAndCacheProfile(api, accessToken, userId, session.demoProfileKey)
            }
            Result.success(snapshot)
        } catch (network: KarsysNetworkException) {
            val cached = readCachedProfile(userId)
            if (cached != null) {
                Result.success(
                    ProfileSnapshot(
                        profile = cached.profile,
                        permissions = cached.permissions,
                        updatedAtEpochMillis = cached.updatedAtEpochMillis,
                        fromCache = true
                    )
                )
            } else {
                Result.failure(network)
            }
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    override suspend fun updateProfile(update: MyPartnerUpdate): Result<ProfileSnapshot> {
        val api = profileApi
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        val session = sessionRepository.sessionFlow.first()
        val userId = session.userId
        if (!session.isAuthenticated || userId.isNullOrBlank()) {
            return Result.failure(IllegalStateException("No hay una sesión remota activa."))
        }
        return try {
            val updated = withSession { token ->
                api.updateMyPartner(getServerBaseUrl(), token ?: error("Sin sesión remota."), update)
            }
            val reloaded = loadProfile()
            val snapshot = reloaded.getOrNull()
            if (snapshot != null && !snapshot.fromCache) {
                reloaded
            } else {
                Result.success(snapshotAfterPartnerWrite(userId, updated, session.demoProfileKey, snapshot))
            }
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    override suspend fun requestQuote(publicId: String, lines: List<QuoteLineRequest>): Result<Quote> {
        return runQuoteCall { api, token ->
            api.requestQuote(getServerBaseUrl(), token, publicId, lines)
        }.onSuccess { upsertCachedQuote(it) }
    }

    override suspend fun loadMyQuotes(): Result<QuotesSnapshot> {
        val api = quotesApi
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        val userId = currentUserId()
            ?: return Result.failure(IllegalStateException("No hay una sesión remota activa."))
        return try {
            val quotes = withSession { token ->
                api.myQuotes(getServerBaseUrl(), token ?: error("Sin sesión remota."))
            }
            val snapshot = QuotesSnapshot(quotes, nowMillis(), fromCache = false)
            writeCachedQuotes(userId, snapshot)
            Result.success(snapshot)
        } catch (error: KarsysNetworkException) {
            val cached = readCachedQuotes(userId)
            if (cached != null) Result.success(cached.copy(fromCache = true))
            else Result.failure(error)
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    override suspend fun loadQuote(publicId: String): Result<Quote> {
        return runQuoteCall { api, token ->
            api.quote(getServerBaseUrl(), token, publicId)
        }.onSuccess { upsertCachedQuote(it) }
    }

    override suspend fun convertQuote(publicId: String): Result<Quote> {
        return runQuoteCall { api, token ->
            api.convert(getServerBaseUrl(), token, publicId)
        }.onSuccess { upsertCachedQuote(it) }
    }

    override suspend fun requote(publicId: String): Result<Quote> {
        val newPublicId = UuidV7Generator.generate()
        return runQuoteCall { api, token ->
            api.requote(getServerBaseUrl(), token, publicId, newPublicId)
        }.onSuccess { upsertCachedQuote(it, prepend = true) }
    }

    override suspend fun loadMyOrders(status: String?): Result<CustomerOrdersSnapshot> {
        val api = ordersApi
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        val userId = currentUserId()
            ?: return Result.failure(IllegalStateException("No hay una sesión remota activa."))
        return try {
            val orders = withSession { token ->
                api.myOrders(
                    baseUrl = getServerBaseUrl(),
                    accessToken = token ?: error("Sin sesión remota."),
                    status = status
                )
            }
            val snapshot = CustomerOrdersSnapshot(orders, nowMillis(), fromCache = false)
            if (status.isNullOrBlank()) {
                writeCachedOrders(userId, snapshot)
            }
            Result.success(snapshot)
        } catch (error: KarsysNetworkException) {
            val cached = readCachedOrders(userId)
            if (cached != null) {
                val filtered = if (status.isNullOrBlank()) {
                    cached.orders
                } else {
                    cached.orders.filter { it.status.name.equals(status, ignoreCase = true) }
                }
                Result.success(cached.copy(orders = filtered, fromCache = true))
            } else {
                Result.failure(error)
            }
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    override suspend fun loadMyOrder(publicId: String): Result<CustomerOrder> {
        val api = ordersApi
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        val userId = currentUserId()
            ?: return Result.failure(IllegalStateException("No hay una sesión remota activa."))
        return try {
            val order = withSession { token ->
                api.myOrder(getServerBaseUrl(), token ?: error("Sin sesión remota."), publicId)
            }
            upsertCachedOrder(userId, order)
            Result.success(order)
        } catch (error: KarsysNetworkException) {
            val cached = readCachedOrders(userId)?.orders?.firstOrNull { it.publicId == publicId }
            if (cached != null) Result.success(cached) else Result.failure(error)
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    override suspend fun cancelMyOrder(publicId: String): Result<CustomerOrder> {
        val api = ordersApi
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        val userId = currentUserId()
            ?: return Result.failure(IllegalStateException("No hay una sesión remota activa."))
        return try {
            val cancelled = withSession { token ->
                api.cancelMyOrder(getServerBaseUrl(), token ?: error("Sin sesión remota."), publicId)
            }
            upsertCachedOrder(userId, cancelled)
            Result.success(cancelled)
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    override suspend fun loadMyReceipt(salePublicId: String): Result<CustomerReceipt> {
        val api = ordersApi
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        if (currentUserId() == null) {
            return Result.failure(IllegalStateException("No hay una sesión remota activa."))
        }
        return try {
            val receipt = withSession { token ->
                api.myReceipt(getServerBaseUrl(), token ?: error("Sin sesión remota."), salePublicId)
            }
            Result.success(receipt)
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    override suspend fun loadMyPurchaseHistory(): Result<PurchaseHistorySnapshot> {
        val api = ordersApi
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        val userId = currentUserId()
            ?: return Result.failure(IllegalStateException("No hay una sesión remota activa."))
        return try {
            val items = withSession { token ->
                api.myPurchaseHistory(getServerBaseUrl(), token ?: error("Sin sesión remota."))
            }
            val snapshot = PurchaseHistorySnapshot(items, nowMillis(), fromCache = false)
            writeCachedPurchaseHistory(userId, snapshot)
            Result.success(snapshot)
        } catch (error: KarsysNetworkException) {
            val cached = readCachedPurchaseHistory(userId)
            if (cached != null) Result.success(cached.copy(fromCache = true))
            else Result.failure(error)
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    override suspend fun loadOrderDraft(lines: List<OrderLineInputRequest>): Result<OrderDraft> {
        val api = ordersApi
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        if (currentUserId() == null) {
            return Result.failure(IllegalStateException("No hay una sesión remota activa."))
        }
        return try {
            val draft = withSession { token ->
                api.orderDraft(getServerBaseUrl(), token ?: error("Sin sesión remota."), lines)
            }
            Result.success(draft)
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    override suspend fun placeOrder(request: PlaceOrderRequest): Result<PlacedOrderSummary> {
        val api = ordersApi
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        if (currentUserId() == null) {
            return Result.failure(IllegalStateException("No hay una sesión remota activa."))
        }
        return try {
            val summary = withSession { token ->
                api.placeOrder(getServerBaseUrl(), token ?: error("Sin sesión remota."), request)
            }
            Result.success(summary)
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    private suspend fun upsertCachedOrder(userId: String, order: CustomerOrder) {
        val current = readCachedOrders(userId)
        val existing = current?.orders.orEmpty()
        val updated = if (existing.any { it.publicId == order.publicId }) {
            existing.map { if (it.publicId == order.publicId) order else it }
        } else {
            listOf(order) + existing
        }
        writeCachedOrders(
            userId,
            CustomerOrdersSnapshot(
                orders = updated,
                updatedAtEpochMillis = current?.updatedAtEpochMillis ?: nowMillis(),
                fromCache = false
            )
        )
    }

    private suspend fun readCachedOrders(userId: String): CustomerOrdersSnapshot? {
        inMemoryOrders[userId]?.let { return it }
        val store = preferencesDataStore ?: return null
        val raw = store.data.first()[ordersCacheKey(userId)] ?: return null
        return runCatching {
            json.decodeFromString(CustomerOrdersSnapshot.serializer(), raw)
        }.getOrNull()?.also {
            inMemoryOrders[userId] = it
        }
    }

    private suspend fun writeCachedOrders(userId: String, snapshot: CustomerOrdersSnapshot) {
        inMemoryOrders[userId] = snapshot
        val store = preferencesDataStore ?: return
        store.edit { prefs ->
            prefs[ordersCacheKey(userId)] =
                json.encodeToString(CustomerOrdersSnapshot.serializer(), snapshot)
        }
    }

    private suspend fun readCachedPurchaseHistory(userId: String): PurchaseHistorySnapshot? {
        inMemoryPurchaseHistory[userId]?.let { return it }
        val store = preferencesDataStore ?: return null
        val raw = store.data.first()[purchaseHistoryCacheKey(userId)] ?: return null
        return runCatching {
            json.decodeFromString(PurchaseHistorySnapshot.serializer(), raw)
        }.getOrNull()?.also {
            inMemoryPurchaseHistory[userId] = it
        }
    }

    private suspend fun writeCachedPurchaseHistory(
        userId: String,
        snapshot: PurchaseHistorySnapshot
    ) {
        inMemoryPurchaseHistory[userId] = snapshot
        val store = preferencesDataStore ?: return
        store.edit { prefs ->
            prefs[purchaseHistoryCacheKey(userId)] =
                json.encodeToString(PurchaseHistorySnapshot.serializer(), snapshot)
        }
    }

    private suspend fun runQuoteCall(
        block: suspend (KarsysQuotesApi, String) -> Quote
    ): Result<Quote> {
        val api = quotesApi
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        if (currentUserId() == null) {
            return Result.failure(IllegalStateException("No hay una sesión remota activa."))
        }
        return try {
            val quote = withSession { token ->
                block(api, token ?: error("Sin sesión remota."))
            }
            Result.success(quote)
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    private suspend fun currentUserId(): String? {
        val session = sessionRepository.sessionFlow.first()
        val userId = session.userId
        return if (session.hasRemoteTokens && !userId.isNullOrBlank()) userId else null
    }

    private suspend fun upsertCachedQuote(quote: Quote, prepend: Boolean = false) {
        val userId = currentUserId() ?: return
        val current = readCachedQuotes(userId)
        val existing = current?.quotes.orEmpty().filterNot { it.publicId == quote.publicId }
        val quotes = if (prepend || current?.quotes?.none { it.publicId == quote.publicId } == true) {
            listOf(quote) + existing
        } else {
            current?.quotes.orEmpty().map { if (it.publicId == quote.publicId) quote else it }
        }
        writeCachedQuotes(
            userId,
            QuotesSnapshot(
                quotes = quotes,
                updatedAtEpochMillis = current?.updatedAtEpochMillis ?: nowMillis(),
                fromCache = false
            )
        )
    }

    private suspend fun readCachedQuotes(userId: String): QuotesSnapshot? {
        inMemoryQuotes[userId]?.let { return it }
        val store = preferencesDataStore ?: return null
        val raw = store.data.first()[quotesCacheKey(userId)] ?: return null
        return runCatching { json.decodeFromString(QuotesSnapshot.serializer(), raw) }.getOrNull()?.also {
            inMemoryQuotes[userId] = it
        }
    }

    private suspend fun writeCachedQuotes(userId: String, snapshot: QuotesSnapshot) {
        inMemoryQuotes[userId] = snapshot
        val store = preferencesDataStore ?: return
        store.edit { prefs ->
            prefs[quotesCacheKey(userId)] = json.encodeToString(QuotesSnapshot.serializer(), snapshot)
        }
    }

    /** Perfil del backend, o null si la carga falló y no hay caché. */
    private suspend fun profileFromBackend(): CustomerProfile? =
        if (profileApi == null) null else loadProfile().getOrNull()?.profile

    private suspend fun fetchAndCacheProfile(
        api: KarsysProfileApi,
        accessToken: String,
        userId: String,
        demoKey: String?
    ): ProfileSnapshot {
        val baseUrl = getServerBaseUrl()
        val me = api.me(baseUrl, accessToken)
        var partner = api.myPartner(baseUrl, accessToken)
        partner = applyPendingTaxId(api, baseUrl, accessToken, me, partner)
        val permissions = PermissionSet(api.myPermissions(baseUrl, accessToken).toSet())
        val profile = mapPartnerProfile(me, partner, demoKey)
        val updatedAt = nowMillis()
        writeCachedProfile(userId, CachedProfile(profile, permissions, updatedAt))
        return ProfileSnapshot(profile, permissions, updatedAt, fromCache = false)
    }

    /**
     * Tras un `updateMyPartner` correcto, si la recarga cae en caché se aplica la ficha
     * que acaba de devolver el servidor para no mostrar los datos anteriores.
     */
    private suspend fun snapshotAfterPartnerWrite(
        userId: String,
        partner: MyPartnerDto,
        demoKey: String?,
        cached: ProfileSnapshot?
    ): ProfileSnapshot {
        val previous = cached?.profile ?: readCachedProfile(userId)?.profile
        val accountType = when (partner.customerCategory) {
            "WORKSHOP_MECHANIC", "FLEET" -> AccountType.WORKSHOP
            else -> AccountType.PARTICULAR
        }
        val profile = (previous ?: CustomerProfile(
            publicId = userId,
            name = partner.name,
            accountType = accountType,
            documentId = partner.taxId.orEmpty(),
            email = partner.email.orEmpty(),
            demoKey = demoKey,
            partnerId = partner.id
        )).copy(
            name = partner.name.ifBlank { previous?.name ?: partner.name },
            accountType = accountType,
            documentId = partner.taxId.orEmpty(),
            partnerId = partner.id,
            contactEmail = partner.email.orEmpty(),
            phone = partner.phone.orEmpty(),
            address = partner.address.orEmpty()
        )
        val permissions = cached?.permissions ?: readCachedProfile(userId)?.permissions ?: PermissionSet.NONE
        val updatedAt = nowMillis()
        writeCachedProfile(userId, CachedProfile(profile, permissions, updatedAt))
        return ProfileSnapshot(profile, permissions, updatedAt, fromCache = false)
    }

    /**
     * En el primer inicio de sesión aplica el RIF guardado en el registro, solo si la ficha
     * todavía no tiene uno. Si el partner ya tiene RIF, se descarta la clave pendiente.
     */
    private suspend fun applyPendingTaxId(
        api: KarsysProfileApi,
        baseUrl: String,
        accessToken: String,
        me: MeDto,
        partner: MyPartnerDto?
    ): MyPartnerDto? {
        val pending = readPendingPartnerDetails(me.email) ?: return partner
        if (partner == null) return partner
        if (!partner.taxId.isNullOrBlank()) {
            clearPendingPartnerDetails(me.email)
            return partner
        }
        return try {
            val updated = api.updateMyPartner(baseUrl, accessToken, MyPartnerUpdate(taxId = pending.taxId))
            clearPendingPartnerDetails(me.email)
            updated
        } catch (_: KarsysGraphQlException) {
            partner
        }
    }

    private fun mapPartnerProfile(
        me: MeDto,
        partner: MyPartnerDto?,
        demoKey: String?
    ): CustomerProfile {
        val accountType = when (partner?.customerCategory) {
            "WORKSHOP_MECHANIC", "FLEET" -> AccountType.WORKSHOP
            else -> AccountType.PARTICULAR
        }
        return CustomerProfile(
            publicId = me.id,
            name = partner?.name?.takeIf { it.isNotBlank() } ?: me.fullName,
            accountType = accountType,
            documentId = partner?.taxId.orEmpty(),
            email = me.email,
            demoKey = demoKey,
            partnerId = partner?.id ?: me.partnerId,
            username = me.username,
            contactEmail = partner?.email.orEmpty(),
            phone = partner?.phone.orEmpty(),
            address = partner?.address.orEmpty()
        )
    }

    private suspend fun readCachedProfile(userId: String): CachedProfile? {
        inMemoryProfiles[userId]?.let { return it }
        val store = preferencesDataStore ?: return null
        val raw = store.data.first()[profileCacheKey(userId)] ?: return null
        return runCatching { json.decodeFromString(CachedProfile.serializer(), raw) }.getOrNull()?.also {
            inMemoryProfiles[userId] = it
        }
    }

    private suspend fun writeCachedProfile(userId: String, cached: CachedProfile) {
        inMemoryProfiles[userId] = cached
        val store = preferencesDataStore ?: return
        store.edit { prefs ->
            prefs[profileCacheKey(userId)] = json.encodeToString(CachedProfile.serializer(), cached)
        }
    }

    /** Workspace local: vehículos, recompra y pedidos viven solo en el dispositivo. */
    private suspend fun loadRemoteWorkspace(profile: CustomerProfile): PersistedCustomerWorkspace {
        return readWorkspace(profile.publicId) ?: PersistedCustomerWorkspace()
    }

    private suspend fun readWorkspace(userId: String): PersistedCustomerWorkspace? {
        inMemoryWorkspaces[userId]?.let { return it }
        val store = preferencesDataStore ?: return null
        val prefKey = stringPreferencesKey("karsys_workspace_$userId")
        val raw = store.data.first()[prefKey] ?: return null
        return runCatching {
            json.decodeFromString(PersistedCustomerWorkspace.serializer(), raw)
        }.getOrNull()?.also {
            inMemoryWorkspaces[userId] = it
        }
    }

    /** Datos de registro pendientes de aplicar a la ficha de partner, por correo. */
    internal suspend fun readPendingPartnerDetails(email: String): PendingPartnerDetails? {
        val key = email.trim().lowercase()
        inMemoryPendingPartners[key]?.let { return it }
        val store = preferencesDataStore ?: return null
        val raw = store.data.first()[pendingPartnerKey(key)] ?: return null
        return runCatching { json.decodeFromString(PendingPartnerDetails.serializer(), raw) }.getOrNull()
    }

    internal suspend fun clearPendingPartnerDetails(email: String) {
        val key = email.trim().lowercase()
        inMemoryPendingPartners.remove(key)
        preferencesDataStore?.edit { prefs -> prefs.remove(pendingPartnerKey(key)) }
    }

    private suspend fun savePendingPartnerDetails(details: PendingPartnerDetails) {
        inMemoryPendingPartners[details.email] = details
        val store = preferencesDataStore ?: return
        val encoded = json.encodeToString(PendingPartnerDetails.serializer(), details)
        store.edit { prefs -> prefs[pendingPartnerKey(details.email)] = encoded }
    }

    private suspend fun optionalAccessToken(): String? =
        runCatching { tokenProvider?.currentAccessToken() }.getOrNull()

    private suspend fun <T> withSession(block: suspend (String?) -> T): T =
        tokenProvider?.withAccessToken(block) ?: block(null)

    private suspend fun payloadToProfile(
        payload: AuthPayloadDto,
        demoKey: String? = null
    ): CustomerProfile {
        val user = payload.user
        val pendingTaxId = readPendingPartnerDetails(user.email)?.taxId
        return CustomerProfile(
            publicId = user.id,
            name = user.fullName,
            accountType = AccountType.PARTICULAR,
            documentId = pendingTaxId.orEmpty(),
            email = user.email,
            demoKey = demoKey,
            partnerId = user.partnerId,
            userNumericId = null,
            username = user.username
        )
    }

    private suspend fun saveRemoteSession(
        profile: CustomerProfile,
        payload: AuthPayloadDto
    ) {
        val now = nowMillis()
        sessionRepository.saveSession(
            AuthSession(
                accessToken = payload.accessToken,
                refreshToken = payload.refreshToken,
                userId = profile.publicId,
                expiresAtEpochMillis = now + payload.expiresIn * 1000L,
                refreshExpiresAtEpochMillis = now + payload.refreshExpiresIn * 1000L,
                customerName = profile.name,
                accountType = profile.accountType.name,
                documentId = profile.documentId,
                email = profile.email,
                demoProfileKey = profile.demoKey,
                userNumericId = null,
                partnerId = profile.partnerId,
                username = profile.username
            )
        )
    }

    private suspend fun saveLocalSession(profile: CustomerProfile) {
        val tokenId = UuidV7Generator.generate()
        sessionRepository.saveSession(
            AuthSession(
                accessToken = "${AuthSession.DEMO_ACCESS_TOKEN_PREFIX}$tokenId",
                refreshToken = "karsys_refresh_$tokenId",
                userId = profile.publicId,
                expiresAtEpochMillis = nowMillis() + SESSION_DURATION_MILLIS,
                customerName = profile.name,
                accountType = profile.accountType.name,
                documentId = profile.documentId,
                email = profile.email,
                demoProfileKey = profile.demoKey,
                userNumericId = profile.userNumericId,
                partnerId = profile.partnerId,
                username = profile.username
            )
        )
    }

    companion object {
        private const val SESSION_DURATION_MILLIS = 7L * 24L * 60L * 60L * 1000L
        private val SERVER_URL_PREF_KEY =
            stringPreferencesKey("karsys_server_base_url_${BuildConfig.ENVIRONMENT_NAME}")

        internal fun pendingPartnerKey(email: String) =
            stringPreferencesKey("karsys_pending_partner_${email.trim().lowercase()}")

        internal fun profileCacheKey(userId: String) =
            stringPreferencesKey("karsys_profile_$userId")

        internal fun quotesCacheKey(userId: String) =
            stringPreferencesKey("karsys_quotes_$userId")

        internal fun ordersCacheKey(userId: String) =
            stringPreferencesKey("karsys_orders_$userId")

        internal fun purchaseHistoryCacheKey(userId: String) =
            stringPreferencesKey("karsys_purchase_history_$userId")

        private val RATE_CACHE_KEY = stringPreferencesKey("karsys_current_rate")

        internal fun deriveValidUsername(
            explicitUsername: String,
            email: String,
            fullName: String
        ): String {
            val base = explicitUsername.trim().ifBlank {
                email.trim().substringBefore("@").ifBlank { fullName.trim() }
            }.lowercase()
            val sanitized = base.replace(Regex("[^a-z0-9._-]"), ".")
                .replace(Regex("\\.{2,}"), ".")
                .trim('.', '-', '_')
            return when {
                sanitized.length >= 3 -> sanitized.take(50)
                else -> (sanitized + "karsys").take(50)
            }
        }
    }
}
