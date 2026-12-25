package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.auth.GoogleAuthHelper
import com.example.data.remote.AtlasDiagnosticsState
import com.example.data.remote.AtlasHealthState
import com.example.data.remote.QueueBreakdown
import com.example.domain.FinancialEngine
import com.example.ui.MainUiState
import com.example.ui.components.GlassCard
import com.example.ui.theme.SpendWiseThemeExtras

@Composable
fun MongoSyncScreen(
    state: MainUiState,
    health: AtlasHealthState,
    diagnostics: AtlasDiagnosticsState,
    queueBreakdown: QueueBreakdown,
    healthBusy: Boolean,
    diagnosticsBusy: Boolean,
    authBusy: Boolean,
    onBack: () -> Unit,
    onSyncNow: () -> Unit,
    onTestHealth: () -> Unit,
    onRefreshDiagnostics: () -> Unit,
    onToggleAutoSync: (Boolean) -> Unit,
    onGoogleSignIn: () -> Unit,
    onEmailLogin: (String, String) -> Unit,
    onEmailRegister: (String, String, String) -> Unit,
) {
    val extras = SpendWiseThemeExtras.colors
    var showEmailDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.prefs.sessionToken, state.syncState.isApiConfigured) {
        if (state.syncState.isApiConfigured && state.prefs.sessionToken.isNotBlank() && !diagnostics.loaded) {
            onRefreshDiagnostics()
        }
    }

    val statusColor by animateColorAsState(
        targetValue = when (health.status) {
            "healthy" -> extras.income
            "connecting", "checking" -> extras.warning
            "degraded", "unreachable" -> extras.expense
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "atlas_status_color",
    )

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar("MongoDB Atlas Diagnostics", onBack)
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. Live Health Hero Card
            item {
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                when (health.status) {
                                    "healthy" -> Icons.Outlined.CheckCircle
                                    "degraded", "unreachable" -> Icons.Outlined.ErrorOutline
                                    else -> Icons.Outlined.NetworkCheck
                                },
                                contentDescription = "Atlas status",
                                tint = statusColor,
                            )
                            Column {
                                Text("Atlas Cluster Health", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    health.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = statusColor.copy(alpha = 0.14f),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(statusColor),
                                )
                                Text(
                                    health.status.replaceFirstChar { it.uppercase() },
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = statusColor,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DiagnosticMetricBox(
                            label = "API RTT",
                            value = if (health.roundTripMs >= 0) "${health.roundTripMs} ms" else "—",
                            modifier = Modifier.weight(1f),
                        )
                        DiagnosticMetricBox(
                            label = "DB Ping",
                            value = if (health.dbPingMs >= 0) "${health.dbPingMs} ms" else "—",
                            modifier = Modifier.weight(1f),
                        )
                        DiagnosticMetricBox(
                            label = "Uptime",
                            value = formatUptime(health.uptimeSeconds),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    OutlinedButton(
                        onClick = onTestHealth,
                        enabled = !healthBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("atlas_test_connection_button"),
                    ) {
                        if (healthBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Testing Connection…")
                        } else {
                            Icon(Icons.Outlined.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Test Connection")
                        }
                    }
                }
            }

            // 2. Sync Controls & Account Card
            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.CloudSync, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(state.syncState.phase.name.replace("_", " "), style = MaterialTheme.typography.titleLarge)
                            Text(
                                state.syncState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Pending offline queue: ${queueBreakdown.total} item(s)",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        buildString {
                            append("Last synced: ")
                            append(
                                if (state.syncState.lastSyncMillis > 0L) FinancialEngine.formatTimestamp(state.syncState.lastSyncMillis)
                                else "Not yet synced"
                            )
                            if (state.syncState.lastSyncDurationMs > 0L) {
                                append(" (${state.syncState.lastSyncDurationMs} ms)")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (state.prefs.sessionToken.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Signed in as ${state.prefs.email.ifBlank { state.prefs.displayName }} (${state.prefs.authMode})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Auto-sync when online",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(12.dp))
                        Switch(checked = state.prefs.autoSyncEnabled, onCheckedChange = onToggleAutoSync)
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onSyncNow,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("atlas_sync_now_button"),
                    ) {
                        Text("Sync Now")
                    }
                    if (state.prefs.sessionToken.isBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { showEmailDialog = true },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).testTag("atlas_email_signin_button"),
                            ) {
                                Text("Email Sign-In")
                            }
                            OutlinedButton(
                                onClick = onGoogleSignIn,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Google")
                            }
                        }
                    }
                    if (state.syncState.troubleshootingHint.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = extras.warning.copy(alpha = 0.12f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                state.syncState.troubleshootingHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                }
            }

            // 3. Collection Parity & Queue Breakdown
            item {
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Local vs. Atlas Parity", style = MaterialTheme.typography.titleLarge)
                            Text(
                                if (diagnostics.loaded) "${diagnostics.totalCloudDocs} active cloud doc(s)"
                                else "Compare device vault with MongoDB Atlas",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(
                            onClick = onRefreshDiagnostics,
                            enabled = !diagnosticsBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("atlas_refresh_diagnostics_button"),
                        ) {
                            if (diagnosticsBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh", modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                            Text("Refresh", maxLines = 1, softWrap = false)
                        }
                    }
                    if (diagnostics.errorMessage.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(diagnostics.errorMessage, style = MaterialTheme.typography.bodySmall, color = extras.expense)
                    }
                    Spacer(Modifier.height(12.dp))
                    ParityHeaderRow()
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = extras.cardBorder)
                    val c = diagnostics.cloudCounts
                    val loaded = diagnostics.loaded
                    ParityRow("Transactions", state.transactions.size, queueBreakdown.transactions, if (loaded) c.transactions else null)
                    ParityRow("Accounts", state.accounts.size, queueBreakdown.accounts, if (loaded) c.accounts else null)
                    ParityRow("Categories", state.categories.size, queueBreakdown.categories, if (loaded) c.categories else null)
                    ParityRow("Budgets", state.budgets.size, queueBreakdown.budgets, if (loaded) c.budgets else null)
                    ParityRow("Recurring", state.recurring.size, queueBreakdown.recurring, if (loaded) c.recurring else null)
                    ParityRow("Goals", state.goals.size, queueBreakdown.goals, if (loaded) c.goals else null)
                    ParityRow("Debts", state.debts.size, queueBreakdown.debts, if (loaded) c.debts else null)
                    ParityRow("Alerts", state.notifications.size, queueBreakdown.notifications, if (loaded) c.notifications else null)
                    if (diagnostics.lastPushAtMillis > 0L) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Last Atlas push logged: ${FinancialEngine.formatTimestamp(diagnostics.lastPushAtMillis)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // 4. Security & Deployment Config Summary
            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Deployment & Security Status", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(8.dp))
                    ConfigStatusLine("MONGODB_API_BASE_URL", state.syncState.isApiConfigured)
                    ConfigStatusLine("GOOGLE_WEB_CLIENT_ID (optional)", GoogleAuthHelper.isGoogleClientConfigured())
                    ConfigStatusLine("Email/Password Auth (backend)", health.emailAuthEnabled)
                    val ctx = LocalContext.current
                    val installedSha1 = remember(ctx) { GoogleAuthHelper.getInstalledSigningSha1(ctx) }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = extras.cardBorder)
                    Text("Android OAuth Signing Info", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Package: ${ctx.packageName}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Installed SHA-1: $installedSha1",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            val cb = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cb?.setPrimaryClip(ClipData.newPlainText("SpendWise SHA-1", installedSha1))
                            Toast.makeText(ctx, "Installed SHA-1 copied", Toast.LENGTH_SHORT).show()
                        },
                        enabled = installedSha1 != "Unavailable",
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("copy_sha1_button"),
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy SHA-1", maxLines = 1, softWrap = false)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Deploy the included backend/ folder to Vercel (vercel.json), Render (render.yaml), or Google Cloud Run (Dockerfile). Set MONGODB_URI, JWT_SECRET, and GOOGLE_WEB_CLIENT_ID on the server and allow 0.0.0.0/0 in Atlas Network Access.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (showEmailDialog) {
        EmailAuthDialog(
            isBusy = authBusy,
            isApiConfigured = state.syncState.isApiConfigured,
            onDismiss = { showEmailDialog = false },
            onLogin = { email, pwd ->
                onEmailLogin(email, pwd)
                showEmailDialog = false
            },
            onRegister = { name, email, pwd ->
                onEmailRegister(name, email, pwd)
                showEmailDialog = false
            },
        )
    }
}

@Composable
private fun DiagnosticMetricBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.background,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ParityHeaderRow() {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text("Collection", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1.6f))
        Text("Local", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.8f))
        Text("Queue", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.8f))
        Text("Atlas", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.8f))
    }
}

