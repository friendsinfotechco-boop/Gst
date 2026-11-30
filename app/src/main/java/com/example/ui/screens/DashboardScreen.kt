package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.GstCalculator
import com.example.model.Company
import com.example.model.InventoryItem
import com.example.model.Invoice
import com.example.model.PaymentStatus
import com.example.model.Purchase
import com.example.print.GstPdfPrinter
import com.example.ui.components.CompanyLogoAvatar
import com.example.ui.components.EmptyLedgerState
import com.example.ui.components.LedgerCard
import com.example.ui.components.MonoAmountText
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TaxSplitRow
import com.example.viewmodel.ReportsBundle

@Composable
fun DashboardScreen(
    company: Company,
    invoices: List<Invoice>,
    purchases: List<Purchase>,
    inventory: List<InventoryItem>,
    reports: ReportsBundle,
    onCreateInvoice: () -> Unit,
    onCreateQuotation: () -> Unit,
    onCreatePurchase: () -> Unit,
    onOpenAddStock: () -> Unit,
    onOpenCalculator: () -> Unit,
    onOpenCompanySettings: () -> Unit,
    onOpenBillingTab: () -> Unit,
    onOpenInventoryTab: () -> Unit
) {
    val context = LocalContext.current
    val totalSales = invoices.sumOf { it.grandTotal }
    val totalPurchases = purchases.sumOf { it.grandTotal }
    val receivables = invoices.sumOf { (it.grandTotal - it.paidAmount).coerceAtLeast(0.0) }
    val lowStockItems = inventory.filter { it.currentStock <= it.minStockAlert }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Editorial Company Banner Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_gst_banner),
                    contentDescription = "Company GST Overview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(Color(0xF0092829), Color(0xCC0F3D3E))
                            )
                        )
                )
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompanyLogoAvatar(
                            logoBase64 = company.logoBase64,
                            companyName = company.name,
                            size = 48.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = company.name,
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (company.gstin.isNotBlank()) {
                                    "GSTIN: ${company.gstin} • ${company.stateCode}-${company.stateName}"
                                } else {
                                    "State: ${company.stateCode}-${company.stateName}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFD5ECEB)
                            )
                        }
                        Surface(
                            onClick = onOpenCompanySettings,
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0x33FFFFFF),
                            modifier = Modifier.testTag("dashboard_company_chip")
                        ) {
                            Text(
                                text = "Switch / Bank",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "NET GST PAYABLE (${reports.period.label.uppercase()})",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFA7F3D0)
                            )
                            Spacer(Modifier.height(2.dp))
                            MonoAmountText(
                                amount = reports.gstr3b.totalNetTaxPayable,
                                color = Color.White,
                                style = MaterialTheme.typography.headlineMedium
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "ELIGIBLE ITC",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFFDE68A)
                            )
                            Spacer(Modifier.height(2.dp))
                            MonoAmountText(
                                amount = reports.gstr3b.totalInputItc,
                                color = Color(0xFFFDE68A),
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                    }
                }
            }
        }

        // KPI Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LedgerCard(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Total Sales",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    MonoAmountText(
                        amount = totalSales,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${invoices.size} tax invoices",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LedgerCard(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Purchases",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    MonoAmountText(
                        amount = totalPurchases,
                        color = MaterialTheme.colorScheme.secondary,
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Receivables: ${GstCalculator.formatInr(receivables)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Quick Actions Grid
        item {
            SectionHeader(title = "Quick Actions")
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickActionTile(
                        icon = Icons.Default.ReceiptLong,
                        label = "New Invoice",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = onCreateInvoice,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_new_invoice")
                    )
                    QuickActionTile(
                        icon = Icons.Default.Description,
                        label = "Quotation",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        onClick = onCreateQuotation,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_new_quotation")
                    )
                    QuickActionTile(
                        icon = Icons.Default.ShoppingCart,
                        label = "Purchase Entry",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        onClick = onCreatePurchase,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_new_purchase")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickActionTile(
                        icon = Icons.Default.AddBox,
                        label = "Add Stock",
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = onOpenAddStock,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_add_stock")
                    )
                    QuickActionTile(
                        icon = Icons.Default.Calculate,
                        label = "Tax Calc",
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = onOpenCalculator,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_tax_calc")
                    )
                    QuickActionTile(
                        icon = Icons.Default.AccountBalance,
                        label = "Bank & Logo",
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = onOpenCompanySettings,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_company_bank")
                    )
                }
            }
        }

        // Low Stock Alerts
        if (lowStockItems.isNotEmpty()) {
            item {
                LedgerCard(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = "Low Stock",
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Low Stock Alert (${lowStockItems.size})",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        TextButton(onClick = onOpenInventoryTab) {
                            Text("Restock")
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    lowStockItems.take(3).forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${item.name} (HSN ${item.hsnCode})",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${GstCalculator.formatCompactNumber(item.currentStock)} ${item.unit}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Recent Tax Invoices
        item {
            SectionHeader(
                title = "Recent Tax Invoices",
                trailing = {
                    if (invoices.isNotEmpty()) {
                        TextButton(onClick = onOpenBillingTab) { Text("View All") }
                    }
                }
            )
        }

        if (invoices.isEmpty()) {
            item {
                EmptyLedgerState(
                    icon = Icons.Default.ReceiptLong,
                    title = "No GST invoices yet",
                    subtitle = "Create your first Tax Invoice with automatic CGST, SGST, or IGST calculation.",
                    actionLabel = "Create Tax Invoice",
                    onAction = onCreateInvoice
                )
            }
        } else {
            items(invoices.take(5).size) { index ->
                val inv = invoices[index]
                LedgerCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                            Text(
                                text = inv.partyName,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "${GstCalculator.formatDate(inv.dateMillis)} • ${inv.placeOfSupplyCode}-${inv.placeOfSupplyName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            MonoAmountText(amount = inv.grandTotal)
                            Spacer(Modifier.height(4.dp))
                            FilledTonalIconButton(
                                onClick = { GstPdfPrinter.printInvoice(context, company, inv) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Default.Print,
                                    contentDescription = "Print Invoice",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    TaxSplitRow(
                        interState = inv.interState,
                        cgst = inv.cgstTotal,
                        sgst = inv.sgstTotal,
                        igst = inv.igstTotal,
                        cess = inv.cessTotal
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(78.dp),
        shape = MaterialTheme.shapes.medium,
        color = containerColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
