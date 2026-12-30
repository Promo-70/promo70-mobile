package com.example.promo70.ui.karsys

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.promo70.data.local.datastore.authSessionDataStore
import com.example.promo70.data.local.datastore.userPreferencesDataStore
import com.example.promo70.data.remote.AndroidNetworkConnectivityObserver
import com.example.promo70.data.remote.KarsysGraphQlClient
import com.example.promo70.data.remote.KarsysRemoteDataSource
import com.example.promo70.data.remote.assistant.KarsysAssistantApi
import com.example.promo70.data.remote.auth.KarsysAuthApi
import com.example.promo70.data.remote.catalog.KarsysCatalogApi
import com.example.promo70.data.remote.catalog.PublicCatalogSource
import com.example.promo70.data.remote.orders.KarsysOrdersApi
import com.example.promo70.data.remote.profile.KarsysProfileApi
import com.example.promo70.data.remote.quotes.KarsysQuotesApi
import com.example.promo70.data.repository.DataStoreSessionRepository
import com.example.promo70.data.repository.DefaultKarsysClientRepository
import com.example.promo70.data.repository.KarsysSyntheticCatalog
import com.example.promo70.model.AccountType
import com.example.promo70.model.AssistantCandidate
import com.example.promo70.model.AssistantInputMode
import com.example.promo70.model.CustomerOrder
import com.example.promo70.model.CustomerOrderStatus
import com.example.promo70.model.DeliveryMode
import com.example.promo70.model.PartCategory
import com.example.promo70.model.PurchaseHistoryItem
import com.example.promo70.ui.karsys.ProfileFormState
import com.example.promo70.ui.karsys.components.AccountProfileModalSheet
import com.example.promo70.ui.karsys.components.ActiveVehicleFilterCard
import com.example.promo70.ui.karsys.components.AddVehicleModalSheet
import com.example.promo70.ui.karsys.components.AssistantModalSheet
import com.example.promo70.ui.karsys.components.AuthModalSheet
import com.example.promo70.ui.karsys.components.CancelOrderModalSheet
import com.example.promo70.ui.karsys.components.CancelRemoteOrderModalSheet
import com.example.promo70.ui.karsys.components.CategoryFilterRow
import com.example.promo70.ui.karsys.components.ConvertQuoteCheckoutModalSheet
import com.example.promo70.ui.karsys.components.DashedEmptyStateCard
import com.example.promo70.ui.karsys.components.FloatingQuickCartBar
import com.example.promo70.ui.karsys.components.KarsysBottomNavigationBar
import com.example.promo70.ui.karsys.components.KarsysBrandHeader
import com.example.promo70.ui.karsys.components.KarsysStatusAndBcvStrip
import androidx.compose.foundation.BorderStroke
import com.example.promo70.ui.karsys.components.OrdersTabContent
import com.example.promo70.ui.karsys.components.PartCatalogCard
import com.example.promo70.ui.karsys.components.PartDetailModalSheet
import com.example.promo70.ui.karsys.components.QuoteDetailModalSheet
import com.example.promo70.ui.karsys.components.QuotesModalSheet
import com.example.promo70.ui.karsys.components.QuickOrderModalSheet
import com.example.promo70.ui.karsys.components.RemoteOrderDetailModalSheet
import com.example.promo70.ui.karsys.components.RepeatOrderDraftModalSheet
import com.example.promo70.ui.karsys.components.RepeatTabContent
import com.example.promo70.ui.karsys.components.SectionCountPill
import com.example.promo70.ui.karsys.components.ServerConfigModalSheet
import com.example.promo70.ui.karsys.components.SyncOrdersDialogOverlay
import com.example.promo70.ui.karsys.components.ToastTone
import com.example.promo70.ui.karsys.components.UnifiedSearchAndAssistantHub
import com.example.promo70.ui.karsys.components.VariantPromptBanner
import com.example.promo70.ui.karsys.components.VehiclePickerModalSheet
import com.example.promo70.ui.karsys.components.VehiclesTabContent
import com.example.promo70.ui.theme.KarsysBlack
import com.example.promo70.ui.theme.KarsysBorderDefault
import com.example.promo70.ui.theme.KarsysBorderSecondary
import com.example.promo70.ui.theme.KarsysBurgundy
import com.example.promo70.ui.theme.KarsysSurfaceApp
import com.example.promo70.ui.theme.KarsysSurfaceSecondarySoft
import com.example.promo70.ui.theme.KarsysTextSecondary
import com.example.promo70.ui.theme.KarsysWhite
import com.example.promo70.ui.theme.Promo70Theme
import kotlinx.coroutines.delay

