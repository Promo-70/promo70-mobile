package com.example.promo70.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.promo70.BuildConfig
import com.example.promo70.data.remote.BcvRateContext
import com.example.promo70.data.remote.KarsysGraphQlClient
import com.example.promo70.data.remote.KarsysGraphQlException
import com.example.promo70.data.remote.KarsysNetworkException
import com.example.promo70.data.remote.KarsysRemoteDataSource
import com.example.promo70.data.remote.ProductCategoryDto
import com.example.promo70.data.remote.RemoteSessionBundle
import com.example.promo70.data.remote.RemoteVehicleSearchOutcome
import com.example.promo70.domain.BimonetaryCalculator
import com.example.promo70.domain.UuidV7Generator
import com.example.promo70.model.AccountType
import com.example.promo70.model.AssistantInputMode
import com.example.promo70.model.AssistantQueryResponse
import com.example.promo70.model.AuthSession
import com.example.promo70.model.CustomerProfile
import com.example.promo70.model.PartItem
import com.example.promo70.model.RepeatPurchaseRecord
import com.example.promo70.model.SalesOrder
import com.example.promo70.model.SavedVehicle
import com.example.promo70.model.VehicleModelSpec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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

data class BackendBootstrapData(
    val parts: List<PartItem>,
    val vehicleSpecs: List<VehicleModelSpec>,
    val categories: List<ProductCategoryDto>,
    val bcvRate: BcvRateContext?
)

/**
 * Contrato del repositorio principal de clientes Karsys.
 */
interface KarsysClientRepository {
    val sessionFlow: Flow<AuthSession>

    fun getPartsCatalog(): List<PartItem>
    fun getVehicleCatalog(): List<VehicleModelSpec>
    fun queryAssistant(mode: AssistantInputMode): AssistantQueryResponse

    suspend fun getServerBaseUrl(): String
    suspend fun setServerBaseUrl(url: String): String
    suspend fun checkServerReadiness(): Boolean
    suspend fun fetchRemoteBootstrap(): Result<BackendBootstrapData>
    suspend fun searchRemoteByCode(code: String): Result<List<PartItem>>
    suspend fun searchRemoteCatalog(query: String): Result<List<PartItem>>
    suspend fun searchRemoteByVehicle(
        brandId: String,
        modelId: String,
        year: Int,
        carId: String? = null,
        categoryId: String? = null,
        determinantValue: String? = null
    ): Result<RemoteVehicleSearchOutcome>

    suspend fun createRemoteVehicle(
        profile: CustomerProfile,
        vehicle: SavedVehicle
    ): Result<SavedVehicle>

    suspend fun deleteRemoteVehicle(vehicle: SavedVehicle): Result<Unit>

    suspend fun syncOrderToBackend(
        profile: CustomerProfile,
        order: SalesOrder,
        productBackendIds: Map<String, String>
    ): Result<SalesOrder>

    suspend fun cancelRemoteOrder(order: SalesOrder, reason: String): Result<Unit>

    suspend fun signInDemoAccount(demoKey: String): Pair<CustomerProfile, PersistedCustomerWorkspace>
    suspend fun signInWithCredentials(
        emailOrPhone: String,
        password: String = ""
    ): Pair<CustomerProfile, PersistedCustomerWorkspace>

    suspend fun registerAccount(
        name: String,
        documentId: String,
        emailOrPhone: String,
        accountType: AccountType,
        password: String = "",
        username: String = ""
    ): Pair<CustomerProfile, PersistedCustomerWorkspace>

    suspend fun restoreAuthenticatedWorkspace(session: AuthSession): Pair<CustomerProfile, PersistedCustomerWorkspace>?
    suspend fun persistWorkspace(userId: String, workspace: PersistedCustomerWorkspace)
    suspend fun signOut()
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
 * - [KarsysRemoteDataSource] para comunicarse por GraphQL/HTTP con el backend NestJS + Prisma
 * - [SessionRepository] (Jetpack DataStore cifrado con Android Keystore para tokens JWT)
 * - [Preferences] DataStore opcional para persistir catálogo cacheado, vehículos y cola offline.
 */
class DefaultKarsysClientRepository(
    private val sessionRepository: SessionRepository = InMemorySessionRepository(),
    private val preferencesDataStore: DataStore<Preferences>? = null,
    private val remoteDataSource: KarsysRemoteDataSource? = null
) : KarsysClientRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val inMemoryWorkspaces = mutableMapOf<String, PersistedCustomerWorkspace>()
    private var inMemoryServerUrl: String = KarsysGraphQlClient.normalizeBaseUrl(BuildConfig.API_BASE_URL)
    private var cachedBcvRate: BcvRateContext? = null

