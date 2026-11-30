package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.model.Party
import com.example.model.PartyType
import com.example.model.PaymentStatus
import com.example.model.Purchase
import com.example.ui.components.EmptyLedgerState
import com.example.ui.components.GstStateSelectorField
import com.example.ui.components.LedgerCard
import com.example.ui.components.MonoAmountText
import com.example.ui.components.StatusPill
import com.example.ui.components.TaxSplitRow
import com.example.viewmodel.TaxLedgerViewModel

@Composable
fun PartiesAndPurchasesScreen(
    company: Company,
    parties: List<Party>,
    purchases: List<Purchase>,
    viewModel: TaxLedgerViewModel,
    onCreatePurchase: () -> Unit,
    showAddPartyOnLaunch: Boolean = false,
    onConsumedAddPartyTrigger: () -> Unit = {}
) {
    var selectedSegment by remember { mutableIntStateOf(0) } // 0 = Parties, 1 = Purchase Entry
    var searchQuery by remember { mutableStateOf("") }
    var partyTypeFilter by remember { mutableStateOf("ALL") }

    var editingParty by remember { mutableStateOf<Party?>(null) }
    var deletingParty by remember { mutableStateOf<Party?>(null) }
    var deletingPurchase by remember { mutableStateOf<Purchase?>(null) }

    if (showAddPartyOnLaunch && editingParty == null) {
        editingParty = Party(stateCode = company.stateCode, stateName = company.stateName)
        onConsumedAddPartyTrigger()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(10.dp))
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = selectedSegment == 0,
                onClick = { selectedSegment = 0 },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
                modifier = Modifier.testTag("segment_parties")
            ) {
                Text("Customers & Suppliers (${parties.size})")
            }
            SegmentedButton(
                selected = selectedSegment == 1,
                onClick = { selectedSegment = 1 },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                modifier = Modifier.testTag("segment_purchases")
            ) {
                Text("Purchase Entry (${purchases.size})")
            }
        }

        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text(if (selectedSegment == 0) "Search party name, GSTIN, or phone" else "Search supplier, bill no, or GSTIN")
            },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (selectedSegment == 0) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("ALL" to "All", "CUSTOMER" to "Customers", "SUPPLIER" to "Suppliers").forEach { (key, label) ->
                    FilterChip(
                        selected = partyTypeFilter == key,
                        onClick = { partyTypeFilter = key },
                        label = { Text(label) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            val filteredParties = remember(parties, searchQuery, partyTypeFilter) {
                val q = searchQuery.trim().lowercase()
                parties.filter { p ->
                    val matchesQ = q.isBlank() ||
                        p.name.lowercase().contains(q) ||
                        p.gstin.lowercase().contains(q) ||
                        p.phone.lowercase().contains(q)
                    val matchesType = when (partyTypeFilter) {
                        "CUSTOMER" -> p.partyType == PartyType.CUSTOMER.name || p.partyType == PartyType.BOTH.name
                        "SUPPLIER" -> p.partyType == PartyType.SUPPLIER.name || p.partyType == PartyType.BOTH.name
                        else -> true
                    }
                    matchesQ && matchesType
                }
            }

            if (filteredParties.isEmpty()) {
                EmptyLedgerState(
                    icon = Icons.Default.Groups,
                    title = "No customers or suppliers yet",
                    subtitle = "Save B2B GSTIN customers and suppliers for instant billing and GSTR-1/2 classification.",
                    actionLabel = "Add Party",
                    onAction = { editingParty = Party(stateCode = company.stateCode, stateName = company.stateName) }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredParties, key = { it.id }) { party ->
                        LedgerCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatusPill(
                                            text = party.partyType,
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        StatusPill(
                                            text = if (party.isRegisteredB2B()) "B2B GST" else "B2C",
                                            containerColor = if (party.isRegisteredB2B()) {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            },
                                            contentColor = if (party.isRegisteredB2B()) {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(party.name, style = MaterialTheme.typography.titleMedium)
                                    if (party.gstin.isNotBlank()) {
                                        Text(
                                            text = "GSTIN: ${party.gstin}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        text = "${party.stateCode}-${party.stateName}${if (party.phone.isNotBlank()) " • ${party.phone}" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row {
                                    IconButton(onClick = { editingParty = party }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit party")
                                    }
                                    IconButton(onClick = { deletingParty = party }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete party")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Spacer(Modifier.height(10.dp))
            val filteredPurchases = remember(purchases, searchQuery) {
                val q = searchQuery.trim().lowercase()
                purchases.filter { p ->
                    q.isBlank() ||
                        p.billNumber.lowercase().contains(q) ||
                        p.supplierInvoiceNo.lowercase().contains(q) ||
                        p.partyName.lowercase().contains(q) ||
                        p.partyGstin.lowercase().contains(q)
                }
            }

            if (filteredPurchases.isEmpty()) {
                EmptyLedgerState(
                    icon = Icons.Default.ShoppingCart,
                    title = "No purchase entries yet",
                    subtitle = "Record supplier purchase bills to add inventory stock and claim Input Tax Credit in GSTR-2/3B.",
                    actionLabel = "Record Purchase Entry",
                    onAction = onCreatePurchase
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredPurchases, key = { it.id }) { pur ->
                        LedgerCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = pur.billNumber,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        StatusPill(
                                            text = if (pur.itcEligible) "ITC Eligible" else "Ineligible ITC",
                                            containerColor = if (pur.itcEligible) {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            },
                                            contentColor = if (pur.itcEligible) {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(pur.partyName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "Supplier Bill: ${pur.supplierInvoiceNo} • ${GstCalculator.formatDate(pur.dateMillis)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                MonoAmountText(amount = pur.grandTotal)
                            }
                            Spacer(Modifier.height(8.dp))
                            TaxSplitRow(
                                interState = pur.interState,
                                cgst = pur.cgstTotal,
                                sgst = pur.sgstTotal,
                                igst = pur.igstTotal,
                                cess = pur.cessTotal
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        viewModel.togglePurchaseItcAndPaid(
                                            company.id,
                                            pur,
                                            itcEligible = !pur.itcEligible,
                                            paid = pur.resolvedPaymentStatus() == PaymentStatus.PAID
                                        )
                                    }
                                ) {
                                    Text(if (pur.itcEligible) "Disable ITC" else "Enable ITC")
                                }
                                if (pur.resolvedPaymentStatus() != PaymentStatus.PAID) {
                                    FilledTonalButton(
                                        onClick = {
                                            viewModel.togglePurchaseItcAndPaid(
                                                company.id,
                                                pur,
                                                itcEligible = pur.itcEligible,
                                                paid = true
                                            )
                                        }
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Paid")
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                IconButton(onClick = { deletingPurchase = pur }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete purchase")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingParty?.let { target ->
        PartyEditorDialog(
            initialParty = target,
            onDismiss = { editingParty = null },
            onSave = { updated ->
                viewModel.saveParty(company.id, updated) {
                    editingParty = null
                }
            }
        )
    }

    deletingParty?.let { p ->
        AlertDialog(
            onDismissRequest = { deletingParty = null },
            title = { Text("Delete ${p.name}?") },
            text = { Text("Existing invoices and purchases are preserved, but this party will be removed from your directory.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteParty(company.id, p.id)
                        deletingParty = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deletingParty = null }) { Text("Cancel") } }
        )
    }

    deletingPurchase?.let { pur ->
        AlertDialog(
            onDismissRequest = { deletingPurchase = null },
            title = { Text("Delete Purchase ${pur.billNumber}?") },
            text = { Text("This removes the purchase entry from GSTR-2/3B calculations.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deletePurchase(company.id, pur.id)
                        deletingPurchase = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deletingPurchase = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun PartyEditorDialog(
    initialParty: Party,
    onDismiss: () -> Unit,
    onSave: (Party) -> Unit
) {
    var name by remember { mutableStateOf(initialParty.name) }
    var partyType by remember { mutableStateOf(initialParty.resolvedType()) }
    var gstin by remember { mutableStateOf(initialParty.gstin) }
    var stateCode by remember { mutableStateOf(initialParty.stateCode.ifBlank { "27" }) }
    var stateName by remember { mutableStateOf(initialParty.stateName.ifBlank { "Maharashtra" }) }
    var phone by remember { mutableStateOf(initialParty.phone) }
    var email by remember { mutableStateOf(initialParty.email) }
    var address by remember { mutableStateOf(initialParty.billingAddress) }
    var balanceStr by remember { mutableStateOf(if (initialParty.openingBalance != 0.0) initialParty.openingBalance.toString() else "0") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialParty.id.isBlank()) "Add Customer / Supplier" else "Edit Party") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PartyType.entries.forEach { t ->
                        FilterChip(
                            selected = partyType == t,
                            onClick = { partyType = t },
                            label = { Text(t.name) }
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Party / Business Name *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("party_name_input")
                )
                OutlinedTextField(
                    value = gstin,
                    onValueChange = { raw ->
                        val up = raw.uppercase().take(15)
                        gstin = up
                        IndianGstStates.extractFromGstin(up)?.let {
                            stateCode = it.code
                            stateName = it.name
                        }
                    },
                    label = { Text("GSTIN (optional for B2C)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("party_gstin_input")
                )
                GstStateSelectorField(
                    selectedCode = stateCode,
                    selectedName = stateName,
                    onStateSelected = { c, n ->
                        stateCode = c
                        stateName = n
                    }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it.take(20) },
                        label = { Text("Phone") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = balanceStr,
                        onValueChange = { balanceStr = it },
                        label = { Text("Op. Bal ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                }
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Billing Address") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) return@Button
                    if (gstin.isNotBlank() && !GstCalculator.isValidGstin(gstin)) return@Button
                    onSave(
                        initialParty.copy(
                            name = name.trim(),
                            partyType = partyType.name,
                            gstin = gstin.trim().uppercase(),
                            stateCode = stateCode,
                            stateName = stateName,
                            phone = phone.trim(),
                            email = email.trim(),
                            billingAddress = address.trim(),
                            openingBalance = balanceStr.toDoubleOrNull() ?: 0.0
                        )
                    )
                },
                modifier = Modifier.testTag("save_party_button")
            ) {
                Text("Save Party")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
