package com.example.promo70.ui.karsys

import com.example.promo70.data.remote.KarsysGraphQlException
import com.example.promo70.data.remote.KarsysNetworkException
import com.example.promo70.data.repository.DefaultKarsysClientRepository
import com.example.promo70.data.repository.InMemorySessionRepository
import com.example.promo70.data.repository.KarsysClientRepository
import com.example.promo70.data.repository.PersistedCustomerWorkspace
import com.example.promo70.domain.KarsysErrorMapper
import com.example.promo70.domain.KarsysFormValidators
import com.example.promo70.model.AuthSession
import com.example.promo70.model.CustomerProfile
import com.example.promo70.model.OrderSyncStatus
import com.example.promo70.model.RegistrationOutcome
import com.example.promo70.ui.karsys.components.ToastTone
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class KarsysClientViewModelAuthTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Repositorio falso: delega en el local y permite forzar respuestas de autenticación. */
    private class FakeAuthRepository(
        private val delegate: DefaultKarsysClientRepository =
            DefaultKarsysClientRepository(sessionRepository = InMemorySessionRepository())
    ) : KarsysClientRepository by delegate {
        var loginError: Exception? = null
        val expiredEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val resetRequests = mutableListOf<String>()
        val resendRequests = mutableListOf<String>()
        var remoteOrderCalls = 0

        override val sessionExpired: Flow<Unit> = expiredEvents

        override suspend fun signInWithCredentials(
            emailOrPhone: String,
            password: String
        ): Pair<CustomerProfile, PersistedCustomerWorkspace> {
            loginError?.let { throw it }
            return delegate.signInWithCredentials(emailOrPhone, password)
        }

        override suspend fun registerAccount(
            name: String,
            documentId: String,
            email: String,
            password: String,
            username: String
        ): RegistrationOutcome = RegistrationOutcome(email = email.lowercase(), verificationSent = true)

        override suspend fun resendVerificationEmail(email: String): Result<Unit> {
            resendRequests += email
            return Result.success(Unit)
        }

        override suspend fun requestPasswordReset(email: String): Result<Unit> {
            resetRequests += email
            return Result.success(Unit)
        }

        override suspend fun fetchRemoteBootstrap() = Result.failure<Nothing>(IllegalStateException("sin red"))
    }

    private fun createViewModel(repository: KarsysClientRepository) = KarsysClientViewModel(
        repository = repository,
        assistantAnalyzeDelayMillis = 0L,
        searchDebounceMillis = 0L,
        timeZone = TimeZone.getTimeZone("America/Caracas")
    )

    @Test
    fun register_showsVerificationNotice_andStaysGuest() = runTest {
        val viewModel = createViewModel(FakeAuthRepository())
        viewModel.openAuthModal(initialTab = AuthSheetTab.REGISTER)

        viewModel.submitRegistration("Ana Pérez", "V12345678", "Ana@Example.test", "clave-segura-1")

        val state = viewModel.uiState.value
        assertTrue(state.isGuest)
        assertEquals(AuthNotice.VerificationPending("ana@example.test", true), state.authNotice)
    }

    @Test
    fun login_emailNotVerified_showsVerificationNotice() = runTest {
        val repo = FakeAuthRepository().apply {
            loginError = KarsysGraphQlException("Confirma tu correo antes de iniciar sesión.", code = "EMAIL_NOT_VERIFIED")
        }
        val viewModel = createViewModel(repo)
        viewModel.openAuthModal()

        viewModel.submitLogin("ana@example.test", "clave-segura-1")

        val state = viewModel.uiState.value
        assertTrue(state.isGuest)
        assertEquals(AuthNotice.VerificationPending("ana@example.test", true), state.authNotice)
        assertTrue(state.authErrorMessage.orEmpty().contains("Confirma tu correo"))

        viewModel.resendVerificationEmail("ana@example.test")
        assertEquals(listOf("ana@example.test"), repo.resendRequests)
        assertEquals(
            "Si la cuenta existe y no está confirmada, te enviamos un nuevo enlace.",
            viewModel.uiState.value.toastMessage
        )
    }

    @Test
    fun login_accountLocked_showsLocalTime() = runTest {
        val repo = FakeAuthRepository().apply {
            loginError = KarsysGraphQlException(
                "Cuenta bloqueada",
                code = "ACCOUNT_LOCKED",
                lockedUntil = "2026-12-22T18:30:00.000Z"
            )
        }
        val viewModel = createViewModel(repo)
        viewModel.openAuthModal()

        viewModel.submitLogin("ana@example.test", "clave-segura-1")

        assertEquals(
            "Cuenta bloqueada por intentos fallidos hasta las 14:30.",
            viewModel.uiState.value.authErrorMessage
        )
    }

    @Test
    fun forgotPassword_showsResetNotice() = runTest {
        val repo = FakeAuthRepository()
        val viewModel = createViewModel(repo)
        viewModel.openAuthModal(initialTab = AuthSheetTab.FORGOT_PASSWORD)

        viewModel.requestPasswordReset(" ana@example.test ")

        assertEquals(listOf("ana@example.test"), repo.resetRequests)
        assertEquals(AuthNotice.PasswordResetSent("ana@example.test"), viewModel.uiState.value.authNotice)
    }

    @Test
    fun sessionExpired_returnsToGuestWithToast() = runTest {
        val repo = FakeAuthRepository()
        val viewModel = createViewModel(repo)
        viewModel.submitLogin("maria@karsys.com", "clave-segura-1")
        assertTrue(!viewModel.uiState.value.isGuest)

        repo.expiredEvents.tryEmit(Unit)

        assertTrue(viewModel.uiState.value.isGuest)
        assertEquals("Tu sesión expiró. Inicia sesión de nuevo.", viewModel.uiState.value.toastMessage)
    }

    @Test
    fun restore_sessionRejected_endsAsGuestWithToast() = runTest {
        val storedSession = AuthSession(accessToken = "a1", refreshToken = "r1", userId = "019b-user", customerName = "Ana")
        val repo = object : KarsysClientRepository by FakeAuthRepository(
            DefaultKarsysClientRepository(sessionRepository = InMemorySessionRepository(storedSession))
        ) {
            override suspend fun restoreAuthenticatedWorkspace(session: AuthSession) = null
        }

        val viewModel = createViewModel(repo)

        assertTrue(viewModel.uiState.value.isGuest)
        assertEquals("Tu sesión expiró. Inicia sesión de nuevo.", viewModel.uiState.value.toastMessage)
    }

    @Test
    fun login_emailNotVerifiedWithUsername_requiresEmailForResend() = runTest {
        val repo = FakeAuthRepository().apply {
            loginError = KarsysGraphQlException("Confirma tu correo antes de iniciar sesión.", code = "EMAIL_NOT_VERIFIED")
        }
        val viewModel = createViewModel(repo)
        viewModel.openAuthModal()

        viewModel.submitLogin("ana.perez", "clave-segura-1")
        assertEquals(AuthNotice.VerificationPending("", true), viewModel.uiState.value.authNotice)

        viewModel.resendVerificationEmail("ana.perez")
        assertTrue(repo.resendRequests.isEmpty())
        assertEquals(
            "Ingresa un correo electrónico válido.",
            viewModel.uiState.value.authFieldErrors[KarsysFormValidators.FIELD_EMAIL]
        )

        viewModel.resendVerificationEmail("ana@example.test")
        assertEquals(listOf("ana@example.test"), repo.resendRequests)
        assertEquals(ToastTone.SUCCESS, viewModel.uiState.value.toastTone)
    }

    @Test
    fun login_emptyFields_blocksSubmitAndMarksBothFields() = runTest {
        val repo = FakeAuthRepository()
        val viewModel = createViewModel(repo)
        viewModel.openAuthModal()

        viewModel.submitLogin("   ", "")

        val state = viewModel.uiState.value
        assertTrue(state.isGuest)
        assertTrue(state.activeModal is KarsysActiveModal.Auth)
        assertTrue(state.authFieldErrors.containsKey(KarsysFormValidators.FIELD_IDENTIFIER))
        assertTrue(state.authFieldErrors.containsKey(KarsysFormValidators.FIELD_PASSWORD))

        viewModel.clearAuthFieldError(KarsysFormValidators.FIELD_IDENTIFIER)
        assertTrue(!viewModel.uiState.value.authFieldErrors.containsKey(KarsysFormValidators.FIELD_IDENTIFIER))
        assertTrue(viewModel.uiState.value.authFieldErrors.containsKey(KarsysFormValidators.FIELD_PASSWORD))
    }

    @Test
    fun login_backendFieldValidation_mapsErrorDirectlyToField() = runTest {
        val repo = FakeAuthRepository().apply {
            loginError = KarsysGraphQlException(
                message = "El formato del identificador no es válido.",
                code = "VAL-001",
                field = "login",
                reason = "INVALID"
            )
        }
        val viewModel = createViewModel(repo)
        viewModel.openAuthModal()

        viewModel.submitLogin("ana@example.test", "clave-segura-1")

        val state = viewModel.uiState.value
        assertTrue(state.isGuest)
        assertTrue(state.activeModal is KarsysActiveModal.Auth)
        assertEquals(
            "El formato del identificador no es válido.",
            state.authFieldErrors[KarsysFormValidators.FIELD_IDENTIFIER]
        )
    }

    @Test
    fun login_technicalNetworkFailure_showsHomologatedSpanishMessage() = runTest {
        val repo = FakeAuthRepository().apply {
            loginError = KarsysNetworkException(
                "Error HTTP 502 en https://promo70api.example.com/graphql: <html>Bad Gateway</html>"
            )
        }
        val viewModel = createViewModel(repo)
        viewModel.openAuthModal()

        viewModel.submitLogin("ana@example.test", "clave-segura-1")

        val state = viewModel.uiState.value
        assertTrue(state.isGuest)
        assertTrue(state.activeModal is KarsysActiveModal.Auth)
        assertEquals(KarsysErrorMapper.MESSAGE_NETWORK, state.authErrorMessage)
    }

    @Test
    fun login_unauthenticatedWithEnglishOrTechnicalMessage_showsInvalidCredentials() = runTest {
        val repo = FakeAuthRepository().apply {
            loginError = KarsysGraphQlException(
                message = "Invalid credentials",
                code = "UNAUTHENTICATED"
            )
        }
        val viewModel = createViewModel(repo)
        viewModel.openAuthModal()

        viewModel.submitLogin("ana@example.test", "clave-incorrecta")

        val state = viewModel.uiState.value
        assertTrue(state.isGuest)
        assertTrue(state.activeModal is KarsysActiveModal.Auth)
        assertEquals(KarsysErrorMapper.MSG_INVALID_CREDENTIALS, state.authErrorMessage)
        assertTrue(state.authFieldErrors.isEmpty())
    }

    @Test
    fun login_unauthenticatedWithSessionReason_preservesSpecificSessionMessage() = runTest {
        val repo = FakeAuthRepository().apply {
            loginError = KarsysGraphQlException(
                message = "Session idle",
                code = "UNAUTHENTICATED",
                extensionReason = "SESSION_IDLE"
            )
        }
        val viewModel = createViewModel(repo)
        viewModel.openAuthModal()

        viewModel.submitLogin("ana@example.test", "clave-segura-1")

        assertEquals(
            KarsysErrorMapper.MESSAGE_SESSION_IDLE,
            viewModel.uiState.value.authErrorMessage
        )
    }

    @Test
    fun forgotPassword_invalidEmail_blocksRequestAndMarksEmailField() = runTest {
        val repo = FakeAuthRepository()
        val viewModel = createViewModel(repo)
        viewModel.openAuthModal(initialTab = AuthSheetTab.FORGOT_PASSWORD)

        viewModel.requestPasswordReset("correo-invalido")

        assertTrue(repo.resetRequests.isEmpty())
        assertEquals(
            "Ingresa un correo electrónico válido.",
            viewModel.uiState.value.authFieldErrors[KarsysFormValidators.FIELD_EMAIL]
        )
    }

    @Test
    fun checkout_keepsOrderPendingWithoutRemoteCall() = runTest {
        val repo = FakeAuthRepository()
        val viewModel = createViewModel(repo)
        viewModel.submitLogin("maria@karsys.com", "clave-segura-1")
        viewModel.addPartToCart("p-elantra-2")

        viewModel.submitQuickOrder()

        val order = viewModel.uiState.value.orders.first()
        assertEquals(OrderSyncStatus.PENDING_OFFLINE, order.status)
        assertEquals(
            "Pendiente · se enviará cuando los pedidos en línea estén disponibles",
            order.status.displayLabel
        )
        assertEquals(0, repo.remoteOrderCalls)
    }
}