@Composable
private fun ParityRow(label: String, localCount: Int, pendingCount: Int, cloudCount: Int?) {
    val extras = SpendWiseThemeExtras.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1.6f))
        Text(localCount.toString(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.8f))
        Text(
            pendingCount.toString(),
            style = MaterialTheme.typography.bodySmall.copy(
                fontWeight = if (pendingCount > 0) FontWeight.Bold else FontWeight.Normal,
            ),
            color = if (pendingCount > 0) extras.warning else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.8f),
        )
        Text(
            cloudCount?.toString() ?: "—",
            style = MaterialTheme.typography.bodySmall,
            color = if (cloudCount != null && cloudCount == localCount && pendingCount == 0) extras.income
            else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.8f),
        )
    }
}

@Composable
private fun ConfigStatusLine(label: String, configured: Boolean) {
    val extras = SpendWiseThemeExtras.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Text(
            if (configured) "Ready" else "Not set",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (configured) extras.income else extras.warning,
        )
    }
}

private fun formatUptime(seconds: Long): String = when {
    seconds <= 0L -> "—"
    seconds < 60L -> "${seconds}s"
    seconds < 3600L -> "${seconds / 60}m"
    seconds < 86400L -> "${seconds / 3600}h"
    else -> "${seconds / 86400}d"
}
