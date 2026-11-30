package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.GstCalculator
import com.example.model.Company
import com.example.model.IndianGstStates
import com.example.model.InventoryItem
import com.example.model.Invoice
import com.example.model.LineItem
import com.example.model.Party
import com.example.model.PaymentStatus
import com.example.model.Purchase
import com.example.model.Quotation
import com.example.model.QuotationStatus
import com.example.model.SupplyCategory
import com.example.ui.components.GstStateSelectorField
import com.example.ui.components.LedgerCard
import com.example.ui.components.MonoAmountText
import com.example.ui.components.StatusPill
import com.example.ui.components.TaxSplitRow
import com.example.viewmodel.TaxLedgerViewModel

enum class DocumentMode {
    INVOICE, QUOTATION, PURCHASE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentEditorScreen(
    mode: DocumentMode,
    company: Company,
    parties: List<Party>,
    inventory: List<InventoryItem>,
    viewModel: TaxLedgerViewModel,
    isBusy: Boolean,
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    val defaultDocNo = when (mode) {
        DocumentMode.INVOICE -> "${company.invoicePrefix}${company.nextInvoiceNumber.toString().padStart(4, '0')}"
        DocumentMode.QUOTATION -> "${company.quotationPrefix}${company.nextQuotationNumber.toString().padStart(4, '0')}"
        DocumentMode.PURCHASE -> "${company.purchasePrefix}${company.nextPurchaseNumber.toString().padStart(4, '0')}"
    }

    var docNumber by remember { mutableStateOf(defaultDocNo) }
    var supplierInvoiceNo by remember { mutableStateOf("") }
    var selectedPartyId by remember { mutableStateOf("") }
    var partyName by remember { mutableStateOf("") }
    var partyGstin by remember { mutableStateOf("") }
    var posCode by remember { mutableStateOf(company.stateCode.ifBlank { "27" }) }
    var posName by remember { mutableStateOf(company.stateName.ifBlank { "Maharashtra" }) }
    var reverseCharge by remember { mutableStateOf(false) }
    var itcEligible by remember { mutableStateOf(true) }
    var markPaidImmediately by remember { mutableStateOf(mode == DocumentMode.PURCHASE) }
    var notes by remember { mutableStateOf("") }

    val lineItems = remember { mutableStateListOf<LineItem>() }
    var showPartyDropdown by remember { mutableStateOf(false) }
    var showAddLineDialog by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val interState = GstCalculator.isInterState(company.stateCode, posCode)
    val supplyCategory = if (partyGstin.trim().length == 15) SupplyCategory.B2B else SupplyCategory.B2C
    val totals = remember(lineItems.toList()) { GstCalculator.calculateTotals(lineItems) }

    fun updatePlaceOfSupply(newCode: String, newName: String) {
        posCode = newCode
        posName = newName
        val newInterState = GstCalculator.isInterState(company.stateCode, newCode)
        val recalculated = GstCalculator.recalculateLines(lineItems, newInterState)
        lineItems.clear()
        lineItems.addAll(recalculated)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when (mode) {
                            DocumentMode.INVOICE -> "New Tax Invoice"
                            DocumentMode.QUOTATION -> "New Quotation"
                            DocumentMode.PURCHASE -> "New Purchase Entry"
                        }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("doc_editor_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 640.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Document Header & Party
                LedgerCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (mode == DocumentMode.PURCHASE) "Supplier & Bill Details" else "Customer & Place of Supply",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill(
                                text = supplyCategory.name,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            StatusPill(
                                text = if (interState) "IGST" else "CGST+SGST",
                                containerColor = if (interState) {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                },
                                contentColor = if (interState) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                }
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = docNumber,
                            onValueChange = { docNumber = it },
                            label = { Text(if (mode == DocumentMode.PURCHASE) "Entry No." else "Voucher No.") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        if (mode == DocumentMode.PURCHASE) {
                            OutlinedTextField(
                                value = supplierInvoiceNo,
                                onValueChange = { supplierInvoiceNo = it },
                                label = { Text("Supplier Bill No. *") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("supplier_bill_no_input")
                            )
                        }
                    }

                    if (parties.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Box {
                            OutlinedButton(
                                onClick = { showPartyDropdown = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    if (selectedPartyId.isBlank()) {
                                        "Pick Saved ${if (mode == DocumentMode.PURCHASE) "Supplier" else "Customer"} (${parties.size})"
                                    } else {
                                        "Selected: $partyName (Tap to change)"
                                    }
                                )
                            }
                            DropdownMenu(
                                expanded = showPartyDropdown,
                                onDismissRequest = { showPartyDropdown = false }
                            ) {
                                parties.forEach { p ->
                                    DropdownMenuItem(
                                        text = {
                                            Text("${p.name}${if (p.gstin.isNotBlank()) " • ${p.gstin}" else ""}")
                                        },
                                        onClick = {
                                            selectedPartyId = p.id
                                            partyName = p.name
                                            partyGstin = p.gstin
                                            updatePlaceOfSupply(p.stateCode, p.stateName)
                                            showPartyDropdown = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = partyName,
                        onValueChange = { partyName = it },
                        label = { Text(if (mode == DocumentMode.PURCHASE) "Supplier Name *" else "Customer / Party Name *") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("doc_party_name_input")
                    )

                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = partyGstin,
                        onValueChange = { raw ->
                            val up = raw.uppercase().take(15)
                            partyGstin = up
                            IndianGstStates.extractFromGstin(up)?.let { st ->
                                updatePlaceOfSupply(st.code, st.name)
                            }
                        },
                        label = { Text("Party GSTIN (for B2B / GSTR-1 & GSTR-2)") },
                        placeholder = { Text("Leave blank for B2C / Unregistered") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("doc_party_gstin_input")
                    )

                    Spacer(Modifier.height(10.dp))
                    GstStateSelectorField(
                        selectedCode = posCode,
                        selectedName = posName,
                        onStateSelected = { c, n -> updatePlaceOfSupply(c, n) },
                        label = "Place of Supply (auto-switches CGST+SGST vs IGST)"
                    )
                }

                // Line Items Section
                LedgerCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Line Items (${lineItems.size})", style = MaterialTheme.typography.titleMedium)
                        FilledTonalButton(
                            onClick = { showAddLineDialog = true },
                            modifier = Modifier.testTag("add_line_item_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Item")
                        }
                    }

                    if (lineItems.isEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Tap \"Add Item\" to select from Inventory or enter a custom HSN item. Taxes compute in real time.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Spacer(Modifier.height(10.dp))
                        lineItems.forEachIndexed { index, item ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.name, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                text = "HSN ${item.hsnCode} • ${GstCalculator.formatCompactNumber(item.quantity)} ${item.unit} × ${GstCalculator.formatInr(item.rate)} (GST ${GstCalculator.formatCompactNumber(item.gstRate)}%)",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            MonoAmountText(amount = item.totalAmount, style = MaterialTheme.typography.titleSmall)
                                            IconButton(onClick = { lineItems.removeAt(index) }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Remove line item", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    TaxSplitRow(
                                        interState = interState,
                                        cgst = item.cgstAmount,
                                        sgst = item.sgstAmount,
                                        igst = item.igstAmount,
                                        cess = item.cessAmount
                                    )
                                }
                            }
                        }
                    }
                }

                // Real-time Tax Totals & Switches
                LedgerCard {
                    Text("Real-Time GST Summary", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    SummaryAmountLine("Taxable Value", totals.taxableTotal)
                    if (!interState) {
                        SummaryAmountLine("CGST (Central Tax)", totals.cgstTotal)
                        SummaryAmountLine("SGST / UTGST (State Tax)", totals.sgstTotal)
                    } else {
                        SummaryAmountLine("IGST (Integrated Tax)", totals.igstTotal)
                    }
                    if (totals.cessTotal > 0.0) {
                        SummaryAmountLine("GST Cess", totals.cessTotal)
                    }
                    if (totals.roundOff != 0.0) {
                        SummaryAmountLine("Round Off", totals.roundOff)
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Grand Total", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        MonoAmountText(
                            amount = totals.grandTotal,
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.headlineSmall
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    if (mode == DocumentMode.INVOICE) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Reverse Charge (RCM)", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = reverseCharge, onCheckedChange = { reverseCharge = it })
                        }
                    }
                    if (mode == DocumentMode.PURCHASE) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Eligible for Input Tax Credit (ITC)", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = itcEligible, onCheckedChange = { itcEligible = it })
                        }
                    }
                    if (mode != DocumentMode.QUOTATION) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Mark as Paid Immediately", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = markPaidImmediately, onCheckedChange = { markPaidImmediately = it })
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Terms / Notes (optional)") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (validationError != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = validationError ?: "",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Button(
                    onClick = {
                        if (partyName.isBlank()) {
                            validationError = "Please enter the party name."
                            return@Button
                        }
                        if (partyGstin.isNotBlank() && !GstCalculator.isValidGstin(partyGstin)) {
                            validationError = "GSTIN must be 15 characters (e.g. 27AAACM1234B1Z9) or blank."
                            return@Button
                        }
                        if (lineItems.isEmpty()) {
                            validationError = "Add at least one line item."
                            return@Button
                        }
                        if (mode == DocumentMode.PURCHASE && supplierInvoiceNo.isBlank()) {
                            validationError = "Please enter the supplier's bill/invoice number."
                            return@Button
                        }
                        validationError = null
                        val now = System.currentTimeMillis()
                        when (mode) {
                            DocumentMode.INVOICE -> {
                                val invoice = Invoice(
                                    companyId = company.id,
                                    invoiceNumber = docNumber.ifBlank { defaultDocNo },
                                    dateMillis = now,
                                    dueDateMillis = now + 15L * 24L * 3600L * 1000L,
                                    partyId = selectedPartyId,
                                    partyName = partyName.trim(),
                                    partyGstin = partyGstin.trim().uppercase(),
                                    placeOfSupplyCode = posCode,
                                    placeOfSupplyName = posName,
                                    supplyCategory = supplyCategory.name,
                                    interState = interState,
                                    reverseCharge = reverseCharge,
                                    items = lineItems.toList(),
                                    taxableTotal = totals.taxableTotal,
                                    cgstTotal = totals.cgstTotal,
                                    sgstTotal = totals.sgstTotal,
                                    igstTotal = totals.igstTotal,
                                    cessTotal = totals.cessTotal,
                                    roundOff = totals.roundOff,
                                    grandTotal = totals.grandTotal,
                                    paidAmount = if (markPaidImmediately) totals.grandTotal else 0.0,
                                    paymentStatus = if (markPaidImmediately) PaymentStatus.PAID.name else PaymentStatus.UNPAID.name,
                                    notes = notes.trim()
                                )
                                viewModel.createInvoice(company, invoice, onSuccess = onClose)
                            }
                            DocumentMode.QUOTATION -> {
                                val quotation = Quotation(
                                    companyId = company.id,
                                    quotationNumber = docNumber.ifBlank { defaultDocNo },
                                    dateMillis = now,
                                    validUntilMillis = now + 15L * 24L * 3600L * 1000L,
                                    partyId = selectedPartyId,
                                    partyName = partyName.trim(),
                                    partyGstin = partyGstin.trim().uppercase(),
                                    placeOfSupplyCode = posCode,
                                    placeOfSupplyName = posName,
                                    interState = interState,
                                    items = lineItems.toList(),
                                    taxableTotal = totals.taxableTotal,
                                    cgstTotal = totals.cgstTotal,
                                    sgstTotal = totals.sgstTotal,
                                    igstTotal = totals.igstTotal,
                                    cessTotal = totals.cessTotal,
                                    roundOff = totals.roundOff,
                                    grandTotal = totals.grandTotal,
                                    status = QuotationStatus.SENT.name,
                                    notes = notes.trim()
                                )
                                viewModel.createQuotation(company, quotation, onSuccess = onClose)
                            }
                            DocumentMode.PURCHASE -> {
                                val purchase = Purchase(
                                    companyId = company.id,
                                    billNumber = docNumber.ifBlank { defaultDocNo },
                                    supplierInvoiceNo = supplierInvoiceNo.trim(),
                                    dateMillis = now,
                                    partyId = selectedPartyId,
                                    partyName = partyName.trim(),
                                    partyGstin = partyGstin.trim().uppercase(),
                                    placeOfSupplyCode = posCode,
                                    placeOfSupplyName = posName,
                                    supplyCategory = supplyCategory.name,
                                    interState = interState,
                                    itcEligible = itcEligible,
                                    items = lineItems.toList(),
                                    taxableTotal = totals.taxableTotal,
                                    cgstTotal = totals.cgstTotal,
                                    sgstTotal = totals.sgstTotal,
                                    igstTotal = totals.igstTotal,
                                    cessTotal = totals.cessTotal,
                                    roundOff = totals.roundOff,
                                    grandTotal = totals.grandTotal,
                                    paidAmount = if (markPaidImmediately) totals.grandTotal else 0.0,
                                    paymentStatus = if (markPaidImmediately) PaymentStatus.PAID.name else PaymentStatus.UNPAID.name,
                                    notes = notes.trim()
                                )
                                viewModel.createPurchase(company, purchase, onSuccess = onClose)
                            }
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("save_document_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            when (mode) {
                                DocumentMode.INVOICE -> "Save Tax Invoice"
                                DocumentMode.QUOTATION -> "Save Quotation"
                                DocumentMode.PURCHASE -> "Save Purchase & Add Stock"
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAddLineDialog) {
        AddLineItemDialog(
            mode = mode,
            inventory = inventory,
            interState = interState,
            onDismiss = { showAddLineDialog = false },
            onAdd = { item ->
                lineItems.add(item)
                showAddLineDialog = false
            }
        )
    }
}

@Composable
private fun SummaryAmountLine(label: String, amount: Double) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        MonoAmountText(amount = amount, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun AddLineItemDialog(
    mode: DocumentMode,
    inventory: List<InventoryItem>,
    interState: Boolean,
    onDismiss: () -> Unit,
    onAdd: (LineItem) -> Unit
) {
    var selectedItemId by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var hsnCode by remember { mutableStateOf("8471") }
    var unit by remember { mutableStateOf("PCS") }
    var qtyStr by remember { mutableStateOf("1") }
    var rateStr by remember { mutableStateOf("") }
    var discountStr by remember { mutableStateOf("0") }
    var gstRate by remember { mutableStateOf(18.0) }
    var taxInclusive by remember { mutableStateOf(false) }
    var showInvPicker by remember { mutableStateOf(false) }

    val previewLine = GstCalculator.calculateLineItem(
        itemId = selectedItemId,
        name = name.ifBlank { "Preview" },
        hsnCode = hsnCode,
        unit = unit,
        quantity = qtyStr.toDoubleOrNull() ?: 0.0,
        rate = rateStr.toDoubleOrNull() ?: 0.0,
        discountPercent = discountStr.toDoubleOrNull() ?: 0.0,
        gstRate = gstRate,
        cessRate = 0.0,
        interState = interState,
        taxInclusive = taxInclusive
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Line Item") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (inventory.isNotEmpty()) {
                    Box {
                        FilledTonalButton(
                            onClick = { showInvPicker = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Inventory2, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pick from Inventory (${inventory.size})")
                        }
                        DropdownMenu(
                            expanded = showInvPicker,
                            onDismissRequest = { showInvPicker = false }
                        ) {
                            inventory.forEach { inv ->
                                DropdownMenuItem(
                                    text = {
                                        Text("${inv.name} (${GstCalculator.formatCompactNumber(inv.currentStock)} ${inv.unit})")
                                    },
                                    onClick = {
                                        selectedItemId = inv.id
                                        name = inv.name
                                        hsnCode = inv.hsnCode
                                        unit = inv.unit
                                        rateStr = if (mode == DocumentMode.PURCHASE) {
                                            inv.purchasePrice.toString()
                                        } else {
                                            inv.salePrice.toString()
                                        }
                                        gstRate = inv.gstRate
                                        taxInclusive = inv.taxInclusive
                                        showInvPicker = false
                                    }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Item / Service Name *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("line_item_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = hsnCode,
                        onValueChange = { hsnCode = it.take(12) },
                        label = { Text("HSN/SAC") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it.uppercase().take(8) },
                        label = { Text("Unit") },
                        singleLine = true,
                        modifier = Modifier.weight(0.7f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyStr,
                        onValueChange = { qtyStr = it },
                        label = { Text("Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(0.8f)
                            .testTag("line_item_qty_input")
                    )
                    OutlinedTextField(
                        value = rateStr,
                        onValueChange = { rateStr = it },
                        label = { Text("Rate ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("line_item_rate_input")
                    )
                    OutlinedTextField(
                        value = discountStr,
                        onValueChange = { discountStr = it },
                        label = { Text("Disc %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                }

                Text("GST Rate", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.0, 5.0, 12.0, 18.0, 28.0).forEach { rate ->
                        FilterChip(
                            selected = gstRate == rate,
                            onClick = { gstRate = rate },
                            label = { Text("${rate.toInt()}%") }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Rate is Tax-Inclusive", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = taxInclusive, onCheckedChange = { taxInclusive = it })
                }

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "Taxable: ${GstCalculator.formatInr(previewLine.taxableAmount)}  |  Total: ${GstCalculator.formatInr(previewLine.totalAmount)}",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(Modifier.height(4.dp))
                        TaxSplitRow(
                            interState = interState,
                            cgst = previewLine.cgstAmount,
                            sgst = previewLine.sgstAmount,
                            igst = previewLine.igstAmount
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val qty = qtyStr.toDoubleOrNull() ?: 0.0
                    val rate = rateStr.toDoubleOrNull() ?: -1.0
                    if (name.isBlank() || qty <= 0.0 || rate < 0.0) return@Button
                    onAdd(previewLine.copy(name = name.trim()))
                },
                modifier = Modifier.testTag("confirm_add_line_item")
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
