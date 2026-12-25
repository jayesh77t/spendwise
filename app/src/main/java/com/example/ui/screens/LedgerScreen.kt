package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.DefaultCatalog
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionSource
import com.example.data.local.TransactionType
import com.example.domain.FinancialEngine
import com.example.ocr.ScannedReceiptResult
import com.example.ui.MainUiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.TransactionRow
import java.util.UUID

@Composable
fun LedgerScreen(
    state: MainUiState,
    initialCategoryFilter: String?,
    onClearCategoryFilter: () -> Unit,
    onAddClick: () -> Unit,
    onTransferClick: () -> Unit,
    onEditClick: (TransactionEntity) -> Unit,
    onDeleteWithUndo: (TransactionEntity) -> Unit,
    onDuplicate: (TransactionEntity) -> Unit,
    onBulkDelete: (Set<String>) -> Unit,
    onScanReceipt: (android.net.Uri) -> Unit,
    modifier: Modifier = Modifier,
) {
    val catMap = state.categories.associateBy { it.id }
    var search by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf("ALL") }
    var sortOrder by remember { mutableStateOf("DATE_DESC") }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var detailTx by remember { mutableStateOf<TransactionEntity?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onScanReceipt(uri)
    }

    val filtered = remember(state.transactions, search, typeFilter, initialCategoryFilter, sortOrder) {
        val q = search.trim().lowercase()
        val list = state.transactions.filter { tx ->
            val matchType = typeFilter == "ALL" || tx.type == typeFilter
            val matchCat = initialCategoryFilter == null || tx.categoryId == initialCategoryFilter
            val catName = catMap[tx.categoryId]?.name.orEmpty().lowercase()
            val matchQ = q.isEmpty() ||
                tx.description.lowercase().contains(q) ||
                tx.merchant.lowercase().contains(q) ||
                tx.paymentMethod.lowercase().contains(q) ||
                tx.tagsCsv.lowercase().contains(q) ||
                tx.originalTranscript.lowercase().contains(q) ||
                catName.contains(q) ||
                (tx.amountMinor / 100.0).toString().contains(q)
            matchType && matchCat && matchQ
        }
        when (sortOrder) {
            "AMOUNT_DESC" -> list.sortedByDescending { it.amountMinor }
            "AMOUNT_ASC" -> list.sortedBy { it.amountMinor }
            "CAT" -> list.sortedBy { catMap[it.categoryId]?.name.orEmpty() }
            else -> list.sortedWith(compareByDescending<TransactionEntity> { it.transactionEpochDay }.thenByDescending { it.transactionTimeMillis })
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Transactions", style = MaterialTheme.typography.displayMedium)
                Row {
                    IconButton(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.testTag("ledger_scan_receipt_button"),
                    ) {
                        Icon(Icons.Outlined.DocumentScanner, contentDescription = "Scan receipt image")
                    }
                    IconButton(onClick = onTransferClick) {
                        Icon(Icons.Outlined.SwapHoriz, contentDescription = "Transfer between accounts")
                    }
                    IconButton(onClick = onAddClick, modifier = Modifier.testTag("ledger_add_button")) {
                        Icon(Icons.Outlined.Add, contentDescription = "Add transaction")
                    }
                }
            }
        }

        if (selectedIds.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${selectedIds.size} selected", style = MaterialTheme.typography.titleSmall)
                    Row {
                        TextButton(onClick = { selectedIds = emptySet() }) { Text("Clear") }
                        Button(onClick = {
                            onBulkDelete(selectedIds)
                            selectedIds = emptySet()
                        }) {
                            Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Delete")
                        }
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (search.isNotEmpty()) {
                        IconButton(onClick = { search = "" }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                        }
                    }
                },
                placeholder = { Text("Search description, merchant, UPI, amount…") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("ledger_search_input"),
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (initialCategoryFilter != null) {
                    item {
                        FilterChip(
                            selected = true,
                            onClick = onClearCategoryFilter,
                            label = { Text("${catMap[initialCategoryFilter]?.name ?: "Category"} ×") },
                        )
                    }
                }
                items(listOf("ALL" to "All", TransactionType.EXPENSE to "Expense", TransactionType.INCOME to "Income", TransactionType.TRANSFER to "Transfer", TransactionType.REFUND to "Refund")) { (key, label) ->
                    FilterChip(selected = typeFilter == key, onClick = { typeFilter = key }, label = { Text(label) })
                }
                items(listOf("DATE_DESC" to "Newest", "AMOUNT_DESC" to "Highest", "AMOUNT_ASC" to "Lowest")) { (key, label) ->
                    FilterChip(selected = sortOrder == key, onClick = { sortOrder = key }, label = { Text(label) })
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.ReceiptLong,
                    title = "No matching transactions",
                    subtitle = "Add one manually, scan a receipt, or use the Voice tab to dictate in English, Hindi, or Marathi.",
                    actionLabel = "Add Transaction",
                    onAction = onAddClick,
                )
            }
        } else {
            items(filtered, key = { it.id }) { tx ->
                TransactionRow(
                    tx = tx,
                    category = catMap[tx.categoryId],
                    selected = tx.id in selectedIds,
                    onClick = {
                        if (selectedIds.isNotEmpty()) {
                            selectedIds = if (tx.id in selectedIds) selectedIds - tx.id else selectedIds + tx.id
                        } else {
                            detailTx = tx
                        }
                    },
                )
            }
        }
    }

    detailTx?.let { tx ->
        AlertDialog(
            onDismissRequest = { detailTx = null },
            title = { Text(tx.description) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Amount: ${FinancialEngine.formatMoney(tx.amountMinor, tx.currency)}")
                    Text("Type: ${tx.type} • Source: ${tx.source}")
                    Text("Category: ${catMap[tx.categoryId]?.name ?: "Other"}")
                    Text("Payment: ${tx.paymentMethod}")
                    Text("Date: ${FinancialEngine.formatDate(tx.transactionEpochDay)}")
                    if (tx.merchant.isNotBlank()) Text("Merchant: ${tx.merchant}")
                    if (tx.notes.isNotBlank()) Text("Notes: ${tx.notes}")
                    if (tx.originalTranscript.isNotBlank()) {
                        Text(
                            "Spoken (${tx.spokenLanguage.uppercase()}): \"${tx.originalTranscript}\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onEditClick(tx)
                    detailTx = null
                }) { Text("Edit") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        onDuplicate(tx)
                        detailTx = null
                    }) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Duplicate")
                    }
                    TextButton(onClick = {
                        onDeleteWithUndo(tx)
                        detailTx = null
                    }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionEditorSheet(
    state: MainUiState,
    editing: TransactionEntity?,
    ocrPrefill: ScannedReceiptResult?,
    onDismiss: () -> Unit,
    onSave: (TransactionEntity, Boolean) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var type by remember { mutableStateOf(editing?.type ?: TransactionType.EXPENSE) }
    var amountStr by remember {
        mutableStateOf(
            editing?.let { String.format(java.util.Locale.ENGLISH, "%.2f", it.amountMinor / 100.0) }
                ?: ocrPrefill?.totalAmountMinor?.let { String.format(java.util.Locale.ENGLISH, "%.2f", it / 100.0) }
                ?: ""
        )
    }
    var description by remember { mutableStateOf(editing?.description ?: ocrPrefill?.merchant ?: "") }
    var merchant by remember { mutableStateOf(editing?.merchant ?: ocrPrefill?.merchant ?: "") }
    var paymentMethod by remember { mutableStateOf(editing?.paymentMethod ?: "UPI") }
    var categoryId by remember {
        mutableStateOf(editing?.categoryId ?: if (type == TransactionType.INCOME) "cat_salary" else "cat_food")
    }
    var accountId by remember {
        mutableStateOf(editing?.accountId ?: state.accounts.firstOrNull()?.id ?: "acc_upi_primary")
    }
    var notes by remember {
        mutableStateOf(
            editing?.notes
                ?: ocrPrefill?.let { "OCR receipt${if (it.receiptNumber.isNotBlank()) " #${it.receiptNumber}" else ""} (${it.confidenceLabel})" }
                ?: ""
        )
    }
    var tags by remember { mutableStateOf(editing?.tagsCsv ?: "") }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    when {
                        editing != null -> "Edit Transaction"
                        ocrPrefill != null -> "Confirm Scanned Receipt"
                        else -> "New Transaction"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                )
            }
            if (ocrPrefill != null) {
                item {
                    Text(
                        ocrPrefill.confidenceLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.REFUND, TransactionType.ADJUSTMENT)) { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(t.lowercase().replaceFirstChar { it.uppercase() }) },
                        )
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it },
                    label = { Text("Amount") },
                    prefix = { Text(FinancialEngine.currencySymbol(state.prefs.currency)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("tx_amount_input"),
                )
            }
            item {
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (English)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("tx_description_input"),
                )
            }
            item {
                Text("Category", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val cats = state.categories.filter {
                        if (type == TransactionType.INCOME) it.type == TransactionType.INCOME else it.type == TransactionType.EXPENSE
                    }
                    items(cats) { cat ->
                        FilterChip(selected = categoryId == cat.id, onClick = { categoryId = cat.id }, label = { Text(cat.name) })
                    }
                }
            }
            item {
                Text("Payment Method", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(DefaultCatalog.paymentMethods) { pm ->
                        FilterChip(selected = paymentMethod == pm, onClick = { paymentMethod = pm }, label = { Text(pm) })
                    }
                }
            }
            item {
                Text("Account", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(state.accounts.filter { !it.archived }) { acc ->
                        FilterChip(selected = accountId == acc.id, onClick = { accountId = acc.id }, label = { Text(acc.name) })
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = merchant,
                    onValueChange = { merchant = it },
                    label = { Text("Merchant (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = { Text("Tags (comma separated)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(14.dp)) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            val minor = FinancialEngine.parseToMinorUnits(amountStr) ?: 0L
                            if (minor > 0L) {
                                val entity = (editing ?: TransactionEntity(
                                    id = UUID.randomUUID().toString(),
                                    accountId = accountId,
                                    amountMinor = minor,
                                    description = description.ifBlank { "Transaction" },
                                    categoryId = categoryId,
                                    transactionEpochDay = ocrPrefill?.detectedDateEpochDay ?: FinancialEngine.todayEpochDay(),
                                    source = if (ocrPrefill != null) TransactionSource.OCR else TransactionSource.MANUAL,
                                )).copy(
                                    accountId = accountId,
                                    type = type,
                                    amountMinor = minor,
                                    currency = state.prefs.currency,
                                    description = description.ifBlank { "Transaction" },
                                    categoryId = categoryId,
                                    merchant = merchant,
                                    paymentMethod = paymentMethod,
                                    notes = notes,
                                    tagsCsv = tags,
                                )
                                onSave(entity, editing != null)
                            }
                        },
                        enabled = (FinancialEngine.parseToMinorUnits(amountStr) ?: 0L) > 0L,
                        modifier = Modifier.weight(1.4f).height(50.dp).testTag("tx_save_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(if (editing != null) "Update" else "Save")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferSheet(
    state: MainUiState,
    onDismiss: () -> Unit,
    onConfirm: (String, String, Long, String, Long, String) -> Unit,
) {
    val active = state.accounts.filter { !it.archived }
    var fromId by remember { mutableStateOf(active.firstOrNull()?.id.orEmpty()) }
    var toId by remember { mutableStateOf(active.getOrNull(1)?.id ?: active.firstOrNull()?.id.orEmpty()) }
    var amountStr by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("Transfer to savings") }
    var notes by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Account Transfer", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Transfers adjust both account balances atomically without inflating income or expenses.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text("From Account", style = MaterialTheme.typography.labelMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(active) { acc -> FilterChip(selected = fromId == acc.id, onClick = { fromId = acc.id }, label = { Text(acc.name) }) }
            }
            Text("To Account", style = MaterialTheme.typography.labelMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(active) { acc -> FilterChip(selected = toId == acc.id, onClick = { toId = acc.id }, label = { Text(acc.name) }) }
            }
            OutlinedTextField(
                value = amountStr,
                onValueChange = { amountStr = it },
                label = { Text("Amount") },
                prefix = { Text(FinancialEngine.currencySymbol(state.prefs.currency)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = desc,
                onValueChange = { desc = it },
                label = { Text("Description") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    val minor = FinancialEngine.parseToMinorUnits(amountStr) ?: 0L
                    if (minor > 0L && fromId.isNotEmpty() && toId.isNotEmpty() && fromId != toId) {
                        onConfirm(fromId, toId, minor, desc, FinancialEngine.todayEpochDay(), notes)
                    }
                },
                enabled = (FinancialEngine.parseToMinorUnits(amountStr) ?: 0L) > 0L && fromId != toId,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) {
                Text("Record Transfer")
            }
        }
    }
}
