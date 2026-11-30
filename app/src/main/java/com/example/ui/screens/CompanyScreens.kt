package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.GstCalculator
import com.example.model.Company
import com.example.model.IndianGstStates
import com.example.ui.components.CompanyLogoAvatar
import com.example.ui.components.GstStateSelectorField
import com.example.ui.components.LedgerCard
import com.example.ui.components.SectionHeader
import com.example.viewmodel.TaxLedgerViewModel
import kotlinx.coroutines.launch

@Composable
fun CompanyOnboardingScreen(
    viewModel: TaxLedgerViewModel,
    isBusy: Boolean,
    userEmail: String
) {
    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(modifier = Modifier.widthIn(max = 600.dp)) {
                Text(
                    text = "Set up your company",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Start a fresh GST workspace with your business state, GSTIN, company logo, and bank details.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                CompanyFormContent(
                    initialCompany = Company(email = userEmail),
                    viewModel = viewModel,
                    isBusy = isBusy,
                    submitLabel = "Create Fresh Workspace",
                    onSaved = {}
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompanyManagerScreen(
    companies: List<Company>,
    activeCompany: Company,
    viewModel: TaxLedgerViewModel,
    isBusy: Boolean,
    onClose: () -> Unit,
    onSignOut: () -> Unit
) {
    BackHandler { onClose() }

    var editingCompany by remember(activeCompany) { mutableStateOf<Company?>(null) }
    var showFreshResetConfirm by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when {
                            editingCompany?.id?.isBlank() == true -> "New Company (Fresh Data)"
                            editingCompany != null -> "Edit Company & Bank"
                            else -> "Companies & Workspace"
                        }
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (editingCompany != null) editingCompany = null else onClose()
                        },
                        modifier = Modifier.testTag("company_manager_back")
                    ) {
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
                modifier = Modifier.widthIn(max = 600.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                val target = editingCompany
                if (target != null) {
                    CompanyFormContent(
                        initialCompany = target,
                        viewModel = viewModel,
                        isBusy = isBusy,
                        submitLabel = if (target.id.isBlank()) "Create Fresh Company" else "Save Company Profile",
                        onSaved = { editingCompany = null }
                    )
                } else {
                    SectionHeader(
                        title = "Your Companies (${companies.size})",
                        subtitle = "Switch companies or launch a fresh workspace",
                        trailing = {
                            FilledTonalButton(
                                onClick = { editingCompany = Company() },
                                modifier = Modifier.testTag("add_new_company_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add Company")
                            }
                        }
                    )

                    companies.forEach { company ->
                        val isSelected = company.id == activeCompany.id
                        LedgerCard(
                            onClick = {
                                if (!isSelected) {
                                    viewModel.selectCompany(company.id)
                                }
                            },
                            containerColor = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CompanyLogoAvatar(
                                    logoBase64 = company.logoBase64,
                                    companyName = company.name,
                                    size = 46.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = company.name,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = if (company.gstin.isNotBlank()) {
                                            "GSTIN: ${company.gstin} • ${company.stateName}"
                                        } else {
                                            "Unregistered • ${company.stateCode}-${company.stateName}"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Active company",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            if (isSelected) {
                                Spacer(Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { editingCompany = company },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("edit_active_company_button")
                                    ) {
                                        Text("Edit Profile, Logo & Bank")
                                    }
                                    OutlinedButton(
                                        onClick = { showFreshResetConfirm = true },
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error
                                        ),
                                        modifier = Modifier.testTag("fresh_data_reset_button")
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Fresh Data")
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    LedgerCard {
                        Text(
                            text = "Account & Multi-User Session",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Sign out to switch Google user accounts cleanly without mixing company ledgers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = onSignOut,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sign_out_button")
                        ) {
                            Text("Sign Out / Switch Account")
                        }
                    }
                }
            }
        }
    }

    if (showFreshResetConfirm) {
        AlertDialog(
            onDismissRequest = { showFreshResetConfirm = false },
            title = { Text("Start Fresh Data?") },
            text = {
                Text(
                    "This clears all invoices, quotations, purchases, parties, inventory items, and stock movements for \"${activeCompany.name}\" and resets voucher counters to 0001. Your company profile, logo, and bank details are preserved."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showFreshResetConfirm = false
                        viewModel.resetCompanyFreshData(activeCompany.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_fresh_reset_button")
                ) {
                    Text("Clear & Start Fresh")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFreshResetConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun CompanyFormContent(
    initialCompany: Company,
    viewModel: TaxLedgerViewModel,
    isBusy: Boolean,
    submitLabel: String,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by remember(initialCompany) { mutableStateOf(initialCompany.name) }
    var gstin by remember(initialCompany) { mutableStateOf(initialCompany.gstin) }
    var pan by remember(initialCompany) { mutableStateOf(initialCompany.pan) }
    var stateCode by remember(initialCompany) { mutableStateOf(initialCompany.stateCode.ifBlank { "27" }) }
    var stateName by remember(initialCompany) { mutableStateOf(initialCompany.stateName.ifBlank { "Maharashtra" }) }
    var address by remember(initialCompany) { mutableStateOf(initialCompany.address) }
    var phone by remember(initialCompany) { mutableStateOf(initialCompany.phone) }
    var email by remember(initialCompany) { mutableStateOf(initialCompany.email) }

    var bankName by remember(initialCompany) { mutableStateOf(initialCompany.bankName) }
    var accountHolder by remember(initialCompany) { mutableStateOf(initialCompany.accountHolder) }
    var accountNumber by remember(initialCompany) { mutableStateOf(initialCompany.accountNumber) }
    var ifscCode by remember(initialCompany) { mutableStateOf(initialCompany.ifscCode) }
    var branchName by remember(initialCompany) { mutableStateOf(initialCompany.branchName) }
    var upiId by remember(initialCompany) { mutableStateOf(initialCompany.upiId) }

    var logoBase64 by remember(initialCompany) { mutableStateOf(initialCompany.logoBase64) }
    var invoicePrefix by remember(initialCompany) { mutableStateOf(initialCompany.invoicePrefix.ifBlank { "INV-" }) }
    var quotationPrefix by remember(initialCompany) { mutableStateOf(initialCompany.quotationPrefix.ifBlank { "QTN-" }) }
    var purchasePrefix by remember(initialCompany) { mutableStateOf(initialCompany.purchasePrefix.ifBlank { "PUR-" }) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val encoded = viewModel.encodeLogoFromUri(context, uri)
                if (encoded != null) {
                    logoBase64 = encoded
                    validationError = null
                } else {
                    validationError = "Could not process selected image. Try a smaller logo image."
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Logo Adding Card
        LedgerCard {
            Text("Company Logo", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CompanyLogoAvatar(logoBase64 = logoBase64, companyName = name, size = 64.dp)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.testTag("pick_company_logo_button")
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (logoBase64.isBlank()) "Add Logo" else "Change Logo")
                        }
                        if (logoBase64.isNotBlank()) {
                            IconButton(onClick = { logoBase64 = "" }) {
                                Icon(Icons.Default.DeleteSweep, contentDescription = "Remove logo")
                            }
                        }
                    }
                    Text(
                        text = "Shown on printed Tax Invoices & Quotations",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Business & GST Profile
        LedgerCard {
            Text("Business & GST Details", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Company / Trade Name *") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("company_name_input")
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = gstin,
                onValueChange = { raw ->
                    val up = raw.uppercase().take(15)
                    gstin = up
                    IndianGstStates.extractFromGstin(up)?.let {
                        stateCode = it.code
                        stateName = it.name
                    }
                    if (up.length >= 12 && pan.isBlank()) {
                        pan = up.substring(2, 12)
                    }
                },
                label = { Text("GSTIN (15-char, auto-detects State)") },
                placeholder = { Text("e.g. 27AABCU9603R1ZM") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("company_gstin_input")
            )
            Spacer(Modifier.height(10.dp))
            GstStateSelectorField(
                selectedCode = stateCode,
                selectedName = stateName,
                onStateSelected = { code, sName ->
                    stateCode = code
                    stateName = sName
                },
                label = "Origin State (determines CGST+SGST vs IGST)"
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pan,
                    onValueChange = { pan = it.uppercase().take(10) },
                    label = { Text("PAN") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.take(20) },
                    label = { Text("Phone") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Business Email") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text("Registered Address") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Bank Details Card
        LedgerCard {
            Text("Bank Details (for Invoices)", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = accountHolder,
                onValueChange = { accountHolder = it },
                label = { Text("Account Holder Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = bankName,
                    onValueChange = { bankName = it },
                    label = { Text("Bank Name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = branchName,
                    onValueChange = { branchName = it },
                    label = { Text("Branch") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = accountNumber,
                    onValueChange = { accountNumber = it },
                    label = { Text("Account Number") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("company_bank_account_input")
                )
                OutlinedTextField(
                    value = ifscCode,
                    onValueChange = { ifscCode = it.uppercase().take(15) },
                    label = { Text("IFSC Code") },
                    singleLine = true,
                    modifier = Modifier.weight(0.9f)
                )
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = upiId,
                onValueChange = { upiId = it },
                label = { Text("UPI ID (optional)") },
                placeholder = { Text("business@okaxis") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Voucher Prefixes
        LedgerCard {
            Text("Voucher Number Prefixes", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = invoicePrefix,
                    onValueChange = { invoicePrefix = it.take(12) },
                    label = { Text("Invoice") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = quotationPrefix,
                    onValueChange = { quotationPrefix = it.take(12) },
                    label = { Text("Quotation") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = purchasePrefix,
                    onValueChange = { purchasePrefix = it.take(12) },
                    label = { Text("Purchase") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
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
                if (name.isBlank()) {
                    validationError = "Please enter your company name."
                    return@Button
                }
                if (gstin.isNotBlank() && !GstCalculator.isValidGstin(gstin)) {
                    validationError = "GSTIN must be a valid 15-character format (e.g., 27AABCU9603R1ZM) or left blank."
                    return@Button
                }
                validationError = null
                viewModel.saveCompany(
                    initialCompany.copy(
                        name = name.trim(),
                        gstin = gstin.trim().uppercase(),
                        pan = pan.trim().uppercase(),
                        stateCode = stateCode,
                        stateName = stateName,
                        address = address.trim(),
                        phone = phone.trim(),
                        email = email.trim(),
                        bankName = bankName.trim(),
                        accountHolder = accountHolder.trim(),
                        accountNumber = accountNumber.trim(),
                        ifscCode = ifscCode.trim().uppercase(),
                        branchName = branchName.trim(),
                        upiId = upiId.trim(),
                        logoBase64 = logoBase64,
                        invoicePrefix = invoicePrefix.ifBlank { "INV-" },
                        quotationPrefix = quotationPrefix.ifBlank { "QTN-" },
                        purchasePrefix = purchasePrefix.ifBlank { "PUR-" }
                    ),
                    onSuccess = onSaved
                )
            },
            enabled = !isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("save_company_button")
        ) {
            if (isBusy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp
                )
            } else {
                Text(submitLabel)
            }
        }
    }
}
