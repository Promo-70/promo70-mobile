package com.example.promo70.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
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

/**
 * Contrato del repositorio principal del prototipo móvil de clientes Karsys.
 */
interface KarsysClientRepository {
    val sessionFlow: Flow<AuthSession>

    fun getPartsCatalog(): List<PartItem>
    fun getVehicleCatalog(): List<VehicleModelSpec>
    fun queryAssistant(mode: AssistantInputMode): AssistantQueryResponse

    suspend fun signInDemoAccount(demoKey: String): Pair<CustomerProfile, PersistedCustomerWorkspace>
    suspend fun signInWithCredentials(emailOrPhone: String): Pair<CustomerProfile, PersistedCustomerWorkspace>
    suspend fun registerAccount(
        name: String,
        documentId: String,
        emailOrPhone: String,
        accountType: AccountType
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
        expiresAtEpochMillis: Long?
    ) {
        state.value = state.value.copy(
            accessToken = accessToken,
            refreshToken = refreshToken ?: state.value.refreshToken,
            expiresAtEpochMillis = expiresAtEpochMillis ?: state.value.expiresAtEpochMillis
        )
    }

    override suspend fun clearSession() {
        state.value = AuthSession()
    }
}

/**
 * Implementación de [KarsysClientRepository] que integra:
 * - [SessionRepository] (Jetpack DataStore cifrado con Android Keystore para credenciales/tokens)
 * - [Preferences] DataStore opcional para persistir vehículos y cola offline local del cliente.
 */
class DefaultKarsysClientRepository(
    private val sessionRepository: SessionRepository = InMemorySessionRepository(),
    private val preferencesDataStore: DataStore<Preferences>? = null
) : KarsysClientRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val inMemoryWorkspaces = mutableMapOf<String, PersistedCustomerWorkspace>()

    override val sessionFlow: Flow<AuthSession> = sessionRepository.sessionFlow

    override fun getPartsCatalog(): List<PartItem> = KarsysSyntheticCatalog.partsCatalog

    override fun getVehicleCatalog(): List<VehicleModelSpec> = KarsysSyntheticCatalog.vehicleCatalog

    override fun queryAssistant(mode: AssistantInputMode): AssistantQueryResponse {
        return when (mode) {
            AssistantInputMode.VOICE -> KarsysSyntheticCatalog.buildVoiceAssistantResponse()
            AssistantInputMode.PHOTO -> KarsysSyntheticCatalog.buildPhotoAssistantResponse()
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
        emailOrPhone: String
    ): Pair<CustomerProfile, PersistedCustomerWorkspace> {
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
        accountType: AccountType
    ): Pair<CustomerProfile, PersistedCustomerWorkspace> {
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
            demoKey = session.demoProfileKey
        )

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
                demoProfileKey = profile.demoKey
            )
        )
    }

    companion object {
        private const val SESSION_DURATION_MILLIS = 7L * 24L * 60L * 60L * 1000L
    }
}