/**
 * Pantalla raíz Stateful de la aplicación móvil de clientes de Karsys Motriz.
 * Conecta el [KarsysClientViewModel] con los almacenes locales de Jetpack DataStore
 * (`authSessionDataStore` cifrado con Android Keystore y `userPreferencesDataStore`).
 * [presentationMode] queda en falso en el arranque: muestra cuenta, vehículos, pedidos,
 * repetición, asistente y el simulador de conexión. Solo la vista previa del catálogo lo activa.
 */
@Composable
fun KarsysClientScreen(
    modifier: Modifier = Modifier,
    presentationMode: Boolean = false
) {
    val appContext = LocalContext.current.applicationContext
    val viewModel: KarsysClientViewModel = viewModel {
        val sessionRepo = DataStoreSessionRepository(appContext.authSessionDataStore)
        val graphQlClient = KarsysGraphQlClient()
        val clientRepo = DefaultKarsysClientRepository(
            sessionRepository = sessionRepo,
            preferencesDataStore = appContext.userPreferencesDataStore,
            remoteDataSource = KarsysRemoteDataSource(graphQlClient),
            authApi = KarsysAuthApi(graphQlClient),
            profileApi = KarsysProfileApi(graphQlClient),
            catalogApi = KarsysCatalogApi(graphQlClient),
            publicCatalogSource = PublicCatalogSource(graphQlClient),
            quotesApi = KarsysQuotesApi(graphQlClient),
            ordersApi = KarsysOrdersApi(graphQlClient),
            assistantApi = KarsysAssistantApi(graphQlClient)
        )
        val connectivityObserver = AndroidNetworkConnectivityObserver(appContext)
        KarsysClientViewModel(
            repository = clientRepo,
            connectivityFlow = connectivityObserver.isConnectedFlow
        )
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.toastMessage) {
        if (uiState.toastMessage != null) {
            delay(2800L)
            viewModel.dismissToast()
        }
    }

    KarsysClientScreenContent(
        uiState = uiState,
        onAccountHeaderClick = viewModel::onHeaderAccountClick,
        onSelectTab = viewModel::selectTab,
        onOpenVehiclePicker = viewModel::openVehiclePickerModal,
        onApplyQuickFilter = viewModel::applyQuickVehicleFilter,
        onSelectSavedVehicleFilter = viewModel::selectSavedVehicleFilter,
        onClearVehicleFilter = viewModel::clearVehicleFilter,
        onSaveQuickFilterVehicle = viewModel::saveActiveQuickFilterToVehicles,
        onSearchQueryChange = viewModel::updateSearchQuery,
        onClearSearch = viewModel::clearSearchQuery,
        onSelectCategory = viewModel::selectCategory,
        onConfirmPartVariant = viewModel::confirmInlinePartVariant,
        onAddPartToCart = viewModel::addPartToCart,
        onUpdateCartItemQty = viewModel::updateCartItemQuantity,
        onOpenQuickOrderModal = viewModel::openQuickOrderModal,
        onSelectDeliveryMode = viewModel::selectDeliveryMode,
        onSubmitQuickOrder = viewModel::submitQuickOrder,
        onOpenAddVehicle = viewModel::openAddVehicleModal,
        onSaveNewVehicle = viewModel::saveNewVehicle,
        onClearAddVehicleVariantError = viewModel::clearAddVehicleVariantError,
        onClearAddVehicleFieldError = viewModel::clearAddVehicleFieldError,
        onDeleteSavedVehicle = viewModel::deleteSavedVehicle,
        onRepeatPurchase = viewModel::repeatPreviousPurchase,
        onOpenCancelOrder = viewModel::openCancelOrderModal,
        onConfirmCancelOrder = viewModel::confirmOrderCancellation,
        onOpenAuth = { viewModel.openAuthModal() },
        onClearAuthError = viewModel::clearAuthError,
        onClearAuthFieldError = viewModel::clearAuthFieldError,
        onLogin = viewModel::submitLogin,
        onRegister = { name, doc, email, pass ->
            viewModel.submitRegistration(name, doc, email, pass)
        },
        onDemoSignIn = viewModel::signInWithDemoProfile,
        onSignOut = viewModel::signOut,
        onOpenAssistant = viewModel::openAssistantModal,
        onFinishAssistantCapture = viewModel::finishAssistantCaptureAndAnalyze,
        onAddAssistantCandidate = viewModel::addAssistantCandidateToCart,
        onAssistantTextChange = viewModel::updateAssistantText,
        onSubmitAssistantText = viewModel::submitAssistantText,
        onAnswerAssistantClarification = viewModel::answerAssistantClarification,
        onChooseAssistantCandidate = viewModel::chooseAssistantCandidate,
        onGoToSearchFromAssistant = viewModel::goToSearchFromAssistant,
        onCloseModal = viewModel::closeModal,
        onOpenServerConfig = viewModel::openServerConfigModal,
        onSaveServerConfig = viewModel::updateServerUrlAndTest,
        onClearServerUrlError = viewModel::clearServerUrlError,
        onSelectVariantPromptOption = viewModel::resolveVehicleSearchVariantPrompt,
        onDeliveryAddressChange = viewModel::updateDeliveryAddress,
        onRequestQuote = viewModel::requestQuoteForPart,
        onOpenQuotes = viewModel::openQuotes,
        onOpenQuoteDetail = viewModel::openQuoteDetail,
        onConvertQuote = viewModel::openConvertQuoteCheckout,
        onRequoteQuote = viewModel::requoteQuote,
        onDismissRequoteOffer = viewModel::dismissRequoteOffer,
        onSelectQuoteConvertDeliveryMode = viewModel::selectQuoteConvertDeliveryMode,
        onQuoteConvertAddressChange = viewModel::updateQuoteConvertDeliveryAddress,
        onQuoteConvertReceiverChange = viewModel::updateQuoteConvertAuthorizedReceiver,
        onConfirmQuoteConvert = viewModel::submitConvertQuoteCheckout,
        onRefreshRemoteOrders = { viewModel.refreshRemoteOrders(silent = false) },
        onSelectRemoteOrderFilter = viewModel::selectRemoteOrderStatusFilter,
        onOpenRemoteOrderDetail = viewModel::openRemoteOrderDetail,
        onLoadReceiptForOpenOrder = viewModel::loadReceiptForOpenOrder,
        onOpenCancelRemoteOrder = viewModel::openCancelRemoteOrderModal,
        onConfirmCancelRemoteOrder = viewModel::confirmRemoteOrderCancellation,
        onRefreshRemoteHistory = { viewModel.refreshRemotePurchaseHistory(silent = false) },
        onOpenRepeatPurchaseDraft = viewModel::openRepeatPurchaseDraft,
        onOpenRepeatOrderDraft = viewModel::openRepeatOrderDraft,
        onUpdateRepeatDraftLineQty = viewModel::updateRepeatDraftLineQuantity,
        onSelectRepeatDraftDeliveryMode = viewModel::selectRepeatDraftDeliveryMode,
        onRepeatDraftAddressChange = viewModel::updateRepeatDraftDeliveryAddress,
        onRepeatDraftReceiverChange = viewModel::updateRepeatDraftAuthorizedReceiver,
        onConfirmRepeatOrderDraft = viewModel::submitRepeatOrderDraft,
        onClearAllFilters = viewModel::clearAllFilters,
        onOpenPartDetail = viewModel::openPartDetailModal,
        onUpdatePartPriceQuantity = viewModel::updatePartPriceQuantity,
        onSelectVehicleBrand = viewModel::selectVehicleBrand,
        onSelectVehicleModel = viewModel::selectVehicleModel,
        onSelectVehicleYear = viewModel::selectVehicleYear,
        onApplySelectedVehicle = viewModel::applySelectedVehicle,
        onResendVerification = viewModel::resendVerificationEmail,
        onRequestPasswordReset = viewModel::requestPasswordReset,
        onSignOutEverywhere = viewModel::signOutEverywhere,
        onStartProfileEdit = viewModel::startProfileEdit,
        onProfileFormChange = viewModel::updateProfileForm,
        onSaveProfile = viewModel::saveProfile,
        onCancelProfileEdit = viewModel::cancelProfileEdit,
        presentationMode = presentationMode,
        modifier = modifier
    )
}

