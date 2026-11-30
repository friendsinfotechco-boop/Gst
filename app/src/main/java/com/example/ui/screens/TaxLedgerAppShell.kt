package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.signOutUser
import com.example.model.Company
import com.example.model.UiState
import com.example.ui.components.CompanyLogoAvatar
import com.example.viewmodel.TaxLedgerViewModel

private enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD("Home", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    BILLING("Billing", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong),
    INVENTORY("Stock", Icons.Filled.Inventory2, Icons.Outlined.Inventory2),
    PARTIES("Parties", Icons.Filled.Groups, Icons.Outlined.Groups),
    REPORTS("GSTR", Icons.Filled.Assessment, Icons.Outlined.Assessment)
}

@Composable
fun TaxLedgerAppShell(
    viewModel: TaxLedgerViewModel,
    userEmail: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val workspaceUi by viewModel.workspaceState.collectAsStateWithLifecycle()
    val partiesUi by viewModel.partiesState.collectAsStateWithLifecycle()
    val inventoryUi by viewModel.inventoryState.collectAsStateWithLifecycle()
    val movementsUi by viewModel.stockMovementsState.collectAsStateWithLifecycle()
    val invoicesUi by viewModel.invoicesState.collectAsStateWithLifecycle()
    val quotationsUi by viewModel.quotationsState.collectAsStateWithLifecycle()
    val purchasesUi by viewModel.purchasesState.collectAsStateWithLifecycle()
    val reports by viewModel.reportsState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    when (val ws = workspaceUi) {
        is UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        is UiState.Error -> {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Unable to load workspace", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.size(8.dp))
                    Text(ws.message, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.size(16.dp))
                    Button(
                        onClick = { signOutUser(credentialManager, scope) }
                    ) {
                        Text("Sign Out")
                    }
                }
            }
        }
        is UiState.Success -> {
            val activeCompany = ws.data.activeCompany
            if (activeCompany == null) {
                CompanyOnboardingScreen(
                    viewModel = viewModel,
                    isBusy = isBusy,
                    userEmail = userEmail
                )
            } else {
                AuthenticatedWorkspace(
                    company = activeCompany,
                    companies = ws.data.companies,
                    parties = (partiesUi as? UiState.Success)?.data.orEmpty(),
                    inventory = (inventoryUi as? UiState.Success)?.data.orEmpty(),
                    movements = (movementsUi as? UiState.Success)?.data.orEmpty(),
                    invoices = (invoicesUi as? UiState.Success)?.data.orEmpty(),
                    quotations = (quotationsUi as? UiState.Success)?.data.orEmpty(),
                    purchases = (purchasesUi as? UiState.Success)?.data.orEmpty(),
                    reports = reports,
                    viewModel = viewModel,
                    isBusy = isBusy,
                    snackbarHostState = snackbarHostState,
                    onSignOut = { signOutUser(credentialManager, scope) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedWorkspace(
    company: Company,
    companies: List<Company>,
    parties: List<com.example.model.Party>,
    inventory: List<com.example.model.InventoryItem>,
    movements: List<com.example.model.StockMovement>,
    invoices: List<com.example.model.Invoice>,
    quotations: List<com.example.model.Quotation>,
    purchases: List<com.example.model.Purchase>,
    reports: com.example.viewmodel.ReportsBundle,
    viewModel: TaxLedgerViewModel,
    isBusy: Boolean,
    snackbarHostState: SnackbarHostState,
    onSignOut: () -> Unit
) {
    var activeTab by remember { mutableStateOf(MainTab.DASHBOARD) }
    var reportInitialSubTab by remember { mutableIntStateOf(0) }
    var docEditorMode by remember { mutableStateOf<DocumentMode?>(null) }
    var showCompanyManager by remember { mutableStateOf(false) }
    var triggerAddInventory by remember { mutableStateOf(false) }
    var triggerAddParty by remember { mutableStateOf(false) }
    var showFabMenu by remember { mutableStateOf(false) }

    val openDoc = docEditorMode
    if (openDoc != null) {
        DocumentEditorScreen(
            mode = openDoc,
            company = company,
            parties = parties,
            inventory = inventory,
            viewModel = viewModel,
            isBusy = isBusy,
            onClose = { docEditorMode = null }
        )
        return
    }

    if (showCompanyManager) {
        CompanyManagerScreen(
            companies = companies,
            activeCompany = company,
            viewModel = viewModel,
            isBusy = isBusy,
            onClose = { showCompanyManager = false },
            onSignOut = onSignOut
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clickable { showCompanyManager = true }
                                .testTag("topbar_company_switcher")
                        ) {
                            CompanyLogoAvatar(
                                logoBase64 = company.logoBase64,
                                companyName = company.name,
                                size = 34.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = company.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Icon(
                                        Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Switch company",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = if (company.gstin.isNotBlank()) company.gstin else "${company.stateCode}-${company.stateName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    actions = {
                        Surface(
                            onClick = { showCompanyManager = true },
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.padding(end = 12.dp)
                        ) {
                            Text(
                                text = "Companies (${companies.size})",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        MainTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (activeTab != MainTab.REPORTS) {
                    Box {
                        ExtendedFloatingActionButton(
                            onClick = {
                                when (activeTab) {
                                    MainTab.DASHBOARD -> showFabMenu = true
                                    MainTab.BILLING -> showFabMenu = true
                                    MainTab.INVENTORY -> triggerAddInventory = true
                                    MainTab.PARTIES -> showFabMenu = true
                                    MainTab.REPORTS -> Unit
                                }
                            },
                            icon = { Icon(Icons.Default.Add, contentDescription = "Create") },
                            text = {
                                Text(
                                    when (activeTab) {
                                        MainTab.DASHBOARD -> "New Entry"
                                        MainTab.BILLING -> "New Bill"
                                        MainTab.INVENTORY -> "Add Item"
                                        MainTab.PARTIES -> "New Party / Buy"
                                        MainTab.REPORTS -> ""
                                    }
                                )
                            },
                            modifier = Modifier.testTag("primary_fab")
                        )
                        DropdownMenu(
                            expanded = showFabMenu,
                            onDismissRequest = { showFabMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("New Tax Invoice") },
                                onClick = {
                                    showFabMenu = false
                                    docEditorMode = DocumentMode.INVOICE
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("New Quotation") },
                                onClick = {
                                    showFabMenu = false
                                    docEditorMode = DocumentMode.QUOTATION
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Record Purchase Entry") },
                                onClick = {
                                    showFabMenu = false
                                    docEditorMode = DocumentMode.PURCHASE
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Add Customer / Supplier") },
                                onClick = {
                                    showFabMenu = false
                                    activeTab = MainTab.PARTIES
                                    triggerAddParty = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Add Inventory Item") },
                                onClick = {
                                    showFabMenu = false
                                    activeTab = MainTab.INVENTORY
                                    triggerAddInventory = true
                                }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        MainTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (activeTab) {
                        MainTab.DASHBOARD -> DashboardScreen(
                            company = company,
                            invoices = invoices,
                            purchases = purchases,
                            inventory = inventory,
                            reports = reports,
                            onCreateInvoice = { docEditorMode = DocumentMode.INVOICE },
                            onCreateQuotation = { docEditorMode = DocumentMode.QUOTATION },
                            onCreatePurchase = { docEditorMode = DocumentMode.PURCHASE },
                            onOpenAddStock = { activeTab = MainTab.INVENTORY },
                            onOpenCalculator = {
                                reportInitialSubTab = 4
                                activeTab = MainTab.REPORTS
                            },
                            onOpenCompanySettings = { showCompanyManager = true },
                            onOpenBillingTab = { activeTab = MainTab.BILLING },
                            onOpenInventoryTab = { activeTab = MainTab.INVENTORY }
                        )
                        MainTab.BILLING -> BillingScreen(
                            company = company,
                            invoices = invoices,
                            quotations = quotations,
                            viewModel = viewModel,
                            onCreateInvoice = { docEditorMode = DocumentMode.INVOICE },
                            onCreateQuotation = { docEditorMode = DocumentMode.QUOTATION }
                        )
                        MainTab.INVENTORY -> InventoryScreen(
                            company = company,
                            inventory = inventory,
                            movements = movements,
                            viewModel = viewModel,
                            showAddItemOnLaunch = triggerAddInventory,
                            onConsumedAddTrigger = { triggerAddInventory = false }
                        )
                        MainTab.PARTIES -> PartiesAndPurchasesScreen(
                            company = company,
                            parties = parties,
                            purchases = purchases,
                            viewModel = viewModel,
                            onCreatePurchase = { docEditorMode = DocumentMode.PURCHASE },
                            showAddPartyOnLaunch = triggerAddParty,
                            onConsumedAddPartyTrigger = { triggerAddParty = false }
                        )
                        MainTab.REPORTS -> ReportsAndCalculatorScreen(
                            company = company,
                            reports = reports,
                            viewModel = viewModel,
                            initialSubTab = reportInitialSubTab
                        )
                    }
                }
            }
        }
    }
}
