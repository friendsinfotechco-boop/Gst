package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class GstStateInfo(
    val code: String,
    val name: String
)

object IndianGstStates {
    val allStates: List<GstStateInfo> = listOf(
        GstStateInfo("01", "Jammu & Kashmir"),
        GstStateInfo("02", "Himachal Pradesh"),
        GstStateInfo("03", "Punjab"),
        GstStateInfo("04", "Chandigarh"),
        GstStateInfo("05", "Uttarakhand"),
        GstStateInfo("06", "Haryana"),
        GstStateInfo("07", "Delhi"),
        GstStateInfo("08", "Rajasthan"),
        GstStateInfo("09", "Uttar Pradesh"),
        GstStateInfo("10", "Bihar"),
        GstStateInfo("11", "Sikkim"),
        GstStateInfo("12", "Arunachal Pradesh"),
        GstStateInfo("13", "Nagaland"),
        GstStateInfo("14", "Manipur"),
        GstStateInfo("15", "Mizoram"),
        GstStateInfo("16", "Tripura"),
        GstStateInfo("17", "Meghalaya"),
        GstStateInfo("18", "Assam"),
        GstStateInfo("19", "West Bengal"),
        GstStateInfo("20", "Jharkhand"),
        GstStateInfo("21", "Odisha"),
        GstStateInfo("22", "Chhattisgarh"),
        GstStateInfo("23", "Madhya Pradesh"),
        GstStateInfo("24", "Gujarat"),
        GstStateInfo("26", "Dadra & Nagar Haveli and Daman & Diu"),
        GstStateInfo("27", "Maharashtra"),
        GstStateInfo("29", "Karnataka"),
        GstStateInfo("30", "Goa"),
        GstStateInfo("31", "Lakshadweep"),
        GstStateInfo("32", "Kerala"),
        GstStateInfo("33", "Tamil Nadu"),
        GstStateInfo("34", "Puducherry"),
        GstStateInfo("35", "Andaman & Nicobar Islands"),
        GstStateInfo("36", "Telangana"),
        GstStateInfo("37", "Andhra Pradesh"),
        GstStateInfo("38", "Ladakh")
    )

    fun findByCode(code: String): GstStateInfo? =
        allStates.firstOrNull { it.code == code.trim().padStart(2, '0') }

    fun extractFromGstin(gstin: String): GstStateInfo? {
        val clean = gstin.trim().uppercase()
        if (clean.length < 2) return null
        val prefix = clean.substring(0, 2)
        return allStates.firstOrNull { it.code == prefix }
    }
}

