package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.GstRepository
import com.example.domain.GstCalculator
import com.example.domain.Gstr1Report
import com.example.domain.Gstr2Report
import com.example.domain.Gstr3bSummary
import com.example.model.Company
import com.example.model.InventoryItem
import com.example.model.Invoice
import com.example.model.Party
import com.example.model.PaymentStatus
import com.example.model.Purchase
import com.example.model.Quotation
import com.example.model.StockMovement
import com.example.model.StockMovementType
import com.example.model.SupplyCategory
import com.example.model.UiState
import com.example.model.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Calendar
import kotlin.coroutines.cancellation.CancellationException

enum class ReportPeriod(val label: String) {
    THIS_MONTH("This Month"),
    LAST_MONTH("Last Month"),
    THIS_QUARTER("This Quarter"),
    FINANCIAL_YEAR("Financial Year"),
    ALL_TIME("All Time")
}

data class ActiveCompanyWorkspace(
    val userProfile: UserProfile?,
    val companies: List<Company>,
    val activeCompany: Company?
)

data class ReportsBundle(
    val period: ReportPeriod,
    val filteredInvoices: List<Invoice>,
    val filteredPurchases: List<Purchase>,
    val gstr1: Gstr1Report,
    val gstr2: Gstr2Report,
    val gstr3b: Gstr3bSummary
)

