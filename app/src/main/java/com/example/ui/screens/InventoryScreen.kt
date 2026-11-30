package com.example.ui.screens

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
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Search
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
import com.example.model.InventoryItem
import com.example.model.StockMovement
import com.example.model.StockMovementType
import com.example.ui.components.EmptyLedgerState
import com.example.ui.components.LedgerCard
import com.example.ui.components.MonoAmountText
import com.example.ui.components.StatusPill
import com.example.viewmodel.TaxLedgerViewModel

@Composable
fun InventoryScreen(
    company: Company,
    inventory: List<InventoryItem>,
    movements: List<StockMovement>,
    viewModel: TaxLedgerViewModel,
    showAddItemOnLaunch: Boolean = false,
    onConsumedAddTrigger: () -> Unit = {}
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Items & Stocks, 1 = Movement Log
    var searchQuery by remember { mutableStateOf("") }
    var lowStockOnly by remember { mutableStateOf(false) }

    var editingItem by remember { mutableStateOf<InventoryItem?>(null) }
    var adjustingStockItem by remember { mutableStateOf<InventoryItem?>(null) }
    var deletingItem by remember { mutableStateOf<InventoryItem?>(null) }

    if (showAddItemOnLaunch && editingItem == null) {
        editingItem = InventoryItem()
        onConsumedAddTrigger()
    }

    val totalStockValue = inventory.sumOf { (it.currentStock.coerceAtLeast(0.0)) * it.purchasePrice }
    val lowStockCount = inventory.count { it.currentStock <= it.minStockAlert }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LedgerCard(modifier = Modifier.weight(1f)) {
                Text("Stock Valuation", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(2.dp))
                MonoAmountText(amount = totalStockValue, style = MaterialTheme.typography.titleLarge)
                Text("${inventory.size} active SKUs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LedgerCard(modifier = Modifier.weight(1f)) {
                Text("Low Stock Alerts", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = lowStockCount.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    color = if (lowStockCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Bold
                )
                Text("Below reorder level", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Spacer(Modifier.height(10.dp))
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                shape = SegmentedButtonDefaults.itemShape(0, 2)
            ) {
                Text("Inventory & Stocks")
            }
            SegmentedButton(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                shape = SegmentedButtonDefaults.itemShape(1, 2)
            ) {
                Text("Stock Ledger (${movements.size})")
            }
        }

        Spacer(Modifier.height(10.dp))

        if (selectedTab == 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search name, HSN, or SKU") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = lowStockOnly,
                    onClick = { lowStockOnly = !lowStockOnly },
                    label = { Text("Low") }
                )
            }

            Spacer(Modifier.height(10.dp))

            val filtered = remember(inventory, searchQuery, lowStockOnly) {
                val q = searchQuery.trim().lowercase()
                inventory.filter { item ->
                    val matchesQ = q.isBlank() ||
                        item.name.lowercase().contains(q) ||
                        item.hsnCode.lowercase().contains(q) ||
                        item.sku.lowercase().contains(q)
                    val matchesLow = !lowStockOnly || item.currentStock <= item.minStockAlert
                    matchesQ && matchesLow
                }
            }

            if (filtered.isEmpty()) {
                EmptyLedgerState(
                    icon = Icons.Default.Inventory2,
                    title = "No inventory items",
                    subtitle = "Add products or services with HSN/SAC codes, GST rates, and opening stock.",
                    actionLabel = "Add Inventory Item",
                    onAction = { editingItem = InventoryItem() }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { item ->
                        val isLow = item.currentStock <= item.minStockAlert
                        LedgerCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "HSN ${item.hsnCode}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        StatusPill(
                                            text = "GST ${GstCalculator.formatCompactNumber(item.gstRate)}%",
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        if (isLow) {
                                            StatusPill(
                                                text = "LOW STOCK",
                                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(item.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "Sale: ${GstCalculator.formatInr(item.salePrice)} • Buy: ${GstCalculator.formatInr(item.purchasePrice)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "${GstCalculator.formatCompactNumber(item.currentStock)} ${item.unit}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isLow) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                                    )
                                    Text(
                                        text = "In Stock",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilledTonalButton(
                                    onClick = { adjustingStockItem = item },
                                    modifier = Modifier.testTag("add_stock_${item.name}")
                                ) {
                                    Icon(Icons.Default.AddBox, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("+ / - Stock")
                                }
                                IconButton(onClick = { editingItem = item }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit item")
                                }
                                Spacer(Modifier.weight(1f))
                                IconButton(onClick = { deletingItem = item }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete item")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (movements.isEmpty()) {
                EmptyLedgerState(
                    icon = Icons.Default.History,
                    title = "No stock movements yet",
                    subtitle = "Adding stocks, creating invoices, or entering purchases automatically logs movements here."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(movements, key = { it.id }) { mov ->
                        val isPositive = mov.quantityDelta >= 0.0
                        LedgerCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mov.itemName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "${mov.movementType} ${if (mov.referenceNo.isNotBlank()) "• ${mov.referenceNo}" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (mov.note.isNotBlank()) {
                                        Text(mov.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "${if (isPositive) "+" else ""}${GstCalculator.formatCompactNumber(mov.quantityDelta)}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isPositive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                                    )
                                    Text(
                                        text = "Bal: ${GstCalculator.formatCompactNumber(mov.balanceAfter)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingItem?.let { target ->
        InventoryItemEditorDialog(
            initialItem = target,
            onDismiss = { editingItem = null },
            onSave = { updated ->
                viewModel.saveInventoryItem(company.id, updated) {
                    editingItem = null
                }
            }
        )
    }

    adjustingStockItem?.let { item ->
        StockAdjustmentDialog(
            item = item,
            onDismiss = { adjustingStockItem = null },
            onConfirm = { type, delta, refNo, note ->
                viewModel.adjustStock(company.id, item, type, delta, refNo, note) {
                    adjustingStockItem = null
                }
            }
        )
    }

    deletingItem?.let { item ->
        AlertDialog(
            onDismissRequest = { deletingItem = null },
            title = { Text("Delete ${item.name}?") },
            text = { Text("Remove this item from your inventory catalog?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteInventoryItem(company.id, item.id)
                        deletingItem = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deletingItem = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun InventoryItemEditorDialog(
    initialItem: InventoryItem,
    onDismiss: () -> Unit,
    onSave: (InventoryItem) -> Unit
) {
    var name by remember { mutableStateOf(initialItem.name) }
    var sku by remember { mutableStateOf(initialItem.sku) }
    var hsnCode by remember { mutableStateOf(initialItem.hsnCode) }
    var unit by remember { mutableStateOf(initialItem.unit.ifBlank { "PCS" }) }
    var category by remember { mutableStateOf(initialItem.category) }
    var salePriceStr by remember { mutableStateOf(if (initialItem.salePrice > 0) initialItem.salePrice.toString() else "") }
    var purchasePriceStr by remember { mutableStateOf(if (initialItem.purchasePrice > 0) initialItem.purchasePrice.toString() else "") }
    var gstRate by remember { mutableStateOf(initialItem.gstRate) }
    var stockStr by remember { mutableStateOf(initialItem.currentStock.toString()) }
    var alertStr by remember { mutableStateOf(initialItem.minStockAlert.toString()) }
    var taxInclusive by remember { mutableStateOf(initialItem.taxInclusive) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialItem.id.isBlank()) "Add Inventory Item" else "Edit Inventory Item") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Item Name *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("inv_item_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = hsnCode,
                        onValueChange = { hsnCode = it.take(12) },
                        label = { Text("HSN / SAC *") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("inv_item_hsn_input")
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
                        value = sku,
                        onValueChange = { sku = it.take(24) },
                        label = { Text("SKU / Code") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it.take(30) },
                        label = { Text("Category") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = salePriceStr,
                        onValueChange = { salePriceStr = it },
                        label = { Text("Sale Price ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("inv_item_sale_price_input")
                    )
                    OutlinedTextField(
                        value = purchasePriceStr,
                        onValueChange = { purchasePriceStr = it },
                        label = { Text("Purchase ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("GST Tax Slab", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.0, 5.0, 12.0, 18.0, 28.0).forEach { rate ->
                        FilterChip(
                            selected = gstRate == rate,
                            onClick = { gstRate = rate },
                            label = { Text("${rate.toInt()}%") }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = stockStr,
                        onValueChange = { stockStr = it },
                        label = { Text(if (initialItem.id.isBlank()) "Opening Stock" else "Current Stock") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("inv_item_stock_input")
                    )
                    OutlinedTextField(
                        value = alertStr,
                        onValueChange = { alertStr = it },
                        label = { Text("Min Alert") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Prices are Tax-Inclusive", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = taxInclusive, onCheckedChange = { taxInclusive = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) return@Button
                    onSave(
                        initialItem.copy(
                            name = name.trim(),
                            sku = sku.trim(),
                            hsnCode = hsnCode.trim().ifBlank { "9999" },
                            unit = unit.trim().ifBlank { "PCS" },
                            category = category.trim(),
                            salePrice = salePriceStr.toDoubleOrNull() ?: 0.0,
                            purchasePrice = purchasePriceStr.toDoubleOrNull() ?: 0.0,
                            gstRate = gstRate,
                            currentStock = stockStr.toDoubleOrNull() ?: 0.0,
                            minStockAlert = (alertStr.toDoubleOrNull() ?: 5.0).coerceAtLeast(0.0),
                            taxInclusive = taxInclusive
                        )
                    )
                },
                modifier = Modifier.testTag("save_inventory_item_button")
            ) {
                Text("Save Item")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun StockAdjustmentDialog(
    item: InventoryItem,
    onDismiss: () -> Unit,
    onConfirm: (StockMovementType, Double, String, String) -> Unit
) {
    var mode by remember { mutableStateOf(StockMovementType.STOCK_IN) }
    var qtyStr by remember { mutableStateOf("") }
    var refNo by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adjust Stock: ${item.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Current Balance: ${GstCalculator.formatCompactNumber(item.currentStock)} ${item.unit}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mode == StockMovementType.STOCK_IN,
                        onClick = { mode = StockMovementType.STOCK_IN },
                        label = { Text("+ Add Stock") }
                    )
                    FilterChip(
                        selected = mode == StockMovementType.STOCK_OUT,
                        onClick = { mode = StockMovementType.STOCK_OUT },
                        label = { Text("- Reduce") }
                    )
                }
                OutlinedTextField(
                    value = qtyStr,
                    onValueChange = { qtyStr = it },
                    label = { Text("Quantity (${item.unit}) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("adjust_stock_qty_input")
                )
                OutlinedTextField(
                    value = refNo,
                    onValueChange = { refNo = it },
                    label = { Text("Challan / Batch Ref (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Reason / Note") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val qty = qtyStr.toDoubleOrNull() ?: 0.0
                    if (qty <= 0.0) return@Button
                    val delta = if (mode == StockMovementType.STOCK_OUT) -qty else qty
                    onConfirm(mode, delta, refNo, note)
                },
                modifier = Modifier.testTag("confirm_stock_adjust_button")
            ) {
                Text("Update Stock")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