enum class PartyType { CUSTOMER, SUPPLIER, BOTH }
enum class SupplyCategory { B2B, B2C }
enum class PaymentStatus { PAID, PARTIAL, UNPAID }
enum class QuotationStatus { DRAFT, SENT, ACCEPTED, CONVERTED }
enum class StockMovementType { STOCK_IN, STOCK_OUT, ADJUSTMENT, SALE_INVOICE, PURCHASE_ENTRY }

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val activeCompanyId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Company(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val gstin: String = "",
    val pan: String = "",
    val stateCode: String = "27",
    val stateName: String = "Maharashtra",
    val address: String = "",
    val phone: String = "",
    val email: String = "",
    val bankName: String = "",
    val accountHolder: String = "",
    val accountNumber: String = "",
    val ifscCode: String = "",
    val branchName: String = "",
    val upiId: String = "",
    val logoBase64: String = "",
    val invoicePrefix: String = "INV-",
    val quotationPrefix: String = "QTN-",
    val purchasePrefix: String = "PUR-",
    val nextInvoiceNumber: Long = 1L,
    val nextQuotationNumber: Long = 1L,
    val nextPurchaseNumber: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Party(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val name: String = "",
    val partyType: String = PartyType.CUSTOMER.name,
    val gstin: String = "",
    val stateCode: String = "27",
    val stateName: String = "Maharashtra",
    val phone: String = "",
    val email: String = "",
    val billingAddress: String = "",
    val shippingAddress: String = "",
    val openingBalance: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedType(): PartyType =
        enumValues<PartyType>().firstOrNull { it.name == partyType } ?: PartyType.CUSTOMER

    fun isRegisteredB2B(): Boolean = gstin.trim().length == 15
}

@Keep
@IgnoreExtraProperties
data class InventoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val name: String = "",
    val sku: String = "",
    val hsnCode: String = "",
    val unit: String = "PCS",
    val category: String = "",
    val salePrice: Double = 0.0,
    val purchasePrice: Double = 0.0,
    val gstRate: Double = 18.0,
    val cessRate: Double = 0.0,
    val currentStock: Double = 0.0,
    val minStockAlert: Double = 5.0,
    val taxInclusive: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StockMovement(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val itemId: String = "",
    val itemName: String = "",
    val movementType: String = StockMovementType.STOCK_IN.name,
    val quantityDelta: Double = 0.0,
    val balanceAfter: Double = 0.0,
    val referenceNo: String = "",
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LineItem(
    val itemId: String = "",
    val name: String = "",
    val hsnCode: String = "",
    val unit: String = "PCS",
    val quantity: Double = 1.0,
    val rate: Double = 0.0,
    val discountPercent: Double = 0.0,
    val gstRate: Double = 18.0,
    val cessRate: Double = 0.0,
    val taxableAmount: Double = 0.0,
    val cgstAmount: Double = 0.0,
    val sgstAmount: Double = 0.0,
    val igstAmount: Double = 0.0,
    val cessAmount: Double = 0.0,
    val totalAmount: Double = 0.0
)

@Keep
@IgnoreExtraProperties
data class Invoice(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val invoiceNumber: String = "",
    val dateMillis: Long = 0L,
    val dueDateMillis: Long = 0L,
    val partyId: String = "",
    val partyName: String = "",
    val partyGstin: String = "",
    val placeOfSupplyCode: String = "27",
    val placeOfSupplyName: String = "Maharashtra",
    val supplyCategory: String = SupplyCategory.B2C.name,
    val interState: Boolean = false,
    val reverseCharge: Boolean = false,
    val items: List<LineItem> = emptyList(),
    val taxableTotal: Double = 0.0,
    val cgstTotal: Double = 0.0,
    val sgstTotal: Double = 0.0,
    val igstTotal: Double = 0.0,
    val cessTotal: Double = 0.0,
    val roundOff: Double = 0.0,
    val grandTotal: Double = 0.0,
    val paidAmount: Double = 0.0,
    val paymentStatus: String = PaymentStatus.UNPAID.name,
    val notes: String = "",
    val sourceQuotationId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedPaymentStatus(): PaymentStatus =
        enumValues<PaymentStatus>().firstOrNull { it.name == paymentStatus } ?: PaymentStatus.UNPAID
}

@Keep
@IgnoreExtraProperties
data class Quotation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val quotationNumber: String = "",
    val dateMillis: Long = 0L,
    val validUntilMillis: Long = 0L,
    val partyId: String = "",
    val partyName: String = "",
    val partyGstin: String = "",
    val placeOfSupplyCode: String = "27",
    val placeOfSupplyName: String = "Maharashtra",
    val interState: Boolean = false,
    val items: List<LineItem> = emptyList(),
    val taxableTotal: Double = 0.0,
    val cgstTotal: Double = 0.0,
    val sgstTotal: Double = 0.0,
    val igstTotal: Double = 0.0,
    val cessTotal: Double = 0.0,
    val roundOff: Double = 0.0,
    val grandTotal: Double = 0.0,
    val status: String = QuotationStatus.DRAFT.name,
    val convertedInvoiceId: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedStatus(): QuotationStatus =
        enumValues<QuotationStatus>().firstOrNull { it.name == status } ?: QuotationStatus.DRAFT
}

@Keep
@IgnoreExtraProperties
data class Purchase(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val billNumber: String = "",
    val supplierInvoiceNo: String = "",
    val dateMillis: Long = 0L,
    val partyId: String = "",
    val partyName: String = "",
    val partyGstin: String = "",
    val placeOfSupplyCode: String = "27",
    val placeOfSupplyName: String = "Maharashtra",
    val supplyCategory: String = SupplyCategory.B2B.name,
    val interState: Boolean = false,
    val itcEligible: Boolean = true,
    val items: List<LineItem> = emptyList(),
    val taxableTotal: Double = 0.0,
    val cgstTotal: Double = 0.0,
    val sgstTotal: Double = 0.0,
    val igstTotal: Double = 0.0,
    val cessTotal: Double = 0.0,
    val roundOff: Double = 0.0,
    val grandTotal: Double = 0.0,
    val paidAmount: Double = 0.0,
    val paymentStatus: String = PaymentStatus.PAID.name,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedPaymentStatus(): PaymentStatus =
        enumValues<PaymentStatus>().firstOrNull { it.name == paymentStatus } ?: PaymentStatus.PAID
}