    override val sessionFlow: Flow<AuthSession> = sessionRepository.sessionFlow

    override fun getPartsCatalog(): List<PartItem> = KarsysSyntheticCatalog.partsCatalog

    override fun getVehicleCatalog(): List<VehicleModelSpec> = KarsysSyntheticCatalog.vehicleCatalog

    override fun queryAssistant(mode: AssistantInputMode): AssistantQueryResponse {
        return when (mode) {
            AssistantInputMode.VOICE -> KarsysSyntheticCatalog.buildVoiceAssistantResponse()
            AssistantInputMode.PHOTO -> KarsysSyntheticCatalog.buildPhotoAssistantResponse()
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
        val remote = remoteDataSource
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        val baseUrl = getServerBaseUrl()
        val token = currentAccessTokenOrNull()

        return runCatching {
            val rateContext = runCatching { remote.fetchActiveBcvRate(baseUrl, token) }.getOrNull()
            if (rateContext != null) {
                cachedBcvRate = rateContext
            }
            val categories = runCatching { remote.fetchProductCategories(baseUrl, token) }.getOrDefault(emptyList())
            val vehicleSpecs = remote.fetchVehicleSpecs(baseUrl, token)
            val parts = remote.fetchCatalogProducts(baseUrl, take = 150, accessToken = token)
            BackendBootstrapData(
                parts = parts,
                vehicleSpecs = vehicleSpecs,
                categories = categories,
                bcvRate = rateContext ?: cachedBcvRate
            )
        }
    }

    override suspend fun searchRemoteByCode(code: String): Result<List<PartItem>> {
        val remote = remoteDataSource
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        val baseUrl = getServerBaseUrl()
        val token = currentAccessTokenOrNull()
        return runCatching { remote.searchByCode(baseUrl, code, token) }
    }

    override suspend fun searchRemoteCatalog(query: String): Result<List<PartItem>> {
        val remote = remoteDataSource
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        val baseUrl = getServerBaseUrl()
        val token = currentAccessTokenOrNull()
        return runCatching { remote.fetchCatalogProducts(baseUrl, search = query, take = 100, accessToken = token) }
    }

    override suspend fun searchRemoteByVehicle(
        brandId: String,
        modelId: String,
        year: Int,
        carId: String?,
        categoryId: String?,
        determinantValue: String?
    ): Result<RemoteVehicleSearchOutcome> {
        val remote = remoteDataSource
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        val baseUrl = getServerBaseUrl()
        val token = currentAccessTokenOrNull()
        return runCatching {
            remote.searchByVehicle(
                baseUrl = baseUrl,
                brandId = brandId,
                modelId = modelId,
                year = year,
                carId = carId,
                categoryId = categoryId,
                determinantValue = determinantValue,
                accessToken = token
            )
        }
    }

    override suspend fun createRemoteVehicle(
        profile: CustomerProfile,
        vehicle: SavedVehicle
    ): Result<SavedVehicle> {
        val remote = remoteDataSource
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        val carId = vehicle.carId
            ?: return Result.failure(IllegalStateException("Vehículo sin carId de backend."))
        val baseUrl = getServerBaseUrl()
        val token = currentAccessTokenOrNull()

        return runCatching {
            val partnerId = ensurePartnerId(remote, baseUrl, token, profile)
                ?: throw IllegalStateException("No se pudo vincular el perfil de cliente.")
            remote.createClientCar(
                baseUrl = baseUrl,
                partnerId = partnerId,
                carId = carId,
                publicId = vehicle.publicId,
                alias = vehicle.alias,
                plate = vehicle.plate,
                accessToken = token
            )
        }
    }

    override suspend fun deleteRemoteVehicle(vehicle: SavedVehicle): Result<Unit> {
        val remote = remoteDataSource
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        val backendId = vehicle.backendId ?: return Result.success(Unit)
        val baseUrl = getServerBaseUrl()
        val token = currentAccessTokenOrNull()
        return runCatching {
            remote.deactivateClientCar(baseUrl, backendId, token)
        }
    }

    override suspend fun syncOrderToBackend(
        profile: CustomerProfile,
        order: SalesOrder,
        productBackendIds: Map<String, String>
    ): Result<SalesOrder> {
        val remote = remoteDataSource
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        val baseUrl = getServerBaseUrl()
        val token = currentAccessTokenOrNull()

        return runCatching {
            val partnerId = ensurePartnerId(remote, baseUrl, token, profile)
                ?: throw IllegalStateException("El perfil no tiene cliente vinculado (partnerId).")
            val rateCtx = cachedBcvRate ?: remote.fetchActiveBcvRate(baseUrl, token)?.also {
                cachedBcvRate = it
            } ?: BcvRateContext(
                rateId = "1",
                rateValue = order.rateSnapshot.ifBlank { BimonetaryCalculator.RATE_BCV_BASE },
                usdCurrencyId = "1",
                vesCurrencyId = "2",
                effectiveDate = ""
            )
            remote.createSaleIdempotent(
                baseUrl = baseUrl,
                order = order,
                partnerId = partnerId,
                rateContext = rateCtx,
                productBackendIdsByPartId = productBackendIds,
                accessToken = token
            )
        }
    }

    override suspend fun cancelRemoteOrder(order: SalesOrder, reason: String): Result<Unit> {
        val remote = remoteDataSource
            ?: return Result.failure(KarsysNetworkException("Fuente remota no configurada."))
        val backendId = order.backendId ?: return Result.success(Unit)
        val baseUrl = getServerBaseUrl()
        val token = currentAccessTokenOrNull()
        return runCatching {
            remote.cancelSale(baseUrl, backendId, reason, token)
        }.map { }
    }

    override suspend fun signInDemoAccount(
        demoKey: String
    ): Pair<CustomerProfile, PersistedCustomerWorkspace> {
        val seed = if (demoKey == "taller") {
            KarsysSyntheticCatalog.workshopSeed
        } else {
            KarsysSyntheticCatalog.particularSeed
        }

        val remote = remoteDataSource
        if (remote != null) {
            val baseUrl = getServerBaseUrl()
            val demoEmail = seed.profile.email.lowercase()
            val demoPass = BuildConfig.DEMO_ACCOUNT_PASSWORD
            val demoUsername = if (demoKey == "taller") "taller.carlos" else "maria.gomez"

            val bundle = try {
                remote.login(baseUrl, demoEmail, demoPass)
            } catch (authErr: KarsysGraphQlException) {
                if (authErr.code == "UNAUTHENTICATED") {
                    remote.register(
                        baseUrl = baseUrl,
                        username = demoUsername,
                        email = demoEmail,
                        fullName = seed.profile.name,
                        password = demoPass,
                        taxId = seed.profile.documentId,
                        accountType = seed.profile.accountType
                    )
                } else {
                    throw authErr
                }
            } catch (_: KarsysNetworkException) {
                // Sin conexión al backend: mantener fallback local para modo demo
                null
            }

            if (bundle != null) {
                val profile = bundleToProfile(bundle, demoKey = demoKey)
                val remoteWorkspace = loadRemoteWorkspace(remote, baseUrl, bundle.accessToken, profile)
                val workspace = mergeLocalPendingOrders(profile.publicId, remoteWorkspace)
                persistWorkspace(profile.publicId, workspace)
                saveRemoteEncryptedSession(profile, bundle)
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
        saveEncryptedSession(seed.profile)
        return seed.profile to workspace
    }

    override suspend fun signInWithCredentials(
        emailOrPhone: String,
        password: String
    ): Pair<CustomerProfile, PersistedCustomerWorkspace> {
        val remote = remoteDataSource
        if (remote != null) {
            val baseUrl = getServerBaseUrl()
            val bundle = remote.login(baseUrl, emailOrPhone, password)
            val profile = bundleToProfile(bundle)
            val remoteWorkspace = loadRemoteWorkspace(remote, baseUrl, bundle.accessToken, profile)
            val workspace = mergeLocalPendingOrders(profile.publicId, remoteWorkspace)
            persistWorkspace(profile.publicId, workspace)
            saveRemoteEncryptedSession(profile, bundle)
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
        saveEncryptedSession(profile)
        return profile to workspace
    }

    override suspend fun registerAccount(
        name: String,
        documentId: String,
        emailOrPhone: String,
        accountType: AccountType,
        password: String,
        username: String
    ): Pair<CustomerProfile, PersistedCustomerWorkspace> {
        val remote = remoteDataSource
        if (remote != null) {
            val baseUrl = getServerBaseUrl()
            val derivedUsername = deriveValidUsername(username, emailOrPhone, name)
            val bundle = remote.register(
                baseUrl = baseUrl,
                username = derivedUsername,
                email = emailOrPhone.trim(),
                fullName = name.trim(),
                password = password,
                taxId = documentId.trim().uppercase(),
                accountType = accountType
            )
            val profile = bundleToProfile(bundle).copy(
                accountType = accountType,
                documentId = documentId.trim().uppercase()
            )
            val workspace = PersistedCustomerWorkspace()
            persistWorkspace(profile.publicId, workspace)
            saveRemoteEncryptedSession(profile, bundle)
            return profile to workspace
        }

        val publicId = UuidV7Generator.generate()
        val profile = CustomerProfile(
            publicId = publicId,
            name = name.trim(),
            accountType = accountType,
            documentId = documentId.trim().uppercase(),
            email = emailOrPhone.trim()
        )
        val workspace = PersistedCustomerWorkspace()
        persistWorkspace(publicId, workspace)
        saveEncryptedSession(profile)
        return profile to workspace
    }

    override suspend fun restoreAuthenticatedWorkspace(
        session: AuthSession
    ): Pair<CustomerProfile, PersistedCustomerWorkspace>? {
        if (!session.isAuthenticated || session.userId.isNullOrBlank()) return null

        val accountType = session.accountType?.let { raw ->
            AccountType.entries.firstOrNull { it.name == raw }
        } ?: AccountType.PARTICULAR

        val profile = CustomerProfile(
            publicId = session.userId,
            name = session.customerName ?: "Cliente Karsys",
            accountType = accountType,
            documentId = session.documentId ?: "V-00000000",
            email = session.email ?: "",
            demoKey = session.demoProfileKey,
            partnerId = session.partnerId,
            userNumericId = session.userNumericId,
            username = session.username
        )

        val remote = remoteDataSource
        if (remote != null && !session.accessToken.isNullOrBlank() && !session.accessToken.startsWith("karsys_jwt_")) {
            val baseUrl = getServerBaseUrl()
            val refreshed = runCatching {
                loadRemoteWorkspace(remote, baseUrl, session.accessToken, profile)
            }.getOrNull()
            if (refreshed != null) {
                val merged = mergeLocalPendingOrders(profile.publicId, refreshed)
                persistWorkspace(profile.publicId, merged)
                return profile to merged
            }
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
        sessionRepository.clearSession()
    }

    private suspend fun loadRemoteWorkspace(
        remote: KarsysRemoteDataSource,
        baseUrl: String,
        accessToken: String,
        profile: CustomerProfile
    ): PersistedCustomerWorkspace {
        val partnerId = ensurePartnerId(remote, baseUrl, accessToken, profile)
            ?: return PersistedCustomerWorkspace()
        val vehicles = runCatching {
            remote.fetchClientCars(baseUrl, partnerId, accessToken)
        }.getOrDefault(emptyList())
        val orders = runCatching {
            remote.fetchSales(baseUrl, partnerId, accessToken)
        }.getOrDefault(emptyList())
        val repeatHistory = orders.filter { it.lines.isNotEmpty() }.take(10).map { order ->
            RepeatPurchaseRecord(
                id = "rep-${order.publicId.takeLast(8)}",
                dateLabel = order.createdAtLabel,
                vehicleLabel = order.vehicleReference,
                items = order.lines
            )
        }
        return PersistedCustomerWorkspace(
            vehicles = vehicles,
            repeatHistory = repeatHistory,
            orders = orders
        )
    }

    private suspend fun ensurePartnerId(
        remote: KarsysRemoteDataSource,
        baseUrl: String,
        accessToken: String?,
        profile: CustomerProfile
    ): String? {
        if (!profile.partnerId.isNullOrBlank()) return profile.partnerId
        val partner = remote.ensurePartnerForAuthenticatedUser(
            baseUrl = baseUrl,
            accessToken = accessToken.orEmpty(),
            userPublicId = profile.publicId,
            userNumericId = profile.userNumericId,
            name = profile.name,
            taxId = profile.documentId,
            email = profile.email,
            accountType = profile.accountType
        ) ?: return null

        val currentSession = sessionRepository.sessionFlow.first()
        if (currentSession.isAuthenticated && currentSession.partnerId != partner.id) {
            sessionRepository.saveSession(
                currentSession.copy(
                    partnerId = partner.id,
                    documentId = partner.taxId
                )
            )
        }
        return partner.id
    }

    private suspend fun mergeLocalPendingOrders(
        userId: String,
        remoteWorkspace: PersistedCustomerWorkspace
    ): PersistedCustomerWorkspace {
        val local = readWorkspace(userId) ?: return remoteWorkspace
        val remoteIds = remoteWorkspace.orders.map { it.publicId }.toSet()
        val unsyncedLocal = local.orders.filter { it.publicId !in remoteIds && it.backendId == null }
        return if (unsyncedLocal.isEmpty()) {
            remoteWorkspace
        } else {
            remoteWorkspace.copy(orders = unsyncedLocal + remoteWorkspace.orders)
        }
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

    private suspend fun currentAccessTokenOrNull(): String? {
        val token = sessionRepository.sessionFlow.first().accessToken
        return token?.takeIf { !it.startsWith("karsys_jwt_") }
    }

    private fun bundleToProfile(
        bundle: RemoteSessionBundle,
        demoKey: String? = null
    ): CustomerProfile {
        val type = if (bundle.customerCategory == "WORKSHOP_MECHANIC" || bundle.customerCategory == "FLEET") {
            AccountType.WORKSHOP
        } else {
            AccountType.PARTICULAR
        }
        return CustomerProfile(
            publicId = bundle.userPublicId,
            name = bundle.fullName,
            accountType = type,
            documentId = bundle.taxId ?: "V-00000000",
            email = bundle.email,
            demoKey = demoKey,
            partnerId = bundle.partnerId,
            userNumericId = bundle.userNumericId,
            username = bundle.username
        )
    }

    private suspend fun saveRemoteEncryptedSession(
        profile: CustomerProfile,
        bundle: RemoteSessionBundle
    ) {
        sessionRepository.saveSession(
            AuthSession(
                accessToken = bundle.accessToken,
                refreshToken = null,
                userId = profile.publicId,
                expiresAtEpochMillis = System.currentTimeMillis() + bundle.expiresInSeconds * 1000L,
                customerName = profile.name,
                accountType = profile.accountType.name,
                documentId = profile.documentId,
                email = profile.email,
                demoProfileKey = profile.demoKey,
                userNumericId = bundle.userNumericId,
                partnerId = bundle.partnerId ?: profile.partnerId,
                username = bundle.username
            )
        )
    }

    private suspend fun saveEncryptedSession(profile: CustomerProfile) {
        val tokenId = UuidV7Generator.generate()
        sessionRepository.saveSession(
            AuthSession(
                accessToken = "karsys_jwt_$tokenId",
                refreshToken = "karsys_refresh_$tokenId",
                userId = profile.publicId,
                expiresAtEpochMillis = System.currentTimeMillis() + SESSION_DURATION_MILLIS,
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