/**
 * Pantalla Stateless desacoplada para garantizar testeabilidad de UI y Previews en Android Studio.
 */
@Composable
fun KarsysClientScreenContent(
    uiState: KarsysClientUiState,
    onAccountHeaderClick: () -> Unit,
    onSelectTab: (KarsysBottomTab) -> Unit,
    onOpenVehiclePicker: () -> Unit,
    onApplyQuickFilter: (brand: String, model: String, year: Int, variantValue: String) -> Unit,
    onSelectSavedVehicleFilter: (String) -> Unit,
    onClearVehicleFilter: () -> Unit,
    onSaveQuickFilterVehicle: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSelectCategory: (PartCategory) -> Unit,
    onConfirmPartVariant: (partId: String, variantValue: String) -> Unit,
    onAddPartToCart: (String) -> Unit,
    onUpdateCartItemQty: (index: Int, delta: Int) -> Unit,
    onOpenQuickOrderModal: () -> Unit,
    onSelectDeliveryMode: (DeliveryMode) -> Unit,
    onSubmitQuickOrder: () -> Unit,
    onOpenAddVehicle: () -> Unit,
    onSaveNewVehicle: (
        brand: String,
        model: String,
        year: Int,
        variantValue: String,
        alias: String,
        plate: String
    ) -> Unit,
    onClearAddVehicleVariantError: () -> Unit,
    onDeleteSavedVehicle: (String) -> Unit,
    onRepeatPurchase: (String) -> Unit,
    onOpenCancelOrder: (Int) -> Unit,
    onConfirmCancelOrder: (sequenceNumber: Int, reason: String) -> Unit,
    onOpenAuth: () -> Unit,
    onClearAuthError: () -> Unit,
    onLogin: (emailOrPhone: String, password: String) -> Unit,
    onRegister: (
        name: String,
        documentId: String,
        email: String,
        password: String
    ) -> Unit,
    onDemoSignIn: (String) -> Unit,
    onSignOut: () -> Unit,
    onOpenAssistant: (AssistantInputMode) -> Unit,
    onFinishAssistantCapture: () -> Unit,
    onAddAssistantCandidate: (AssistantCandidate) -> Unit,
    onAssistantTextChange: (String) -> Unit = {},
    onSubmitAssistantText: () -> Unit = {},
    onAnswerAssistantClarification: (String) -> Unit = {},
    onChooseAssistantCandidate: (AssistantCandidate) -> Unit = {},
    onGoToSearchFromAssistant: (String) -> Unit = {},
    onCloseModal: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenServerConfig: () -> Unit = {},
    onSaveServerConfig: (String) -> Unit = {},
    onClearServerUrlError: () -> Unit = {},
    onClearAddVehicleFieldError: (String) -> Unit = {},
    onClearAuthFieldError: (String) -> Unit = {},
    onSelectVariantPromptOption: (VariantPromptOption) -> Unit = {},
    onDeliveryAddressChange: (String) -> Unit = {},
    onRequestQuote: (String) -> Unit = {},
    onClearAllFilters: () -> Unit = {},
    onOpenPartDetail: (String) -> Unit = {},
    onUpdatePartPriceQuantity: (Int) -> Unit = {},
    onSelectVehicleBrand: (com.example.promo70.data.remote.catalog.VehicleOptionDto) -> Unit = {},
    onSelectVehicleModel: (com.example.promo70.data.remote.catalog.VehicleOptionDto) -> Unit = {},
    onSelectVehicleYear: (Int) -> Unit = {},
    onApplySelectedVehicle: () -> Unit = {},
    onResendVerification: (String) -> Unit = {},
    onRequestPasswordReset: (String) -> Unit = {},
    onSignOutEverywhere: () -> Unit = {},
    onStartProfileEdit: () -> Unit = {},
    onProfileFormChange: ((ProfileFormState) -> ProfileFormState) -> Unit = {},
    onSaveProfile: () -> Unit = {},
    onCancelProfileEdit: () -> Unit = {},
    onOpenQuotes: () -> Unit = {},
    onOpenQuoteDetail: (String) -> Unit = {},
    onConvertQuote: (String) -> Unit = {},
    onRequoteQuote: (String) -> Unit = {},
    onDismissRequoteOffer: () -> Unit = {},
    onSelectQuoteConvertDeliveryMode: (DeliveryMode) -> Unit = {},
    onQuoteConvertAddressChange: (String) -> Unit = {},
    onQuoteConvertReceiverChange: (String) -> Unit = {},
    onConfirmQuoteConvert: () -> Unit = {},
    onRefreshRemoteOrders: () -> Unit = {},
    onSelectRemoteOrderFilter: (CustomerOrderStatus?) -> Unit = {},
    onOpenRemoteOrderDetail: (String) -> Unit = {},
    onLoadReceiptForOpenOrder: (String) -> Unit = {},
    onOpenCancelRemoteOrder: (publicId: String, orderNumber: String) -> Unit = { _, _ -> },
    onConfirmCancelRemoteOrder: (String) -> Unit = {},
    onRefreshRemoteHistory: () -> Unit = {},
    onOpenRepeatPurchaseDraft: (PurchaseHistoryItem) -> Unit = {},
    onOpenRepeatOrderDraft: (CustomerOrder) -> Unit = {},
    onUpdateRepeatDraftLineQty: (productId: String, delta: Int) -> Unit = { _, _ -> },
    onSelectRepeatDraftDeliveryMode: (DeliveryMode) -> Unit = {},
    onRepeatDraftAddressChange: (String) -> Unit = {},
    onRepeatDraftReceiverChange: (String) -> Unit = {},
    onConfirmRepeatOrderDraft: () -> Unit = {},
    presentationMode: Boolean = false
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = KarsysSurfaceApp,
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                KarsysBrandHeader(
                    customer = uiState.customer,
                    onAccountClick = onAccountHeaderClick,
                    showAccountAction = !presentationMode
                )
                KarsysStatusAndBcvStrip(
                    isOffline = uiState.isOffline,
                    bcvRate = uiState.currentBcvRate,
                    rateDateLabel = uiState.rateEffectiveDateLabel,
                    rateFromCache = uiState.rateFromCache,
                    serverReachable = uiState.serverReachable,
                    lastSyncedAtLabel = uiState.lastSyncedAtLabel,
                    onStatusClick = onOpenServerConfig,
                    isInteractive = !presentationMode
                )
            }
        },
        bottomBar = {
            if (!presentationMode) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    AnimatedVisibility(
                        visible = uiState.totalCartQuantity > 0,
                        enter = slideInVertically { it / 2 } + fadeIn(),
                        exit = slideOutVertically { it / 2 } + fadeOut()
                    ) {
                        FloatingQuickCartBar(
                            totalQuantity = uiState.totalCartQuantity,
                            formattedTotalUsd = uiState.formattedTotalCartUsd,
                            formattedTotalVes = uiState.formattedTotalCartVes,
                            onOpenCart = onOpenQuickOrderModal
                        )
                    }

                    KarsysBottomNavigationBar(
                        activeTab = uiState.activeTab,
                        ordersAttentionCount = uiState.ordersAttentionCount,
                        onSelectTab = onSelectTab
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val activeTab = if (presentationMode) KarsysBottomTab.CATALOG else uiState.activeTab
            when (activeTab) {
                KarsysBottomTab.CATALOG -> {
                    CatalogTabList(
                        uiState = uiState,
                        presentationMode = presentationMode,
                        onOpenVehiclePicker = onOpenVehiclePicker,
                        onClearVehicleFilter = onClearVehicleFilter,
                        onSaveQuickFilterVehicle = onSaveQuickFilterVehicle,
                        onSearchQueryChange = onSearchQueryChange,
                        onClearSearch = onClearSearch,
                        onOpenAssistant = onOpenAssistant,
                        onSelectCategory = onSelectCategory,
                        onConfirmPartVariant = onConfirmPartVariant,
                        onAddPartToCart = onAddPartToCart,
                        onUpdateCartItemQty = onUpdateCartItemQty,
                        onSelectVariantPromptOption = onSelectVariantPromptOption,
                        onRequestQuote = onRequestQuote,
                        onClearAllFilters = onClearAllFilters,
                        onOpenPartDetail = onOpenPartDetail
                    )
                }
                KarsysBottomTab.VEHICLES -> {
                    VehiclesTabContent(
                        uiState = uiState,
                        onOpenAuth = onOpenAuth,
                        onBackToCatalog = { onSelectTab(KarsysBottomTab.CATALOG) },
                        onOpenAddVehicle = onOpenAddVehicle,
                        onUseVehicleFilter = onSelectSavedVehicleFilter,
                        onDeleteVehicle = onDeleteSavedVehicle
                    )
                }
                KarsysBottomTab.REPEAT -> {
                    RepeatTabContent(
                        uiState = uiState,
                        onOpenAuth = onOpenAuth,
                        onRepeatPurchase = onRepeatPurchase,
                        onRefreshRemoteHistory = onRefreshRemoteHistory,
                        onOpenRepeatPurchaseDraft = onOpenRepeatPurchaseDraft
                    )
                }
                KarsysBottomTab.ORDERS -> {
                    OrdersTabContent(
                        uiState = uiState,
                        onOpenAuth = onOpenAuth,
                        onOpenCartCheckout = onOpenQuickOrderModal,
                        onCancelOrder = onOpenCancelOrder,
                        onRefreshRemoteOrders = onRefreshRemoteOrders,
                        onSelectRemoteOrderFilter = onSelectRemoteOrderFilter,
                        onOpenRemoteOrderDetail = onOpenRemoteOrderDetail,
                        onCancelRemoteOrder = onOpenCancelRemoteOrder
                    )
                }
            }

            // Toast flotante superior
            AnimatedVisibility(
                visible = uiState.toastMessage != null,
                enter = fadeIn() + slideInVertically { -it / 2 },
                exit = fadeOut() + slideOutVertically { -it / 2 },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                val isErrorToast = uiState.toastTone == ToastTone.ERROR
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isErrorToast) KarsysBurgundy else KarsysBlack.copy(alpha = 0.94f),
                    border = if (isErrorToast) BorderStroke(1.dp, KarsysBorderSecondary) else null,
                    shadowElevation = 8.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.toastMessage.orEmpty(),
                        color = KarsysWhite,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }

    if (!presentationMode && uiState.isSyncingOrders) {
        SyncOrdersDialogOverlay()
    }

    when (val modal = uiState.activeModal) {
        KarsysActiveModal.None -> Unit
        KarsysActiveModal.VehiclePicker -> {
            VehiclePickerModalSheet(
                uiState = uiState,
                onDismiss = onCloseModal,
                onApplyQuickFilter = onApplyQuickFilter,
                onPickSavedVehicle = onSelectSavedVehicleFilter,
                onResetFilter = onClearVehicleFilter,
                allowSavedVehicles = !presentationMode,
                onSelectBrand = onSelectVehicleBrand,
                onSelectModel = onSelectVehicleModel,
                onSelectYear = onSelectVehicleYear,
                onApplySelectedVehicle = onApplySelectedVehicle
            )
        }
        is KarsysActiveModal.PartDetail -> {
            val part = uiState.findPartById(modal.partId)
            if (part != null) {
                PartDetailModalSheet(
                    part = part,
                    bcvRate = uiState.currentBcvRate,
                    partPrice = uiState.partPrice,
                    onQuantityChange = onUpdatePartPriceQuantity,
                    isOffline = uiState.isOffline,
                    compatibilityStatus = uiState.evaluatePartCompatibility(part),
                    activeVehicleLabel = uiState.activeVehicleFilter?.fullReferenceLabel,
                    onSelectVehicle = onOpenVehiclePicker,
                    onDismiss = onCloseModal,
                    quotesEnabled = uiState.quotesEnabled,
                    onRequestQuote = { onRequestQuote(part.id) },
                    onAddToCart = { onAddPartToCart(part.id) }
                )
            }
        }
        KarsysActiveModal.AddVehicle -> {
            if (!presentationMode) {
                AddVehicleModalSheet(
                    variantError = uiState.addVehicleVariantError,
                    onClearVariantError = onClearAddVehicleVariantError,
                    onDismiss = onCloseModal,
                    onSaveVehicle = onSaveNewVehicle,
                    vehicleCatalog = uiState.vehicleCatalog,
                    fieldErrors = uiState.addVehicleFieldErrors,
                    onClearFieldError = onClearAddVehicleFieldError
                )
            }
        }
        KarsysActiveModal.QuickOrder -> {
            if (!presentationMode) {
                QuickOrderModalSheet(
                    uiState = uiState,
                    onDismiss = onCloseModal,
                    onUpdateItemQty = onUpdateCartItemQty,
                    onSelectDeliveryMode = onSelectDeliveryMode,
                    onSubmitOrder = onSubmitQuickOrder,
                    onDeliveryAddressChange = onDeliveryAddressChange
                )
            }
        }
        is KarsysActiveModal.Auth -> {
            if (!presentationMode) {
                AuthModalSheet(
                    modalState = modal,
                    isOffline = uiState.isOffline,
                    errorMessage = uiState.authErrorMessage,
                    onClearError = onClearAuthError,
                    onDismiss = onCloseModal,
                    onLogin = onLogin,
                    onRegister = onRegister,
                    onDemoSignIn = onDemoSignIn,
                    authNotice = uiState.authNotice,
                    onResendVerification = onResendVerification,
                    onRequestPasswordReset = onRequestPasswordReset,
                    fieldErrors = uiState.authFieldErrors,
                    onClearFieldError = onClearAuthFieldError
                )
            }
        }
        KarsysActiveModal.AccountProfile -> {
            if (!presentationMode) {
                AccountProfileModalSheet(
                    uiState = uiState,
                    onDismiss = onCloseModal,
                    onSignOut = onSignOut,
                    onSignOutEverywhere = onSignOutEverywhere,
                    onStartProfileEdit = onStartProfileEdit,
                    onProfileFormChange = onProfileFormChange,
                    onSaveProfile = onSaveProfile,
                    onCancelProfileEdit = onCancelProfileEdit,
                    onOpenQuotes = onOpenQuotes
                )
            }
        }
        is KarsysActiveModal.Assistant -> {
            if (!presentationMode) {
                AssistantModalSheet(
                    modalState = modal,
                    partsCatalog = uiState.partsCatalog,
                    bcvRate = uiState.currentBcvRate,
                    onDismiss = onCloseModal,
                    onFinishCapture = onFinishAssistantCapture,
                    onAddCandidate = onAddAssistantCandidate,
                    onTextChange = onAssistantTextChange,
                    onSubmitText = onSubmitAssistantText,
                    onAnswerClarification = onAnswerAssistantClarification,
                    onChooseCandidate = onChooseAssistantCandidate,
                    onGoToSearch = onGoToSearchFromAssistant
                )
            }
        }
        is KarsysActiveModal.CancelOrder -> {
            if (!presentationMode) {
                CancelOrderModalSheet(
                    sequenceNumber = modal.sequenceNumber,
                    onDismiss = onCloseModal,
                    onConfirmCancel = onConfirmCancelOrder
                )
            }
        }
        is KarsysActiveModal.RemoteOrderDetail -> {
            if (!presentationMode) {
                val detailState = uiState.orderDetailState
                if (detailState != null) {
                    RemoteOrderDetailModalSheet(
                        detailState = detailState,
                        isOffline = uiState.isOffline,
                        onDismiss = onCloseModal,
                        onLoadReceipt = onLoadReceiptForOpenOrder,
                        onRepeatOrder = onOpenRepeatOrderDraft,
                        onRequestCancel = onOpenCancelRemoteOrder
                    )
                }
            }
        }
        is KarsysActiveModal.CancelRemoteOrder -> {
            if (!presentationMode) {
                CancelRemoteOrderModalSheet(
                    orderNumber = modal.orderNumber,
                    isCancelling = uiState.remoteOrdersState.busyOrderPublicId == modal.publicId,
                    onDismiss = onCloseModal,
                    onConfirmCancel = { onConfirmCancelRemoteOrder(modal.publicId) }
                )
            }
        }
        KarsysActiveModal.RepeatOrderDraft -> {
            if (!presentationMode) {
                val draftState = uiState.repeatDraftCheckout
                if (draftState != null) {
                    RepeatOrderDraftModalSheet(
                        state = draftState,
                        isOffline = uiState.isOffline,
                        onDismiss = onCloseModal,
                        onUpdateLineQty = onUpdateRepeatDraftLineQty,
                        onSelectDeliveryMode = onSelectRepeatDraftDeliveryMode,
                        onAddressChange = onRepeatDraftAddressChange,
                        onReceiverChange = onRepeatDraftReceiverChange,
                        onConfirmOrder = onConfirmRepeatOrderDraft
                    )
                }
            }
        }
        is KarsysActiveModal.ConvertQuoteCheckout -> {
            if (!presentationMode) {
                val checkoutState = uiState.quoteConvertCheckout
                if (checkoutState != null) {
                    ConvertQuoteCheckoutModalSheet(
                        state = checkoutState,
                        isOffline = uiState.isOffline,
                        onDismiss = onCloseModal,
                        onSelectDeliveryMode = onSelectQuoteConvertDeliveryMode,
                        onAddressChange = onQuoteConvertAddressChange,
                        onReceiverChange = onQuoteConvertReceiverChange,
                        onConfirmConvert = onConfirmQuoteConvert
                    )
                }
            }
        }
        KarsysActiveModal.Quotes -> {
            if (!presentationMode) {
                QuotesModalSheet(
                    quotesState = uiState.quotesState,
                    isOffline = uiState.isOffline,
                    onDismiss = onCloseModal,
                    onOpenQuote = onOpenQuoteDetail,
                    onConvert = onConvertQuote,
                    onRequote = onRequoteQuote,
                    onDismissRequote = onDismissRequoteOffer
                )
            }
        }
        is KarsysActiveModal.QuoteDetail -> {
            if (!presentationMode) {
                QuoteDetailModalSheet(
                    quote = uiState.quotesState.quotes.firstOrNull { it.publicId == modal.publicId },
                    isOffline = uiState.isOffline,
                    busy = uiState.quotesState.busyQuoteId == modal.publicId,
                    onDismiss = onCloseModal,
                    onConvert = onConvertQuote,
                    onRequote = onRequoteQuote
                )
            }
        }
        KarsysActiveModal.ServerConfig -> {
            if (!presentationMode) {
                ServerConfigModalSheet(
                    currentUrl = uiState.serverBaseUrl,
                    isChecking = uiState.isCheckingServer,
                    serverReachable = uiState.serverReachable,
                    onDismiss = onCloseModal,
                    onSaveAndTest = onSaveServerConfig,
                    urlError = uiState.serverUrlError,
                    onClearUrlError = onClearServerUrlError
                )
            }
        }
    }
}

