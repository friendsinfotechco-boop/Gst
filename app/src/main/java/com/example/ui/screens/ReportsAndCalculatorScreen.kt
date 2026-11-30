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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.GstCalculator
import com.example.model.Company
import com.example.print.GstPdfPrinter
import com.example.ui.components.LedgerCard
import com.example.ui.components.MonoAmountText
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TaxSplitRow
import com.example.viewmodel.ReportPeriod
import com.example.viewmodel.ReportsBundle
import com.example.viewmodel.TaxLedgerViewModel

@Composable
fun ReportsAndCalculatorScreen(
    company: Company,
    reports: ReportsBundle,
    viewModel: TaxLedgerViewModel,
    initialSubTab: Int = 0
) {
    val context = LocalContext.current
    var subTab by remember(initialSubTab) { mutableIntStateOf(initialSubTab) }
    val subTabs = listOf("GSTR-3B", "GSTR-1", "GSTR-2", "GST B2B", "Tax Calc")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(10.dp))

        // Period Filter + Print Report Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ReportPeriod.entries.forEach { period ->
                    FilterChip(
                        selected = reports.period == period,
                        onClick = { viewModel.setReportPeriod(period) },
                        label = { Text(period.label) }
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(
                onClick = {
                    GstPdfPrinter.printGstReport(
                        context = context,
                        company = company,
                        periodLabel = reports.period.label,
                        gstr1 = reports.gstr1,
                        gstr2 = reports.gstr2,
                        gstr3b = reports.gstr3b
                    )
                },
                modifier = Modifier.testTag("print_gst_report_button")
            ) {
                Icon(Icons.Default.Print, contentDescription = "Print GSTR Report", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Print")
            }
        }

        Spacer(Modifier.height(8.dp))

        // Module Sub-Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            subTabs.forEachIndexed { idx, label ->
                FilterChip(
                    selected = subTab == idx,
                    onClick = { subTab = idx },
                    label = { Text(label) },
                    modifier = Modifier.testTag("report_tab_${label.lowercase().replace(" ", "_")}")
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        when (subTab) {
            0 -> Gstr3bView(reports)
            1 -> Gstr1View(reports)
            2 -> Gstr2View(reports)
            3 -> GstB2bView(reports)
            else -> RealTimeTaxCalculatorView()
        }
    }
}

