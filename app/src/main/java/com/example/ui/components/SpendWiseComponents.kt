package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Laptop
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.ShoppingBasket
import androidx.compose.material.icons.outlined.Store
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.local.AccountType
import com.example.data.local.CategoryEntity
import com.example.data.local.SyncStatus
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionSource
import com.example.data.local.TransactionType
import com.example.data.remote.SyncPhase
import com.example.data.remote.SyncState
import com.example.domain.FinancialEngine
import com.example.ui.theme.SpendWiseThemeExtras

fun parseHexColor(hex: String, fallback: Color = Color(0xFF607C74)): Color = try {
    Color(android.graphics.Color.parseColor(hex))
} catch (_: Exception) {
    fallback
}

fun categoryIcon(key: String): ImageVector = when (key) {
    "restaurant" -> Icons.Outlined.Restaurant
    "shopping_basket" -> Icons.Outlined.ShoppingBasket
    "directions_car" -> Icons.Outlined.DirectionsCar
    "shopping_bag" -> Icons.Outlined.ShoppingBag
    "medical_services" -> Icons.Outlined.MedicalServices
    "home" -> Icons.Outlined.Home
    "school" -> Icons.Outlined.School
    "movie" -> Icons.Outlined.Movie
    "work" -> Icons.Outlined.Work
    "laptop" -> Icons.Outlined.Laptop
    "store" -> Icons.Outlined.Store
    "trending_up" -> Icons.Outlined.TrendingUp
    "card_giftcard" -> Icons.Outlined.CardGiftcard
    "savings" -> Icons.Outlined.Savings
    else -> Icons.Outlined.Category
}

fun accountIcon(type: String): ImageVector = when (type) {
    AccountType.CASH -> Icons.Outlined.AccountBalanceWallet
    AccountType.CREDIT_CARD, AccountType.DEBIT_CARD -> Icons.Outlined.CreditCard
    AccountType.UPI -> Icons.Outlined.QrCode2
    AccountType.INVESTMENT -> Icons.Outlined.TrendingUp
    else -> Icons.Outlined.AccountBalance
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val border = BorderStroke(1.dp, SpendWiseThemeExtras.colors.cardBorder)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clip(RoundedCornerShape(cornerRadius)).clickable(onClick = onClick) else it },
        shape = RoundedCornerShape(cornerRadius),
        color = MaterialTheme.colorScheme.surface,
        border = border,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            content = content,
        )
    }
}

@Composable
fun SyncStatusPill(
    syncState: SyncState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = SpendWiseThemeExtras.colors
    val (icon, label, tint, bg) = when (syncState.phase) {
        SyncPhase.SYNCED -> Quad(Icons.Outlined.CloudDone, "Synced", extras.income, extras.incomeContainer)
        SyncPhase.SYNCING -> Quad(Icons.Outlined.CloudSync, "Syncing…", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer)
        SyncPhase.ERROR -> Quad(Icons.Outlined.ErrorOutline, "Sync retry", extras.expense, extras.expenseContainer)
        SyncPhase.NOT_CONFIGURED -> Quad(Icons.Outlined.CloudOff, "Local vault", MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceVariant)
        SyncPhase.OFFLINE_MODE -> {
            val txt = if (syncState.pendingCount > 0) "${syncState.pendingCount} queued" else "Offline"
            Quad(Icons.Outlined.CloudQueue, txt, extras.warning, extras.warningContainer)
        }
        SyncPhase.IDLE -> {
            val txt = if (syncState.pendingCount > 0) "${syncState.pendingCount} pending" else "Ready"
            Quad(Icons.Outlined.CloudQueue, txt, MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.surfaceVariant)
        }
    }
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(50),
        color = bg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = tint)
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = tint,
                maxLines = 1,
            )
        }
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

@Composable
fun TransactionRow(
    tx: TransactionEntity,
    category: CategoryEntity?,
    onClick: () -> Unit,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val extras = SpendWiseThemeExtras.colors
    val catColor = if (tx.type == TransactionType.TRANSFER) extras.transfer else parseHexColor(category?.colorHex ?: "#607C74")
    val icon = if (tx.type == TransactionType.TRANSFER) Icons.Outlined.SwapHoriz else categoryIcon(category?.iconKey ?: "category")
    val amountColor = when (tx.type) {
        TransactionType.INCOME, TransactionType.REFUND -> extras.income
        TransactionType.TRANSFER -> extras.transfer
        else -> extras.expense
    }
    val signedText = when (tx.type) {
        TransactionType.INCOME, TransactionType.REFUND -> "+${FinancialEngine.formatMoney(tx.amountMinor, tx.currency)}"
        TransactionType.TRANSFER -> FinancialEngine.formatMoney(tx.amountMinor, tx.currency)
        else -> "−${FinancialEngine.formatMoney(tx.amountMinor, tx.currency)}"
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else extras.cardBorder.copy(alpha = 0.7f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(catColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = catColor, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = tx.description,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (tx.source == TransactionSource.VOICE) {
                        Icon(
                            Icons.Outlined.Mic,
                            contentDescription = "Voice entry",
                            modifier = Modifier.size(14.dp),
                            tint = extras.income,
                        )
                    }
                    if (tx.syncStatus != SyncStatus.SYNCED) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(extras.warning),
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = buildString {
                        append(category?.name ?: if (tx.type == TransactionType.TRANSFER) "Transfer" else "Other")
                        append(" • ")
                        append(tx.paymentMethod)
                        append(" • ")
                        append(FinancialEngine.formatDate(tx.transactionEpochDay))
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = signedText,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = amountColor,
                    maxLines = 1,
                )
                if (tx.spokenLanguage != "en" && tx.originalTranscript.isNotBlank()) {
                    Text(
                        text = tx.spokenLanguage.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    GlassCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text(title, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(14.dp))
                androidx.compose.material3.FilledTonalButton(
                    onClick = onAction,
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}