@Composable
private fun CatalogTabList(
    uiState: KarsysClientUiState,
    presentationMode: Boolean,
    onOpenVehiclePicker: () -> Unit,
    onClearVehicleFilter: () -> Unit,
    onSaveQuickFilterVehicle: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onOpenAssistant: (AssistantInputMode) -> Unit,
    onSelectCategory: (PartCategory) -> Unit,
    onConfirmPartVariant: (partId: String, variantValue: String) -> Unit,
    onAddPartToCart: (String) -> Unit,
    onUpdateCartItemQty: (index: Int, delta: Int) -> Unit,
    onSelectVariantPromptOption: (VariantPromptOption) -> Unit,
    onRequestQuote: (String) -> Unit,
    onClearAllFilters: () -> Unit,
    onOpenPartDetail: (String) -> Unit
) {
    val displayedParts = uiState.filteredCatalogParts

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ActiveVehicleFilterCard(
                filter = uiState.activeVehicleFilter,
                savedVehiclesCount = uiState.savedVehicles.size,
                isAuthenticated = !uiState.isGuest,
                onOpenPicker = onOpenVehiclePicker,
                onClearFilter = onClearVehicleFilter,
                onSaveQuickFilter = onSaveQuickFilterVehicle,
                presentationMode = presentationMode
            )
        }

        item {
            UnifiedSearchAndAssistantHub(
                searchQuery = uiState.searchQuery,
                isOffline = uiState.isOffline,
                onSearchQueryChange = onSearchQueryChange,
                onClearSearch = onClearSearch,
                onOpenAssistant = onOpenAssistant,
                showAssistantControls = !presentationMode
            )
        }

        item {
            CategoryFilterRow(
                selectedCategory = uiState.activeCategory,
                onSelectCategory = onSelectCategory
            )
        }

        val variantPrompt = uiState.pendingVariantPrompt
        if (variantPrompt != null) {
            item {
                VariantPromptBanner(
                    prompt = variantPrompt,
                    onSelectOption = onSelectVariantPromptOption
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = uiState.catalogSectionHeading,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = KarsysBlack,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val hasFilters = uiState.hasAnyActiveFilter
                    Surface(
                        onClick = onClearAllFilters,
                        enabled = hasFilters,
                        shape = RoundedCornerShape(999.dp),
                        color = if (hasFilters) KarsysSurfaceSecondarySoft else KarsysWhite,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (hasFilters) KarsysBorderSecondary else KarsysBorderDefault
                        )
                    ) {
                        Text(
                            text = "Limpiar todo",
                            color = if (hasFilters) KarsysBurgundy else KarsysTextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                    val countLabel = "${displayedParts.size} ${if (displayedParts.size == 1) "producto" else "productos"}"
                    SectionCountPill(text = countLabel)
                }
            }
        }

        if (!uiState.catalogAvailable && !uiState.hasAnyActiveFilter) {
            item {
                DashedEmptyStateCard(
                    message = "Catálogo disponible próximamente. Busca por código o por vehículo."
                )
            }
        } else if (displayedParts.isEmpty()) {
            item {
                DashedEmptyStateCard(
                    message = "No encontramos repuestos con los filtros seleccionados.\nReinicia la búsqueda, el vehículo o la categoría para empezar de nuevo.",
                    actionLabel = "Limpiar todo",
                    onActionClick = onClearAllFilters
                )
            }
        } else {
            items(displayedParts, key = { it.id }) { part ->
                val confirmedVariant = uiState.resolvedVariantForPart(part)
                val cartIndex = uiState.cartItems.indexOfFirst {
                    it.partId == part.id && it.variantLabel == confirmedVariant
                }
                val inCartQty = if (cartIndex >= 0) uiState.cartItems[cartIndex].quantity else 0
                val compatibilityStatus = uiState.evaluatePartCompatibility(part)

                PartCatalogCard(
                    part = part,
                    bcvRate = uiState.currentBcvRate,
                    isOffline = uiState.isOffline,
                    confirmedVariant = confirmedVariant,
                    cartEntryIndex = cartIndex,
                    inCartQuantity = inCartQty,
                    onConfirmVariant = { chosen -> onConfirmPartVariant(part.id, chosen) },
                    onAddToCart = { onAddPartToCart(part.id) },
                    onIncrementCart = { idx -> onUpdateCartItemQty(idx, 1) },
                    onDecrementCart = { idx -> onUpdateCartItemQty(idx, -1) },
                    vehicleCatalog = uiState.vehicleCatalog,
                    onRequestQuote = { onRequestQuote(part.id) },
                    compatibilityStatus = compatibilityStatus,
                    activeVehicleLabel = uiState.activeVehicleFilter?.fullReferenceLabel,
                    showCartActions = !presentationMode,
                    onOpenDetail = { onOpenPartDetail(part.id) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Preview(showBackground = true, widthDp = 396, heightDp = 828)
@Composable
fun KarsysClientCatalogPreview() {
    Promo70Theme(darkTheme = false) {
        KarsysClientScreenContent(
            uiState = KarsysClientUiState(
                partsCatalog = KarsysSyntheticCatalog.partsCatalog
            ),
            onAccountHeaderClick = {},
            onSelectTab = {},
            onOpenVehiclePicker = {},
            onApplyQuickFilter = { _, _, _, _ -> },
            onSelectSavedVehicleFilter = {},
            onClearVehicleFilter = {},
            onSaveQuickFilterVehicle = {},
            onSearchQueryChange = {},
            onClearSearch = {},
            onSelectCategory = {},
            onConfirmPartVariant = { _, _ -> },
            onAddPartToCart = {},
            onUpdateCartItemQty = { _, _ -> },
            onOpenQuickOrderModal = {},
            onSelectDeliveryMode = {},
            onSubmitQuickOrder = {},
            onOpenAddVehicle = {},
            onSaveNewVehicle = { _, _, _, _, _, _ -> },
            onClearAddVehicleVariantError = {},
            onDeleteSavedVehicle = {},
            onRepeatPurchase = {},
            onOpenCancelOrder = {},
            onConfirmCancelOrder = { _, _ -> },
            onOpenAuth = {},
            onClearAuthError = {},
            onLogin = { _, _ -> },
            onRegister = { _, _, _, _ -> },
            onDemoSignIn = {},
            onSignOut = {},
            onOpenAssistant = {},
            onFinishAssistantCapture = {},
            onAddAssistantCandidate = {},
            onCloseModal = {},
            presentationMode = true
        )
    }
}