@Composable
private fun Gstr3bView(reports: ReportsBundle) {
    val s = reports.gstr3b
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LedgerCard(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)) {
                Text("GSTR-3B Net Tax Payable", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                MonoAmountText(
                    amount = s.totalNetTaxPayable,
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Output Liability: ${GstCalculator.formatInr(s.totalOutputTax)}", style = MaterialTheme.typography.bodySmall)
                    Text("Input ITC: ${GstCalculator.formatInr(s.totalInputItc)}", style = MaterialTheme.typography.bodySmall)
                }
                if (s.carriedForwardItc > 0.0) {
                    Spacer(Modifier.height(4.dp))
                    StatusPill(
                        text = "Excess ITC Carried Forward: ${GstCalculator.formatInr(s.carriedForwardItc)}",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }
        item {
            LedgerCard {
                Text("3.1 Outward Taxable Supplies", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                ReportMetricRow("Taxable Value", s.outwardTaxable)
                ReportMetricRow("IGST Liability", s.outwardIgst)
                ReportMetricRow("CGST Liability", s.outwardCgst)
                ReportMetricRow("SGST / UTGST Liability", s.outwardSgst)
                if (s.outwardCess > 0.0) ReportMetricRow("Cess Liability", s.outwardCess)
            }
        }
        item {
            LedgerCard {
                Text("4. Eligible Input Tax Credit (ITC)", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                ReportMetricRow("IGST Input Credit", s.inwardItcIgst)
                ReportMetricRow("CGST Input Credit", s.inwardItcCgst)
                ReportMetricRow("SGST Input Credit", s.inwardItcSgst)
                if (s.inwardItcCess > 0.0) ReportMetricRow("Cess Credit", s.inwardItcCess)
            }
        }
        item {
            LedgerCard {
                Text("6.1 Tax Set-Off & Cash Payable", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                ReportMetricRow("Net IGST Payable", s.netIgstPayable, bold = true)
                ReportMetricRow("Net CGST Payable", s.netCgstPayable, bold = true)
                ReportMetricRow("Net SGST Payable", s.netSgstPayable, bold = true)
                if (s.netCessPayable > 0.0) ReportMetricRow("Net Cess Payable", s.netCessPayable, bold = true)
            }
        }
    }
}

@Composable
private fun Gstr1View(reports: ReportsBundle) {
    val g1 = reports.gstr1
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LedgerCard {
                Text("GSTR-1 Outward Summary", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                ReportMetricRow("Total Taxable Outward", g1.totalTaxable)
                ReportMetricRow("Total Output Tax", g1.totalTax)
                ReportMetricRow("Total Invoice Value", g1.grandTotal, bold = true)
            }
        }
        item {
            SectionHeader(
                title = "4A/4B B2B Invoices (${g1.b2bInvoices.size})",
                subtitle = "Registered GSTIN outward supplies"
            )
        }
        if (g1.b2bInvoices.isEmpty()) {
            item {
                LedgerCard {
                    Text("No B2B invoices in this period.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            items(g1.b2bInvoices.size) { idx ->
                val inv = g1.b2bInvoices[idx]
                LedgerCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(inv.partyName, style = MaterialTheme.typography.titleSmall)
                            Text("GSTIN: ${inv.partyGstin} • ${inv.invoiceNumber}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        MonoAmountText(amount = inv.grandTotal)
                    }
                    Spacer(Modifier.height(6.dp))
                    TaxSplitRow(inv.interState, inv.cgstTotal, inv.sgstTotal, inv.igstTotal, inv.cessTotal)
                }
            }
        }
        item {
            SectionHeader(
                title = "7. B2C Supplies (${g1.b2cRows.size} slabs)",
                subtitle = "Grouped by Place of Supply & GST Rate"
            )
        }
        if (g1.b2cRows.isEmpty()) {
            item {
                LedgerCard {
                    Text("No B2C supplies in this period.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            items(g1.b2cRows.size) { idx ->
                val row = g1.b2cRows[idx]
                LedgerCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${row.stateCode}-${row.stateName} (${GstCalculator.formatCompactNumber(row.gstRate)}%)", style = MaterialTheme.typography.titleSmall)
                        MonoAmountText(amount = row.totalValue)
                    }
                    Text("Taxable: ${GstCalculator.formatInr(row.taxableValue)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            SectionHeader(
                title = "12. HSN-wise Summary (${g1.hsnRows.size})",
                subtitle = "Quantity, taxable value & tax by HSN/SAC"
            )
        }
        items(g1.hsnRows.size) { idx ->
            val h = g1.hsnRows[idx]
            LedgerCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("HSN ${h.hsnCode} (${GstCalculator.formatCompactNumber(h.totalQuantity)} ${h.unit})", style = MaterialTheme.typography.titleSmall)
                    MonoAmountText(amount = h.totalValue)
                }
                Text(
                    text = "Taxable: ${GstCalculator.formatInr(h.taxableValue)} • Tax: ${GstCalculator.formatInr(h.totalTax)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun Gstr2View(reports: ReportsBundle) {
    val g2 = reports.gstr2
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LedgerCard {
                Text("GSTR-2 Inward Supplies & ITC", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                ReportMetricRow("Eligible Taxable Value", g2.eligibleTaxable)
                ReportMetricRow("CGST ITC", g2.eligibleCgstItc)
                ReportMetricRow("SGST ITC", g2.eligibleSgstItc)
                ReportMetricRow("IGST ITC", g2.eligibleIgstItc)
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                ReportMetricRow("Total Eligible ITC", g2.totalEligibleItc, bold = true)
                ReportMetricRow("Total Purchase Value", g2.totalPurchaseValue)
            }
        }
        item {
            SectionHeader(title = "B2B Purchase Bills (${g2.b2bPurchases.size})")
        }
        items(g2.b2bPurchases.size) { idx ->
            val pur = g2.b2bPurchases[idx]
            LedgerCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(pur.partyName, style = MaterialTheme.typography.titleSmall)
                        Text("GSTIN: ${pur.partyGstin} • Bill ${pur.supplierInvoiceNo}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    MonoAmountText(amount = pur.grandTotal)
                }
                Spacer(Modifier.height(6.dp))
                TaxSplitRow(pur.interState, pur.cgstTotal, pur.sgstTotal, pur.igstTotal, pur.cessTotal)
            }
        }
    }
}

@Composable
private fun GstB2bView(reports: ReportsBundle) {
    val b2bSales = reports.gstr1.b2bInvoices
    val b2bPurchases = reports.gstr2.b2bPurchases
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            LedgerCard {
                Text("GST B2B Register", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                ReportMetricRow("B2B Outward Sales (${b2bSales.size})", reports.gstr1.b2bTotal)
                ReportMetricRow("B2B Inward Purchases (${b2bPurchases.size})", b2bPurchases.sumOf { it.grandTotal })
            }
        }
        item {
            SectionHeader(title = "B2B Outward Invoices")
        }
        if (b2bSales.isEmpty()) {
            item {
                LedgerCard {
                    Text("No B2B sales recorded for this period.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            items(b2bSales.size) { idx ->
                val inv = b2bSales[idx]
                LedgerCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${inv.invoiceNumber} • ${inv.partyName}", style = MaterialTheme.typography.titleSmall)
                            Text("GSTIN: ${inv.partyGstin}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        MonoAmountText(amount = inv.grandTotal)
                    }
                }
            }
        }
        item {
            SectionHeader(title = "B2B Inward Purchases")
        }
        if (b2bPurchases.isEmpty()) {
            item {
                LedgerCard {
                    Text("No B2B purchases recorded for this period.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            items(b2bPurchases.size) { idx ->
                val pur = b2bPurchases[idx]
                LedgerCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${pur.supplierInvoiceNo} • ${pur.partyName}", style = MaterialTheme.typography.titleSmall)
                            Text("GSTIN: ${pur.partyGstin}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        }
                        MonoAmountText(amount = pur.grandTotal)
                    }
                }
            }
        }
    }
}

@Composable
private fun RealTimeTaxCalculatorView() {
    var amountStr by remember { mutableStateOf("10000") }
    var qtyStr by remember { mutableStateOf("1") }
    var discountStr by remember { mutableStateOf("0") }
    var gstRate by remember { mutableStateOf(18.0) }
    var cessStr by remember { mutableStateOf("0") }
    var interState by remember { mutableStateOf(false) }
    var taxInclusive by remember { mutableStateOf(false) }

    val result = GstCalculator.calculateLineItem(
        itemId = "",
        name = "Calc",
        hsnCode = "",
        unit = "PCS",
        quantity = qtyStr.toDoubleOrNull() ?: 1.0,
        rate = amountStr.toDoubleOrNull() ?: 0.0,
        discountPercent = discountStr.toDoubleOrNull() ?: 0.0,
        gstRate = gstRate,
        cessRate = cessStr.toDoubleOrNull() ?: 0.0,
        interState = interState,
        taxInclusive = taxInclusive
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LedgerCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Calculate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("Real-Time GST Tax Calculator", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it },
                        label = { Text("Unit Price / Amount ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag("calc_amount_input")
                    )
                    OutlinedTextField(
                        value = qtyStr,
                        onValueChange = { qtyStr = it },
                        label = { Text("Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(0.6f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = discountStr,
                        onValueChange = { discountStr = it },
                        label = { Text("Discount %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = cessStr,
                        onValueChange = { cessStr = it },
                        label = { Text("Cess %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text("Select GST Slab", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0.0, 5.0, 12.0, 18.0, 28.0).forEach { rate ->
                        FilterChip(
                            selected = gstRate == rate,
                            onClick = { gstRate = rate },
                            label = { Text("${rate.toInt()}%") }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Inter-State Supply (IGST instead of CGST+SGST)", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = interState, onCheckedChange = { interState = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Price is Tax-Inclusive (Reverse Calculate)", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = taxInclusive, onCheckedChange = { taxInclusive = it })
                }
            }
        }
        item {
            LedgerCard(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)) {
                Text("Live Breakdown", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                ReportMetricRow("Taxable Value", result.taxableAmount)
                if (!interState) {
                    ReportMetricRow("CGST (${GstCalculator.formatCompactNumber(gstRate / 2.0)}%)", result.cgstAmount)
                    ReportMetricRow("SGST (${GstCalculator.formatCompactNumber(gstRate / 2.0)}%)", result.sgstAmount)
                } else {
                    ReportMetricRow("IGST (${GstCalculator.formatCompactNumber(gstRate)}%)", result.igstAmount)
                }
                if (result.cessAmount > 0.0) {
                    ReportMetricRow("Cess", result.cessAmount)
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Net Total", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    MonoAmountText(
                        amount = result.totalAmount,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun ReportMetricRow(label: String, amount: Double, bold: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = if (bold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
        MonoAmountText(
            amount = amount,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium
        )
    }
}
