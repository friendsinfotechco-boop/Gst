package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.example.domain.GstCalculator
import com.example.model.Company
import com.example.model.InventoryItem
import com.example.model.Invoice
import com.example.model.LineItem
import com.example.model.Party
import com.example.model.Purchase
import com.example.model.Quotation
import com.example.model.QuotationStatus
import com.example.model.StockMovement
import com.example.model.StockMovementType
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.coroutines.cancellation.CancellationException

class GstRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun companiesCol(uid: String) = userDoc(uid).collection("companies")
    private fun companyDoc(uid: String, companyId: String) = companiesCol(uid).document(companyId)
    private fun partiesCol(uid: String, companyId: String) = companyDoc(uid, companyId).collection("parties")
    private fun inventoryCol(uid: String, companyId: String) = companyDoc(uid, companyId).collection("inventory")
    private fun movementsCol(uid: String, companyId: String) = companyDoc(uid, companyId).collection("stockMovements")
    private fun invoicesCol(uid: String, companyId: String) = companyDoc(uid, companyId).collection("invoices")
    private fun quotationsCol(uid: String, companyId: String) = companyDoc(uid, companyId).collection("quotations")
    private fun purchasesCol(uid: String, companyId: String) = companyDoc(uid, companyId).collection("purchases")

    private fun <T> Flow<T>.logFirestoreErrors(path: String, uid: String, op: OperationType): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val exToLog = firestoreError ?: (error as? Exception)
            if (exToLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(exToLog, op, path)
            }
            throw error
        }

    // --- User Profile ---

    suspend fun ensureUserProfile(userId: String, displayName: String, email: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            val ref = userDoc(uid)
            val snap = ref.get().await()
            val safeName = displayName.trim().ifBlank { "Business User" }.take(100)
            val safeEmail = email.trim().take(160)
            if (!snap.exists()) {
                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    put("displayName", safeName)
                    if (safeEmail.isNotEmpty()) put("email", safeEmail)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                ref.set(payload).await()
            } else {
                val updates = buildMap<String, Any> {
                    put("displayName", safeName)
                    if (safeEmail.isNotEmpty()) put("email", safeEmail)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                ref.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(path, uid, OperationType.GET)
        )
    }

    suspend fun setActiveCompany(userId: String, companyId: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            userDoc(uid).update(
                mapOf(
                    "activeCompanyId" to companyId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Companies ---

    fun observeCompanies(userId: String): Flow<List<Company>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/companies"
        emitAll(
            companiesCol(uid).snapshots()
                .map { snap ->
                    snap.toObjects(Company::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name.lowercase() }
                }
                .logFirestoreErrors(path, uid, OperationType.LIST)
        )
    }

    suspend fun saveCompany(userId: String, company: Company): Result<String> {
        val isCreate = company.id.isBlank()
        val docRef = if (isCreate) companiesCol(userId).document() else companyDoc(userId, company.id)
        val path = docRef.path
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val name = company.name.trim().take(120)
            require(name.isNotEmpty()) { "Company name is required" }

            val fields = buildMap<String, Any> {
                put("name", name)
                put("gstin", company.gstin.trim().uppercase().take(20))
                put("pan", company.pan.trim().uppercase().take(15))
                put("stateCode", company.stateCode.trim().padStart(2, '0').take(5))
                put("stateName", company.stateName.trim().take(60))
                put("address", company.address.trim().take(300))
                put("phone", company.phone.trim().take(30))
                put("email", company.email.trim().take(120))
                put("bankName", company.bankName.trim().take(100))
                put("accountHolder", company.accountHolder.trim().take(100))
                put("accountNumber", company.accountNumber.trim().take(40))
                put("ifscCode", company.ifscCode.trim().uppercase().take(20))
                put("branchName", company.branchName.trim().take(100))
                put("upiId", company.upiId.trim().take(80))
                put("logoBase64", company.logoBase64.take(200000))
                put("invoicePrefix", company.invoicePrefix.trim().ifBlank { "INV-" }.take(20))
                put("quotationPrefix", company.quotationPrefix.trim().ifBlank { "QTN-" }.take(20))
                put("purchasePrefix", company.purchasePrefix.trim().ifBlank { "PUR-" }.take(20))
                put("nextInvoiceNumber", company.nextInvoiceNumber.coerceAtLeast(1L))
                put("nextQuotationNumber", company.nextQuotationNumber.coerceAtLeast(1L))
                put("nextPurchaseNumber", company.nextPurchaseNumber.coerceAtLeast(1L))
                put("updatedAt", FieldValue.serverTimestamp())
            }

            if (isCreate) {
                val createPayload = fields + mapOf(
                    "userId" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
                userDoc(uid).update(
                    mapOf("activeCompanyId" to docRef.id, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            } else {
                docRef.update(fields).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun resetCompanyFreshData(userId: String, companyId: String): Result<Unit> {
        val path = "users/$userId/companies/$companyId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val subCollections = listOf("parties", "inventory", "stockMovements", "invoices", "quotations", "purchases")
            for (sub in subCollections) {
                val docs = companyDoc(uid, companyId).collection(sub).get().await().documents
                docs.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            companyDoc(uid, companyId).update(
                mapOf(
                    "nextInvoiceNumber" to 1L,
                    "nextQuotationNumber" to 1L,
                    "nextPurchaseNumber" to 1L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Parties ---

    fun observeParties(userId: String, companyId: String): Flow<List<Party>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/companies/$companyId/parties"
        emitAll(
            partiesCol(uid, companyId).snapshots()
                .map { snap ->
                    snap.toObjects(Party::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name.lowercase() }
                }
                .logFirestoreErrors(path, uid, OperationType.LIST)
        )
    }

    suspend fun saveParty(userId: String, companyId: String, party: Party): Result<String> {
        val isCreate = party.id.isBlank()
        val docRef = if (isCreate) partiesCol(userId, companyId).document() else partiesCol(userId, companyId).document(party.id)
        val path = docRef.path
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val name = party.name.trim().take(120)
            require(name.isNotEmpty()) { "Party name is required" }

            val fields = buildMap<String, Any> {
                put("name", name)
                put("partyType", party.partyType)
                put("gstin", party.gstin.trim().uppercase().take(20))
                put("stateCode", party.stateCode.trim().padStart(2, '0').take(5))
                put("stateName", party.stateName.trim().take(60))
                put("phone", party.phone.trim().take(30))
                put("email", party.email.trim().take(120))
                put("billingAddress", party.billingAddress.trim().take(300))
                put("shippingAddress", party.shippingAddress.trim().take(300))
                put("openingBalance", GstCalculator.round2(party.openingBalance))
                put("updatedAt", FieldValue.serverTimestamp())
            }
            if (isCreate) {
                val createPayload = fields + mapOf(
                    "userId" to uid,
                    "companyId" to companyId,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
            } else {
                docRef.update(fields).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteParty(userId: String, companyId: String, partyId: String): Result<Unit> {
        val path = "users/$userId/companies/$companyId/parties/$partyId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            partiesCol(uid, companyId).document(partyId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Inventory & Stock Movements ---

    fun observeInventory(userId: String, companyId: String): Flow<List<InventoryItem>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/companies/$companyId/inventory"
        emitAll(
            inventoryCol(uid, companyId).snapshots()
                .map { snap ->
                    snap.toObjects(InventoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name.lowercase() }
                }
                .logFirestoreErrors(path, uid, OperationType.LIST)
        )
    }

    fun observeStockMovements(userId: String, companyId: String): Flow<List<StockMovement>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/companies/$companyId/stockMovements"
        emitAll(
            movementsCol(uid, companyId).snapshots()
                .map { snap ->
                    snap.toObjects(StockMovement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logFirestoreErrors(path, uid, OperationType.LIST)
        )
    }

    suspend fun saveInventoryItem(userId: String, companyId: String, item: InventoryItem): Result<String> {
        val isCreate = item.id.isBlank()
        val docRef = if (isCreate) inventoryCol(userId, companyId).document() else inventoryCol(userId, companyId).document(item.id)
        val path = docRef.path
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val name = item.name.trim().take(120)
            require(name.isNotEmpty()) { "Item name is required" }
            val hsn = item.hsnCode.trim().ifBlank { "9999" }.take(20)
            val unit = item.unit.trim().ifBlank { "PCS" }.take(20)

            val fields = buildMap<String, Any> {
                put("name", name)
                put("sku", item.sku.trim().take(40))
                put("hsnCode", hsn)
                put("unit", unit)
                put("category", item.category.trim().take(60))
                put("salePrice", GstCalculator.round2(item.salePrice.coerceAtLeast(0.0)))
                put("purchasePrice", GstCalculator.round2(item.purchasePrice.coerceAtLeast(0.0)))
                put("gstRate", item.gstRate.coerceIn(0.0, 100.0))
                put("cessRate", item.cessRate.coerceAtLeast(0.0))
                put("currentStock", GstCalculator.round2(item.currentStock))
                put("minStockAlert", GstCalculator.round2(item.minStockAlert.coerceAtLeast(0.0)))
                put("taxInclusive", item.taxInclusive)
                put("updatedAt", FieldValue.serverTimestamp())
            }
            if (isCreate) {
                val createPayload = fields + mapOf(
                    "userId" to uid,
                    "companyId" to companyId,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
                if (item.currentStock != 0.0) {
                    val movRef = movementsCol(uid, companyId).document()
                    movRef.set(
                        mapOf(
                            "userId" to uid,
                            "companyId" to companyId,
                            "itemId" to docRef.id,
                            "itemName" to name,
                            "movementType" to StockMovementType.STOCK_IN.name,
                            "quantityDelta" to GstCalculator.round2(item.currentStock),
                            "balanceAfter" to GstCalculator.round2(item.currentStock),
                            "referenceNo" to "OPENING",
                            "note" to "Opening stock",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            } else {
                docRef.update(fields).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adjustStock(
        userId: String,
        companyId: String,
        item: InventoryItem,
        movementType: StockMovementType,
        quantityDelta: Double,
        referenceNo: String,
        note: String
    ): Result<Unit> {
        val path = "users/$userId/companies/$companyId/inventory/${item.id}"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val newBalance = GstCalculator.round2(item.currentStock + quantityDelta)
            val batch = db.batch()
            val itemRef = inventoryCol(uid, companyId).document(item.id)
            batch.update(
                itemRef,
                mapOf(
                    "currentStock" to newBalance,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val movRef = movementsCol(uid, companyId).document()
            batch.set(
                movRef,
                buildMap<String, Any> {
                    put("userId", uid)
                    put("companyId", companyId)
                    put("itemId", item.id)
                    put("itemName", item.name.take(120))
                    put("movementType", movementType.name)
                    put("quantityDelta", GstCalculator.round2(quantityDelta))
                    put("balanceAfter", newBalance)
                    if (referenceNo.isNotBlank()) put("referenceNo", referenceNo.trim().take(60))
                    if (note.isNotBlank()) put("note", note.trim().take(200))
                    put("createdAt", FieldValue.serverTimestamp())
                }
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteInventoryItem(userId: String, companyId: String, itemId: String): Result<Unit> {
        val path = "users/$userId/companies/$companyId/inventory/$itemId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            inventoryCol(uid, companyId).document(itemId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- LineItem Map Serialization ---

    private fun LineItem.toFirestoreMap(): Map<String, Any> = mapOf(
        "itemId" to itemId,
        "name" to name.take(120),
        "hsnCode" to hsnCode.take(20),
        "unit" to unit.take(20),
        "quantity" to GstCalculator.round2(quantity),
        "rate" to GstCalculator.round2(rate),
        "discountPercent" to GstCalculator.round2(discountPercent),
        "gstRate" to GstCalculator.round2(gstRate),
        "cessRate" to GstCalculator.round2(cessRate),
        "taxableAmount" to GstCalculator.round2(taxableAmount),
        "cgstAmount" to GstCalculator.round2(cgstAmount),
        "sgstAmount" to GstCalculator.round2(sgstAmount),
        "igstAmount" to GstCalculator.round2(igstAmount),
        "cessAmount" to GstCalculator.round2(cessAmount),
        "totalAmount" to GstCalculator.round2(totalAmount)
    )

    // --- Invoices ---

    fun observeInvoices(userId: String, companyId: String): Flow<List<Invoice>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/companies/$companyId/invoices"
        emitAll(
            invoicesCol(uid, companyId).snapshots()
                .map { snap ->
                    snap.toObjects(Invoice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.dateMillis }
                }
                .logFirestoreErrors(path, uid, OperationType.LIST)
        )
    }

    suspend fun createInvoice(
        userId: String,
        company: Company,
        invoice: Invoice,
        currentInventory: List<InventoryItem>
    ): Result<String> {
        val docRef = invoicesCol(userId, company.id).document()
        val path = docRef.path
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(invoice.items.isNotEmpty()) { "Invoice must contain at least one item" }

            val batch = db.batch()
            val payload = buildMap<String, Any> {
                put("userId", uid)
                put("companyId", company.id)
                put("invoiceNumber", invoice.invoiceNumber.trim().take(40))
                put("dateMillis", invoice.dateMillis)
                if (invoice.dueDateMillis > 0L) put("dueDateMillis", invoice.dueDateMillis)
                if (invoice.partyId.isNotBlank()) put("partyId", invoice.partyId)
                put("partyName", invoice.partyName.trim().take(120))
                if (invoice.partyGstin.isNotBlank()) put("partyGstin", invoice.partyGstin.trim().uppercase().take(20))
                put("placeOfSupplyCode", invoice.placeOfSupplyCode.trim().padStart(2, '0').take(5))
                put("placeOfSupplyName", invoice.placeOfSupplyName.trim().take(60))
                put("supplyCategory", invoice.supplyCategory)
                put("interState", invoice.interState)
                put("reverseCharge", invoice.reverseCharge)
                put("items", invoice.items.take(50).map { it.toFirestoreMap() })
                put("taxableTotal", GstCalculator.round2(invoice.taxableTotal))
                put("cgstTotal", GstCalculator.round2(invoice.cgstTotal))
                put("sgstTotal", GstCalculator.round2(invoice.sgstTotal))
                put("igstTotal", GstCalculator.round2(invoice.igstTotal))
                put("cessTotal", GstCalculator.round2(invoice.cessTotal))
                put("roundOff", GstCalculator.round2(invoice.roundOff))
                put("grandTotal", GstCalculator.round2(invoice.grandTotal))
                put("paidAmount", GstCalculator.round2(invoice.paidAmount))
                put("paymentStatus", invoice.paymentStatus)
                if (invoice.notes.isNotBlank()) put("notes", invoice.notes.trim().take(500))
                if (invoice.sourceQuotationId.isNotBlank()) put("sourceQuotationId", invoice.sourceQuotationId)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            batch.set(docRef, payload)

            // Increment company invoice counter
            batch.update(
                companyDoc(uid, company.id),
                mapOf(
                    "nextInvoiceNumber" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Deduct stock for linked inventory items
            val invById = currentInventory.associateBy { it.id }
            val qtyByItemId = invoice.items.filter { it.itemId.isNotBlank() }.groupBy { it.itemId }
            qtyByItemId.forEach { (itemId, lines) ->
                val invItem = invById[itemId]
                if (invItem != null) {
                    val soldQty = lines.sumOf { it.quantity }
                    val newBal = GstCalculator.round2(invItem.currentStock - soldQty)
                    batch.update(
                        inventoryCol(uid, company.id).document(itemId),
                        mapOf("currentStock" to newBal, "updatedAt" to FieldValue.serverTimestamp())
                    )
                    val movRef = movementsCol(uid, company.id).document()
                    batch.set(
                        movRef,
                        mapOf(
                            "userId" to uid,
                            "companyId" to company.id,
                            "itemId" to itemId,
                            "itemName" to invItem.name.take(120),
                            "movementType" to StockMovementType.SALE_INVOICE.name,
                            "quantityDelta" to GstCalculator.round2(-soldQty),
                            "balanceAfter" to newBal,
                            "referenceNo" to invoice.invoiceNumber.take(60),
                            "note" to "Sold to ${invoice.partyName}".take(200),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            if (invoice.sourceQuotationId.isNotBlank()) {
                batch.update(
                    quotationsCol(uid, company.id).document(invoice.sourceQuotationId),
                    mapOf(
                        "status" to QuotationStatus.CONVERTED.name,
                        "convertedInvoiceId" to docRef.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateInvoicePayment(
        userId: String,
        companyId: String,
        invoiceId: String,
        paidAmount: Double,
        paymentStatus: String,
        notes: String
    ): Result<Unit> {
        val path = "users/$userId/companies/$companyId/invoices/$invoiceId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val updates = buildMap<String, Any> {
                put("paidAmount", GstCalculator.round2(paidAmount.coerceAtLeast(0.0)))
                put("paymentStatus", paymentStatus)
                if (notes.isNotBlank()) put("notes", notes.trim().take(500))
                put("updatedAt", FieldValue.serverTimestamp())
            }
            invoicesCol(uid, companyId).document(invoiceId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteInvoice(userId: String, companyId: String, invoiceId: String): Result<Unit> {
        val path = "users/$userId/companies/$companyId/invoices/$invoiceId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            invoicesCol(uid, companyId).document(invoiceId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Quotations ---

    fun observeQuotations(userId: String, companyId: String): Flow<List<Quotation>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/companies/$companyId/quotations"
        emitAll(
            quotationsCol(uid, companyId).snapshots()
                .map { snap ->
                    snap.toObjects(Quotation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.dateMillis }
                }
                .logFirestoreErrors(path, uid, OperationType.LIST)
        )
    }

    suspend fun createQuotation(userId: String, company: Company, quotation: Quotation): Result<String> {
        val docRef = quotationsCol(userId, company.id).document()
        val path = docRef.path
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(quotation.items.isNotEmpty()) { "Quotation must contain at least one item" }

            val batch = db.batch()
            val payload = buildMap<String, Any> {
                put("userId", uid)
                put("companyId", company.id)
                put("quotationNumber", quotation.quotationNumber.trim().take(40))
                put("dateMillis", quotation.dateMillis)
                if (quotation.validUntilMillis > 0L) put("validUntilMillis", quotation.validUntilMillis)
                if (quotation.partyId.isNotBlank()) put("partyId", quotation.partyId)
                put("partyName", quotation.partyName.trim().take(120))
                if (quotation.partyGstin.isNotBlank()) put("partyGstin", quotation.partyGstin.trim().uppercase().take(20))
                put("placeOfSupplyCode", quotation.placeOfSupplyCode.trim().padStart(2, '0').take(5))
                put("placeOfSupplyName", quotation.placeOfSupplyName.trim().take(60))
                put("interState", quotation.interState)
                put("items", quotation.items.take(50).map { it.toFirestoreMap() })
                put("taxableTotal", GstCalculator.round2(quotation.taxableTotal))
                put("cgstTotal", GstCalculator.round2(quotation.cgstTotal))
                put("sgstTotal", GstCalculator.round2(quotation.sgstTotal))
                put("igstTotal", GstCalculator.round2(quotation.igstTotal))
                put("cessTotal", GstCalculator.round2(quotation.cessTotal))
                put("roundOff", GstCalculator.round2(quotation.roundOff))
                put("grandTotal", GstCalculator.round2(quotation.grandTotal))
                put("status", quotation.status)
                if (quotation.notes.isNotBlank()) put("notes", quotation.notes.trim().take(500))
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            batch.set(docRef, payload)
            batch.update(
                companyDoc(uid, company.id),
                mapOf(
                    "nextQuotationNumber" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteQuotation(userId: String, companyId: String, quotationId: String): Result<Unit> {
        val path = "users/$userId/companies/$companyId/quotations/$quotationId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            quotationsCol(uid, companyId).document(quotationId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Purchases (Inward Supplies) ---

    fun observePurchases(userId: String, companyId: String): Flow<List<Purchase>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/companies/$companyId/purchases"
        emitAll(
            purchasesCol(uid, companyId).snapshots()
                .map { snap ->
                    snap.toObjects(Purchase::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.dateMillis }
                }
                .logFirestoreErrors(path, uid, OperationType.LIST)
        )
    }

    suspend fun createPurchase(
        userId: String,
        company: Company,
        purchase: Purchase,
        currentInventory: List<InventoryItem>
    ): Result<String> {
        val docRef = purchasesCol(userId, company.id).document()
        val path = docRef.path
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(purchase.items.isNotEmpty()) { "Purchase must contain at least one item" }

            val batch = db.batch()
            val payload = buildMap<String, Any> {
                put("userId", uid)
                put("companyId", company.id)
                put("billNumber", purchase.billNumber.trim().take(40))
                put("supplierInvoiceNo", purchase.supplierInvoiceNo.trim().ifBlank { purchase.billNumber }.take(40))
                put("dateMillis", purchase.dateMillis)
                if (purchase.partyId.isNotBlank()) put("partyId", purchase.partyId)
                put("partyName", purchase.partyName.trim().take(120))
                if (purchase.partyGstin.isNotBlank()) put("partyGstin", purchase.partyGstin.trim().uppercase().take(20))
                put("placeOfSupplyCode", purchase.placeOfSupplyCode.trim().padStart(2, '0').take(5))
                put("placeOfSupplyName", purchase.placeOfSupplyName.trim().take(60))
                put("supplyCategory", purchase.supplyCategory)
                put("interState", purchase.interState)
                put("itcEligible", purchase.itcEligible)
                put("items", purchase.items.take(50).map { it.toFirestoreMap() })
                put("taxableTotal", GstCalculator.round2(purchase.taxableTotal))
                put("cgstTotal", GstCalculator.round2(purchase.cgstTotal))
                put("sgstTotal", GstCalculator.round2(purchase.sgstTotal))
                put("igstTotal", GstCalculator.round2(purchase.igstTotal))
                put("cessTotal", GstCalculator.round2(purchase.cessTotal))
                put("roundOff", GstCalculator.round2(purchase.roundOff))
                put("grandTotal", GstCalculator.round2(purchase.grandTotal))
                put("paidAmount", GstCalculator.round2(purchase.paidAmount))
                put("paymentStatus", purchase.paymentStatus)
                if (purchase.notes.isNotBlank()) put("notes", purchase.notes.trim().take(500))
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            batch.set(docRef, payload)
            batch.update(
                companyDoc(uid, company.id),
                mapOf(
                    "nextPurchaseNumber" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Add purchased quantities to inventory stock
            val invById = currentInventory.associateBy { it.id }
            val qtyByItemId = purchase.items.filter { it.itemId.isNotBlank() }.groupBy { it.itemId }
            qtyByItemId.forEach { (itemId, lines) ->
                val invItem = invById[itemId]
                if (invItem != null) {
                    val boughtQty = lines.sumOf { it.quantity }
                    val newBal = GstCalculator.round2(invItem.currentStock + boughtQty)
                    batch.update(
                        inventoryCol(uid, company.id).document(itemId),
                        mapOf("currentStock" to newBal, "updatedAt" to FieldValue.serverTimestamp())
                    )
                    val movRef = movementsCol(uid, company.id).document()
                    batch.set(
                        movRef,
                        mapOf(
                            "userId" to uid,
                            "companyId" to company.id,
                            "itemId" to itemId,
                            "itemName" to invItem.name.take(120),
                            "movementType" to StockMovementType.PURCHASE_ENTRY.name,
                            "quantityDelta" to GstCalculator.round2(boughtQty),
                            "balanceAfter" to newBal,
                            "referenceNo" to purchase.billNumber.take(60),
                            "note" to "Purchased from ${purchase.partyName}".take(200),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            batch.commit().await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePurchasePayment(
        userId: String,
        companyId: String,
        purchaseId: String,
        paidAmount: Double,
        paymentStatus: String,
        itcEligible: Boolean
    ): Result<Unit> {
        val path = "users/$userId/companies/$companyId/purchases/$purchaseId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            purchasesCol(uid, companyId).document(purchaseId).update(
                mapOf(
                    "paidAmount" to GstCalculator.round2(paidAmount.coerceAtLeast(0.0)),
                    "paymentStatus" to paymentStatus,
                    "itcEligible" to itcEligible,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePurchase(userId: String, companyId: String, purchaseId: String): Result<Unit> {
        val path = "users/$userId/companies/$companyId/purchases/$purchaseId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            purchasesCol(uid, companyId).document(purchaseId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
