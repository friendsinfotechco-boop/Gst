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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.GstCalculator
import com.example.model.Company
import com.example.model.Invoice
import com.example.model.PaymentStatus
import com.example.model.Quotation
import com.example.model.QuotationStatus
import com.example.model.SupplyCategory
import com.example.print.GstPdfPrinter
import com.example.ui.components.EmptyLedgerState
import com.example.ui.components.LedgerCard
import com.example.ui.components.MonoAmountText
import com.example.ui.components.StatusPill
import com.example.ui.components.TaxSplitRow
import com.example.viewmodel.TaxLedgerViewModel

@Composable
fun BillingScreen(
    company: Company,
    invoices: List<Invoice>,
    quotations: List<Quotation>,
    viewModel: TaxLedgerViewModel,
    onCreateInvoice: () -> Unit,
    onCreateQuotation: () -> Unit
) {
    val context = LocalContext.current
    var selectedSegment by remember { mutableIntStateOf(0) } // 0 = Invoices, 1 = Quotations
    var searchQuery by remember { mutableStateOf("") }
    var invoiceFilter by remember { mutableStateOf("ALL") } // ALL, B2B, B2C, UNPAID
    var pendingDeleteId by remember { mutableStateOf<Pair<Boolean, String>?>(null) } // isInvoice to id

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
                modifier = Modifier.testTag("segment_invoices")
            ) {
                Text("Tax Invoices (${invoices.size})")
            }
            SegmentedButton(
                selected = selectedSegment == 1,
                onClick = { selectedSegment = 1 },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                modifier = Modifier.testTag("segment_quotations")
            ) {
                Text("Quotations (${quotations.size})")
            }
        }

        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search number, party name, or GSTIN") },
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
                listOf("ALL" to "All", "B2B" to "B2B", "B2C" to "B2C", "UNPAID" to "Unpaid").forEach { (key, label) ->
                    FilterChip(
                        selected = invoiceFilter == key,
                        onClick = { invoiceFilter = key },
                        label = { Text(label) }
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        if (selectedSegment == 0) {
            val filtered = remember(invoices, searchQuery, invoiceFilter) {
                val q = searchQuery.trim().lowercase()
                invoices.filter { inv ->
                    val matchesSearch = q.isBlank() ||
                        inv.invoiceNumber.lowercase().contains(q) ||
                        inv.partyName.lowercase().contains(q) ||
                        inv.partyGstin.lowercase().contains(q)
                    val matchesFilter = when (invoiceFilter) {
                        "B2B" -> inv.supplyCategory == SupplyCategory.B2B.name
                        "B2C" -> inv.supplyCategory == SupplyCategory.B2C.name
                        "UNPAID" -> inv.resolvedPaymentStatus() != PaymentStatus.PAID
                        else -> true
                    }
                    matchesSearch && matchesFilter
                }
            }

            if (filtered.isEmpty()) {
                EmptyLedgerState(
                    icon = Icons.Default.ReceiptLong,
                    title = "No matching invoices",
                    subtitle = "Create a GST Tax Invoice to calculate CGST/SGST or IGST and print A4 PDFs.",
                    actionLabel = "New Tax Invoice",
                    onAction = onCreateInvoice
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { inv ->
                        LedgerCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = inv.invoiceNumber,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        StatusPill(
                                            text = inv.supplyCategory,
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        StatusPill(
                                            text = inv.paymentStatus,
                                            containerColor = if (inv.resolvedPaymentStatus() == PaymentStatus.PAID) {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.tertiaryContainer
                                            },
                                            contentColor = if (inv.resolvedPaymentStatus() == PaymentStatus.PAID) {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onTertiaryContainer
                                            }
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(inv.partyName, style = MaterialTheme.typography.titleMedium)
                                    if (inv.partyGstin.isNotBlank()) {
                                        Text(
                                            text = "GSTIN: ${inv.partyGstin}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "${GstCalculator.formatDate(inv.dateMillis)} • ${inv.placeOfSupplyCode}-${inv.placeOfSupplyName} • ${inv.items.size} items",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                MonoAmountText(amount = inv.grandTotal)
                            }
                            Spacer(Modifier.height(8.dp))
                            TaxSplitRow(
                                interState = inv.interState,
                                cgst = inv.cgstTotal,
                                sgst = inv.sgstTotal,
                                igst = inv.igstTotal,
                                cess = inv.cessTotal
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilledTonalButton(
                                    onClick = { GstPdfPrinter.printInvoice(context, company, inv) },
                                    modifier = Modifier.testTag("print_invoice_${inv.invoiceNumber}")
                                ) {
                                    Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Print / PDF")
                                }
                                if (inv.resolvedPaymentStatus() != PaymentStatus.PAID) {
                                    FilledTonalButton(
                                        onClick = { viewModel.markInvoicePaid(company.id, inv) }
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Mark Paid")
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                IconButton(onClick = { pendingDeleteId = true to inv.id }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete invoice")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val filteredQtn = remember(quotations, searchQuery) {
                val q = searchQuery.trim().lowercase()
                quotations.filter {
                    q.isBlank() ||
                        it.quotationNumber.lowercase().contains(q) ||
                        it.partyName.lowercase().contains(q) ||
                        it.partyGstin.lowercase().contains(q)
                }
            }

            if (filteredQtn.isEmpty()) {
                EmptyLedgerState(
                    icon = Icons.Default.Description,
                    title = "No quotations yet",
                    subtitle = "Create GST quotations and convert accepted quotes into Tax Invoices in one tap.",
                    actionLabel = "New Quotation",
                    onAction = onCreateQuotation
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredQtn, key = { it.id }) { qtn ->
                        val isConverted = qtn.resolvedStatus() == QuotationStatus.CONVERTED
                        LedgerCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = qtn.quotationNumber,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        StatusPill(
                                            text = qtn.status,
                                            containerColor = if (isConverted) {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.primaryContainer
                                            },
                                            contentColor = if (isConverted) {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            }
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(qtn.partyName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "${GstCalculator.formatDate(qtn.dateMillis)} • ${qtn.placeOfSupplyCode}-${qtn.placeOfSupplyName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                MonoAmountText(amount = qtn.grandTotal)
                            }
                            Spacer(Modifier.height(8.dp))
                            TaxSplitRow(
                                interState = qtn.interState,
                                cgst = qtn.cgstTotal,
                                sgst = qtn.sgstTotal,
                                igst = qtn.igstTotal,
                                cess = qtn.cessTotal
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilledTonalButton(
                                    onClick = { GstPdfPrinter.printQuotation(context, company, qtn) }
                                ) {
                                    Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Print")
                                }
                                if (!isConverted) {
                                    Button(
                                        onClick = { viewModel.convertQuotationToInvoice(company, qtn) },
                                        modifier = Modifier.testTag("convert_quotation_${qtn.quotationNumber}")
                                    ) {
                                        Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("To Invoice")
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                IconButton(onClick = { pendingDeleteId = false to qtn.id }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete quotation")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDeleteId?.let { (isInvoice, id) ->
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text(if (isInvoice) "Delete Invoice?" else "Delete Quotation?") },
            text = { Text("This permanently removes the record from your ledger.") },
            confirmButton = {
                Button(
                    onClick = {
                        if (isInvoice) viewModel.deleteInvoice(company.id, id)
                        else viewModel.deleteQuotation(company.id, id)
                        pendingDeleteId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) { Text("Cancel") }
            }
        )
    }
}
