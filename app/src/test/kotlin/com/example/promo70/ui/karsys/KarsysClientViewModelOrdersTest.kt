package com.example.promo70.ui.karsys

import com.example.promo70.data.remote.KarsysGraphQlException
import com.example.promo70.data.remote.KarsysNetworkException
import com.example.promo70.data.remote.orders.OrderLineInputRequest
import com.example.promo70.data.remote.orders.PlaceOrderRequest
import com.example.promo70.data.repository.DefaultKarsysClientRepository
import com.example.promo70.data.repository.InMemorySessionRepository
import com.example.promo70.data.repository.KarsysClientRepository
import com.example.promo70.domain.KarsysFormValidators
import com.example.promo70.domain.UuidV7Generator
import com.example.promo70.model.CustomerOrder
import com.example.promo70.model.CustomerOrderLine
import com.example.promo70.model.CustomerOrderPaymentStatus
import com.example.promo70.model.CustomerOrderStatus
import com.example.promo70.model.CustomerOrderTimelineEvent
import com.example.promo70.model.CustomerOrdersSnapshot
import com.example.promo70.model.CustomerReceipt
import com.example.promo70.model.DeliveryMode
import com.example.promo70.model.OrderDraft
import com.example.promo70.model.OrderDraftLine
import com.example.promo70.model.OrderDraftRate
import com.example.promo70.model.PlacedOrderSummary
import com.example.promo70.model.PurchaseHistoryItem
import com.example.promo70.model.PurchaseHistorySnapshot
import com.example.promo70.model.Quote
import com.example.promo70.model.QuoteStatus
import com.example.promo70.model.QuotesSnapshot
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class KarsysClientViewModelOrdersTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeOrdersRepository(
        private val delegate: DefaultKarsysClientRepository =
            DefaultKarsysClientRepository(sessionRepository = InMemorySessionRepository())
    ) : KarsysClientRepository by delegate {
        var orders: List<CustomerOrder> = listOf(sampleOrder())
        var purchaseHistory: List<PurchaseHistoryItem> = listOf(sampleHistoryItem())
        var quotes: List<Quote> = listOf(sampleQuote())
        var receiptResult: Result<CustomerReceipt> = Result.success(
            CustomerReceipt(
                publicId = "inv-1",
                documentNumber = "FC-000010",
                type = "FC",
                issueDate = "2026-12-30T15:00:00.000Z",
                exchangeRateVes = "950.000000",
                totalUsd = "116.00",
                totalVes = "110200.00",
                lines = emptyList()
            )
        )
        var draftInStock: Boolean = true
        var placeOrderResponses: ArrayDeque<Result<PlacedOrderSummary>> = ArrayDeque()
        val placeOrderCalls = mutableListOf<PlaceOrderRequest>()
        val draftCalls = mutableListOf<List<OrderLineInputRequest>>()

        override suspend fun fetchRemoteBootstrap() = Result.failure<Nothing>(IllegalStateException("sin red"))

        override suspend fun loadMyOrders(status: String?): Result<CustomerOrdersSnapshot> = Result.success(
            CustomerOrdersSnapshot(orders = orders, updatedAtEpochMillis = 1_700_000_000_000L, fromCache = false)
        )

        override suspend fun loadMyOrder(publicId: String): Result<CustomerOrder> {
            val found = orders.firstOrNull { it.publicId == publicId }
                ?: return Result.failure(IllegalArgumentException("No encontrado"))
            return Result.success(found)
        }

        override suspend fun cancelMyOrder(publicId: String): Result<CustomerOrder> {
            val updated = orders.first { it.publicId == publicId }.copy(status = CustomerOrderStatus.CANCELLED)
            orders = orders.map { if (it.publicId == publicId) updated else it }
            return Result.success(updated)
        }

        override suspend fun loadMyReceipt(salePublicId: String): Result<CustomerReceipt> = receiptResult

        override suspend fun loadMyPurchaseHistory(): Result<PurchaseHistorySnapshot> = Result.success(
            PurchaseHistorySnapshot(
                items = purchaseHistory,
                updatedAtEpochMillis = 1_700_000_000_000L,
                fromCache = false
            )
        )

        override suspend fun loadOrderDraft(lines: List<OrderLineInputRequest>): Result<OrderDraft> {
            draftCalls += lines
            return Result.success(
                OrderDraft(
                    lines = lines.map { line ->
                        OrderDraftLine(
                            productId = line.productId,
                            internalSku = "BRK-001",
                            name = "Pastillas de freno Corolla",
                            qty = line.quantity,
                            inStock = draftInStock,
                            unitPriceUsd = "50.00",
                            unitPriceVes = "47500.00",
                            subtotalUsd = "100.00",
                            subtotalVes = "95000.00",
                            taxPct = "16",
                            taxAmountUsd = "16.00",
                            taxAmountVes = "15200.00"
                        )
                    },
                    omittedProductIds = emptyList(),
                    subtotalUsd = "100.00",
                    taxTotalUsd = "16.00",
                    taxTotalVes = "15200.00",
                    totalUsd = "116.00",
                    totalVes = "110200.00",
                    rate = OrderDraftRate("950.000000", "2026-12-30", "2026-12-30T08:00:00.000Z")
                )
            )
        }

        override suspend fun placeOrder(request: PlaceOrderRequest): Result<PlacedOrderSummary> {
            placeOrderCalls += request
            return if (placeOrderResponses.isNotEmpty()) {
                placeOrderResponses.removeFirst()
            } else {
                Result.success(
                    PlacedOrderSummary(
                        publicId = request.publicId ?: "019b0000-0000-7000-8000-000000009999",
                        orderNumber = "VTA-2026-0099",
                        deliveryType = request.deliveryMode,
                        exchangeRateVes = "950.000000",
                        subtotalUsd = "100.00",
                        taxTotalUsd = "16.00",
                        taxTotalVes = "15200.00",
                        totalUsd = "116.00",
                        totalVes = "110200.00"
                    )
                )
            }
        }

        override suspend fun loadMyQuotes(): Result<QuotesSnapshot> = Result.success(
            QuotesSnapshot(quotes = quotes, updatedAtEpochMillis = 1_700_000_000_000L, fromCache = false)
        )
    }

    private fun createViewModel(repo: FakeOrdersRepository): KarsysClientViewModel {
        val vm = KarsysClientViewModel(
            repository = repo,
            assistantAnalyzeDelayMillis = 0L,
            searchDebounceMillis = 0L,
            timeZone = TimeZone.getTimeZone("UTC"),
            quotesEnabled = true
        )
        vm.signInWithDemoProfile("owner")
        return vm
    }

    @Test
    fun ordersFlow_loadsFiltersOpensDetailLoadsReceiptAndCancels() = runTest {
        val repo = FakeOrdersRepository()
        val vm = createViewModel(repo)

        assertEquals(1, vm.uiState.value.remoteOrdersState.orders.size)
        vm.selectRemoteOrderStatusFilter(CustomerOrderStatus.SENT)
        assertEquals(0, vm.uiState.value.remoteOrdersState.filteredOrders.size)
        vm.selectRemoteOrderStatusFilter(CustomerOrderStatus.RECEIVED)
        assertEquals(1, vm.uiState.value.remoteOrdersState.filteredOrders.size)

        vm.openRemoteOrderDetail(ORDER_ID)
        assertEquals(KarsysActiveModal.RemoteOrderDetail(ORDER_ID), vm.uiState.value.activeModal)
        assertEquals("VTA-2026-0001", vm.uiState.value.orderDetailState?.order?.orderNumber)

        vm.loadReceiptForOpenOrder(ORDER_ID)
        assertEquals("FC-000010", vm.uiState.value.orderDetailState?.receipt?.documentNumber)

        vm.openCancelRemoteOrderModal(ORDER_ID, "VTA-2026-0001")
        vm.confirmRemoteOrderCancellation(ORDER_ID)

        assertEquals(CustomerOrderStatus.CANCELLED, vm.uiState.value.remoteOrdersState.orders.first().status)
        assertEquals(KarsysActiveModal.None, vm.uiState.value.activeModal)
    }

    @Test
    fun repeatPurchaseDraft_validatesDeliveryAndReusesUuidV7OnNetworkRetry() = runTest {
        val repo = FakeOrdersRepository().apply {
            placeOrderResponses.addLast(Result.failure(KarsysNetworkException("Sin respuesta")))
            placeOrderResponses.addLast(
                Result.success(
                    PlacedOrderSummary(
                        publicId = "ignored",
                        orderNumber = "VTA-2026-0100",
                        deliveryType = DeliveryMode.DISPATCH,
                        exchangeRateVes = "950.000000",
                        subtotalUsd = "100.00",
                        taxTotalUsd = "16.00",
                        taxTotalVes = "15200.00",
                        totalUsd = "116.00",
                        totalVes = "110200.00"
                    )
                )
            )
        }
        val vm = createViewModel(repo)

        vm.openRepeatPurchaseDraft(sampleHistoryItem())
        assertEquals(KarsysActiveModal.RepeatOrderDraft, vm.uiState.value.activeModal)
        assertNotNull(vm.uiState.value.repeatDraftCheckout?.draft)

        vm.updateRepeatDraftLineQuantity("101", 1)
        assertEquals("3", repo.draftCalls.last().first().quantity)

        vm.selectRepeatDraftDeliveryMode(DeliveryMode.DISPATCH)
        vm.updateRepeatDraftDeliveryAddress("")
        vm.updateRepeatDraftAuthorizedReceiver("")
        vm.submitRepeatOrderDraft()
        val errors = vm.uiState.value.repeatDraftCheckout!!.fieldErrors
        assertTrue(errors.containsKey(KarsysFormValidators.FIELD_ADDRESS))
        assertTrue(errors.containsKey(KarsysFormValidators.FIELD_AUTHORIZED_RECEIVER))
        assertEquals(0, repo.placeOrderCalls.size)

        vm.updateRepeatDraftDeliveryAddress("Av. Lara con Calle 5, Barquisimeto")
        vm.updateRepeatDraftAuthorizedReceiver("Carlos Mendoza")

        // Primer intento falla por red: debe conservar el UUIDv7 generado
        vm.submitRepeatOrderDraft()
        val firstPublicId = repo.placeOrderCalls.first().publicId
        assertNotNull(firstPublicId)
        assertTrue(UuidV7Generator.isValidUuidV7(firstPublicId!!))
        assertEquals(firstPublicId, vm.uiState.value.repeatDraftCheckout?.pendingOrderPublicId)

        // Segundo intento reutiliza el mismo UUIDv7 y confirma
        vm.submitRepeatOrderDraft()
        assertEquals(2, repo.placeOrderCalls.size)
        assertEquals(firstPublicId, repo.placeOrderCalls[1].publicId)
        assertNull(vm.uiState.value.repeatDraftCheckout)
        assertEquals(KarsysBottomTab.ORDERS, vm.uiState.value.activeTab)
        assertEquals(KarsysActiveModal.None, vm.uiState.value.activeModal)
    }

    @Test
    fun convertQuoteCheckout_handlesExpiredQuoteRequoteOffer() = runTest {
        val repo = FakeOrdersRepository().apply {
            placeOrderResponses.addLast(
                Result.failure(
                    KarsysGraphQlException(
                        code = "CONFLICT",
                        message = "La cotización venció.",
                        field = "validUntil",
                        requote = true
                    )
                )
            )
        }
        val vm = createViewModel(repo)
        vm.openQuotes()
        vm.openConvertQuoteCheckout(QUOTE_ID)
        assertEquals(KarsysActiveModal.ConvertQuoteCheckout(QUOTE_ID), vm.uiState.value.activeModal)

        vm.submitConvertQuoteCheckout()

        assertEquals(KarsysActiveModal.Quotes, vm.uiState.value.activeModal)
        assertEquals(QUOTE_ID, vm.uiState.value.quotesState.requoteOfferFor)
        assertNull(vm.uiState.value.quoteConvertCheckout)
    }

    companion object {
        private const val ORDER_ID = "019b0000-0000-7000-8000-000000000401"
        private const val QUOTE_ID = "019b0000-0000-7000-8000-000000000501"

        private fun sampleOrder() = CustomerOrder(
            publicId = ORDER_ID,
            orderNumber = "VTA-2026-0001",
            status = CustomerOrderStatus.RECEIVED,
            paymentStatus = CustomerOrderPaymentStatus.NONE,
            deliveryType = DeliveryMode.STORE_PICKUP,
            exchangeRateVes = "950.000000",
            taxTotalUsd = "16.00",
            taxTotalVes = "15200.00",
            totalUsd = "116.00",
            totalVes = "110200.00",
            balanceDueUsd = "116.00",
            receivedAt = "2026-12-30T14:00:00.000Z",
            timeline = listOf(CustomerOrderTimelineEvent(CustomerOrderStatus.RECEIVED, "2026-12-30T14:00:00.000Z")),
            lines = listOf(
                CustomerOrderLine(
                    productId = "101",
                    internalSku = "BRK-001",
                    name = "Pastillas de freno Corolla",
                    qty = "2",
                    unitPriceUsd = "50.00",
                    unitPriceVes = "47500.00",
                    subtotalUsd = "100.00",
                    subtotalVes = "95000.00",
                    taxPct = "16",
                    taxAmountUsd = "16.00",
                    taxAmountVes = "15200.00"
                )
            )
        )

        private fun sampleHistoryItem() = PurchaseHistoryItem(
            productId = "101",
            internalSku = "BRK-001",
            name = "Pastillas de freno Corolla",
            timesPurchased = 3,
            totalQty = "6",
            lastQty = "2",
            lastPurchasedAt = "2026-12-20T10:00:00.000Z"
        )

        private fun sampleQuote() = Quote(
            publicId = QUOTE_ID,
            orderNumber = "COT-2026-0001",
            status = QuoteStatus.ACTIVE,
            validUntil = "2026-12-31T23:59:59.000Z",
            confirmedAt = null,
            exchangeRateVes = "950.000000",
            subtotalUsd = "100.00",
            taxTotalUsd = "16.00",
            taxTotalVes = "15200.00",
            totalUsd = "116.00",
            totalVes = "110200.00",
            lines = emptyList()
        )
    }
}