@OptIn(ExperimentalCoroutinesApi::class)
class TaxLedgerViewModel(
    private val repository: GstRepository,
    private val currentUserId: String,
    private val initialDisplayName: String,
    private val initialEmail: String
) : ViewModel() {

    private val _selectedPeriod = MutableStateFlow(ReportPeriod.THIS_MONTH)
    val selectedPeriod: StateFlow<ReportPeriod> = _selectedPeriod.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId, initialDisplayName, initialEmail)
        }
    }

    private fun <T> Flow<T>.toSafeUiState(tag: String, fallbackMessage: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "$tag stream error", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: fallbackMessage))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val workspaceState: StateFlow<UiState<ActiveCompanyWorkspace>> = combine(
        repository.observeUserProfile(currentUserId),
        repository.observeCompanies(currentUserId)
    ) { profile, companies ->
        val active = companies.firstOrNull { it.id == profile?.activeCompanyId } ?: companies.firstOrNull()
        ActiveCompanyWorkspace(profile, companies, active)
    }.toSafeUiState("Workspace", "Failed to load company workspace")

    private val activeCompanyIdFlow: Flow<String?> = workspaceState.map { state ->
        (state as? UiState.Success)?.data?.activeCompany?.id?.takeIf { it.isNotBlank() }
    }

    val partiesState: StateFlow<UiState<List<Party>>> = activeCompanyIdFlow.flatMapLatest { companyId ->
        if (companyId == null) flowOf(emptyList())
        else repository.observeParties(currentUserId, companyId)
    }.toSafeUiState("Parties", "Failed to load customers & suppliers")

    val inventoryState: StateFlow<UiState<List<InventoryItem>>> = activeCompanyIdFlow.flatMapLatest { companyId ->
        if (companyId == null) flowOf(emptyList())
        else repository.observeInventory(currentUserId, companyId)
    }.toSafeUiState("Inventory", "Failed to load inventory")

    val stockMovementsState: StateFlow<UiState<List<StockMovement>>> = activeCompanyIdFlow.flatMapLatest { companyId ->
        if (companyId == null) flowOf(emptyList())
        else repository.observeStockMovements(currentUserId, companyId)
    }.toSafeUiState("StockMovements", "Failed to load stock movements")

    val invoicesState: StateFlow<UiState<List<Invoice>>> = activeCompanyIdFlow.flatMapLatest { companyId ->
        if (companyId == null) flowOf(emptyList())
        else repository.observeInvoices(currentUserId, companyId)
    }.toSafeUiState("Invoices", "Failed to load invoices")

    val quotationsState: StateFlow<UiState<List<Quotation>>> = activeCompanyIdFlow.flatMapLatest { companyId ->
        if (companyId == null) flowOf(emptyList())
        else repository.observeQuotations(currentUserId, companyId)
    }.toSafeUiState("Quotations", "Failed to load quotations")

    val purchasesState: StateFlow<UiState<List<Purchase>>> = activeCompanyIdFlow.flatMapLatest { companyId ->
        if (companyId == null) flowOf(emptyList())
        else repository.observePurchases(currentUserId, companyId)
    }.toSafeUiState("Purchases", "Failed to load purchase bills")

    val reportsState: StateFlow<ReportsBundle> = combine(
        _selectedPeriod,
        invoicesState,
        purchasesState
    ) { period, invUi, purUi ->
        val allInv = (invUi as? UiState.Success)?.data.orEmpty()
        val allPur = (purUi as? UiState.Success)?.data.orEmpty()
        val (startMillis, endMillis) = periodBounds(period)
        val filtInv = allInv.filter { it.dateMillis in startMillis..endMillis }
        val filtPur = allPur.filter { it.dateMillis in startMillis..endMillis }
        ReportsBundle(
            period = period,
            filteredInvoices = filtInv,
            filteredPurchases = filtPur,
            gstr1 = GstCalculator.generateGstr1(filtInv),
            gstr2 = GstCalculator.generateGstr2(filtPur),
            gstr3b = GstCalculator.generateGstr3b(filtInv, filtPur)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = ReportsBundle(
            period = ReportPeriod.THIS_MONTH,
            filteredInvoices = emptyList(),
            filteredPurchases = emptyList(),
            gstr1 = GstCalculator.generateGstr1(emptyList()),
            gstr2 = GstCalculator.generateGstr2(emptyList()),
            gstr3b = GstCalculator.generateGstr3b(emptyList(), emptyList())
        )
    )

    fun setReportPeriod(period: ReportPeriod) {
        _selectedPeriod.value = period
    }

    fun selectCompany(companyId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.setActiveCompany(currentUserId, companyId)
            _isBusy.value = false
            res.onSuccess { _messages.tryEmit("Switched active company") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Could not switch company") }
        }
    }

    fun saveCompany(company: Company, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveCompany(currentUserId, company)
            _isBusy.value = false
            res.onSuccess {
                _messages.tryEmit(if (company.id.isBlank()) "Company workspace created" else "Company profile saved")
                onSuccess()
            }.onFailure {
                _messages.tryEmit(it.localizedMessage ?: "Failed to save company")
            }
        }
    }

    fun resetCompanyFreshData(companyId: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.resetCompanyFreshData(currentUserId, companyId)
            _isBusy.value = false
            res.onSuccess {
                _messages.tryEmit("Fresh workspace ready — all records cleared")
                onSuccess()
            }.onFailure {
                _messages.tryEmit(it.localizedMessage ?: "Failed to reset company data")
            }
        }
    }

    fun saveParty(companyId: String, party: Party, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveParty(currentUserId, companyId, party)
            _isBusy.value = false
            res.onSuccess {
                _messages.tryEmit("Party saved")
                onSuccess()
            }.onFailure {
                _messages.tryEmit(it.localizedMessage ?: "Failed to save party")
            }
        }
    }

    fun deleteParty(companyId: String, partyId: String) {
        viewModelScope.launch {
            val res = repository.deleteParty(currentUserId, companyId, partyId)
            res.onSuccess { _messages.tryEmit("Party deleted") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Delete failed") }
        }
    }

    fun saveInventoryItem(companyId: String, item: InventoryItem, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveInventoryItem(currentUserId, companyId, item)
            _isBusy.value = false
            res.onSuccess {
                _messages.tryEmit("Inventory item saved")
                onSuccess()
            }.onFailure {
                _messages.tryEmit(it.localizedMessage ?: "Failed to save item")
            }
        }
    }

    fun adjustStock(
        companyId: String,
        item: InventoryItem,
        movementType: StockMovementType,
        quantityDelta: Double,
        referenceNo: String,
        note: String,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.adjustStock(currentUserId, companyId, item, movementType, quantityDelta, referenceNo, note)
            _isBusy.value = false
            res.onSuccess {
                _messages.tryEmit("Stock updated for ${item.name}")
                onSuccess()
            }.onFailure {
                _messages.tryEmit(it.localizedMessage ?: "Stock update failed")
            }
        }
    }

    fun deleteInventoryItem(companyId: String, itemId: String) {
        viewModelScope.launch {
            val res = repository.deleteInventoryItem(currentUserId, companyId, itemId)
            res.onSuccess { _messages.tryEmit("Item removed") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Delete failed") }
        }
    }

    fun createInvoice(company: Company, invoice: Invoice, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val invList = (inventoryState.value as? UiState.Success)?.data.orEmpty()
            val res = repository.createInvoice(currentUserId, company, invoice, invList)
            _isBusy.value = false
            res.onSuccess {
                _messages.tryEmit("Invoice ${invoice.invoiceNumber} created")
                onSuccess()
            }.onFailure {
                _messages.tryEmit(it.localizedMessage ?: "Failed to create invoice")
            }
        }
    }

    fun markInvoicePaid(companyId: String, invoice: Invoice) {
        viewModelScope.launch {
            val res = repository.updateInvoicePayment(
                userId = currentUserId,
                companyId = companyId,
                invoiceId = invoice.id,
                paidAmount = invoice.grandTotal,
                paymentStatus = PaymentStatus.PAID.name,
                notes = invoice.notes
            )
            res.onSuccess { _messages.tryEmit("${invoice.invoiceNumber} marked Paid") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Payment update failed") }
        }
    }

    fun deleteInvoice(companyId: String, invoiceId: String) {
        viewModelScope.launch {
            val res = repository.deleteInvoice(currentUserId, companyId, invoiceId)
            res.onSuccess { _messages.tryEmit("Invoice deleted") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Delete failed") }
        }
    }

    fun createQuotation(company: Company, quotation: Quotation, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.createQuotation(currentUserId, company, quotation)
            _isBusy.value = false
            res.onSuccess {
                _messages.tryEmit("Quotation ${quotation.quotationNumber} created")
                onSuccess()
            }.onFailure {
                _messages.tryEmit(it.localizedMessage ?: "Failed to save quotation")
            }
        }
    }

    fun convertQuotationToInvoice(company: Company, quotation: Quotation) {
        viewModelScope.launch {
            _isBusy.value = true
            val invNum = "${company.invoicePrefix}${company.nextInvoiceNumber.toString().padStart(4, '0')}"
            val supplyCat = if (quotation.partyGstin.trim().length == 15) SupplyCategory.B2B.name else SupplyCategory.B2C.name
            val invoice = Invoice(
                userId = currentUserId,
                companyId = company.id,
                invoiceNumber = invNum,
                dateMillis = System.currentTimeMillis(),
                dueDateMillis = System.currentTimeMillis() + 15L * 24L * 3600L * 1000L,
                partyId = quotation.partyId,
                partyName = quotation.partyName,
                partyGstin = quotation.partyGstin,
                placeOfSupplyCode = quotation.placeOfSupplyCode,
                placeOfSupplyName = quotation.placeOfSupplyName,
                supplyCategory = supplyCat,
                interState = quotation.interState,
                reverseCharge = false,
                items = quotation.items,
                taxableTotal = quotation.taxableTotal,
                cgstTotal = quotation.cgstTotal,
                sgstTotal = quotation.sgstTotal,
                igstTotal = quotation.igstTotal,
                cessTotal = quotation.cessTotal,
                roundOff = quotation.roundOff,
                grandTotal = quotation.grandTotal,
                paidAmount = 0.0,
                paymentStatus = PaymentStatus.UNPAID.name,
                notes = quotation.notes,
                sourceQuotationId = quotation.id
            )
            val invList = (inventoryState.value as? UiState.Success)?.data.orEmpty()
            val res = repository.createInvoice(currentUserId, company, invoice, invList)
            _isBusy.value = false
            res.onSuccess { _messages.tryEmit("Converted ${quotation.quotationNumber} to $invNum") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Conversion failed") }
        }
    }

    fun deleteQuotation(companyId: String, quotationId: String) {
        viewModelScope.launch {
            val res = repository.deleteQuotation(currentUserId, companyId, quotationId)
            res.onSuccess { _messages.tryEmit("Quotation deleted") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Delete failed") }
        }
    }

    fun createPurchase(company: Company, purchase: Purchase, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val invList = (inventoryState.value as? UiState.Success)?.data.orEmpty()
            val res = repository.createPurchase(currentUserId, company, purchase, invList)
            _isBusy.value = false
            res.onSuccess {
                _messages.tryEmit("Purchase ${purchase.billNumber} recorded & stock added")
                onSuccess()
            }.onFailure {
                _messages.tryEmit(it.localizedMessage ?: "Failed to save purchase")
            }
        }
    }

    fun togglePurchaseItcAndPaid(companyId: String, purchase: Purchase, itcEligible: Boolean, paid: Boolean) {
        viewModelScope.launch {
            val res = repository.updatePurchasePayment(
                userId = currentUserId,
                companyId = companyId,
                purchaseId = purchase.id,
                paidAmount = if (paid) purchase.grandTotal else 0.0,
                paymentStatus = if (paid) PaymentStatus.PAID.name else PaymentStatus.UNPAID.name,
                itcEligible = itcEligible
            )
            res.onSuccess { _messages.tryEmit("Purchase updated") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Update failed") }
        }
    }

    fun deletePurchase(companyId: String, purchaseId: String) {
        viewModelScope.launch {
            val res = repository.deletePurchase(currentUserId, companyId, purchaseId)
            res.onSuccess { _messages.tryEmit("Purchase deleted") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Delete failed") }
        }
    }

    suspend fun encodeLogoFromUri(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: return@withContext null

            val maxDim = 256
            val scale = minOf(maxDim.toFloat() / rawBitmap.width, maxDim.toFloat() / rawBitmap.height, 1f)
            val targetW = (rawBitmap.width * scale).toInt().coerceAtLeast(1)
            val targetH = (rawBitmap.height * scale).toInt().coerceAtLeast(1)
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(rawBitmap, targetW, targetH, true)
            } else {
                rawBitmap
            }
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
            val bytes = out.toByteArray()
            if (scaled !== rawBitmap) scaled.recycle()
            rawBitmap.recycle()
            val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
            if (encoded.length > 180_000) null else encoded
        } catch (e: Exception) {
            Log.w(TAG, "Failed to encode logo", e)
            null
        }
    }

    private fun periodBounds(period: ReportPeriod): Pair<Long, Long> {
        if (period == ReportPeriod.ALL_TIME) return 0L to Long.MAX_VALUE
        val now = Calendar.getInstance()
        val end = Long.MAX_VALUE
        val startCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return when (period) {
            ReportPeriod.THIS_MONTH -> {
                startCal.set(Calendar.DAY_OF_MONTH, 1)
                startCal.timeInMillis to end
            }
            ReportPeriod.LAST_MONTH -> {
                startCal.set(Calendar.DAY_OF_MONTH, 1)
                val endLast = startCal.timeInMillis - 1L
                startCal.add(Calendar.MONTH, -1)
                startCal.timeInMillis to endLast
            }
            ReportPeriod.THIS_QUARTER -> {
                val month = now.get(Calendar.MONTH)
                val qStartMonth = (month / 3) * 3
                startCal.set(Calendar.MONTH, qStartMonth)
                startCal.set(Calendar.DAY_OF_MONTH, 1)
                startCal.timeInMillis to end
            }
            ReportPeriod.FINANCIAL_YEAR -> {
                val month = now.get(Calendar.MONTH)
                if (month < Calendar.APRIL) {
                    startCal.add(Calendar.YEAR, -1)
                }
                startCal.set(Calendar.MONTH, Calendar.APRIL)
                startCal.set(Calendar.DAY_OF_MONTH, 1)
                startCal.timeInMillis to end
            }
            ReportPeriod.ALL_TIME -> 0L to Long.MAX_VALUE
        }
    }

    private companion object {
        const val TAG = "TaxLedgerVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
