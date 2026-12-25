package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.auth.GoogleAuthHelper
import com.example.data.local.DefaultCatalog
import com.example.data.local.SpokenLang
import com.example.domain.FinancialEngine
import com.example.ui.theme.SpendWiseThemeExtras

@Composable
fun WelcomeAuthScreen(
    isApiConfigured: Boolean,
    isBusy: Boolean,
    onGoogleSignIn: () -> Unit,
    onEmailLogin: (String, String) -> Unit,
    onEmailRegister: (String, String, String) -> Unit,
    onContinueOffline: () -> Unit,
) {
    val extras = SpendWiseThemeExtras.colors
    val previewPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_welcome_hero) else null
    var showEmailDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .align(Alignment.Center)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(26.dp)),
                ) {
                    AsyncImage(
                        model = R.drawable.img_welcome_hero,
                        contentDescription = "SpendWise abstract finance art",
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, extras.heroStart.copy(alpha = 0.72f))
                                )
                            )
                            .padding(20.dp),
                        contentAlignment = Alignment.BottomStart,
                    ) {
                        Column {
                            Text(
                                "SpendWise",
                                style = MaterialTheme.typography.displayMedium,
                                color = Color.White,
                            )
                            Text(
                                "Track effortlessly by voice. Sync securely to MongoDB.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.88f),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
                Text(
                    "Speak naturally in English, Hindi, or Marathi.",
                    style = MaterialTheme.typography.headlineMedium,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Everything is recognized and translated strictly offline on your device, then saved cleanly in English.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(20.dp))
                FeaturePillRow(Icons.Outlined.Mic, "Offline Voice Entry", "en-IN • हिन्दी • मराठी")
                Spacer(Modifier.height(10.dp))
                FeaturePillRow(Icons.Outlined.Translate, "On-Device Translation", "Always saved cleanly in English")
                Spacer(Modifier.height(10.dp))
                FeaturePillRow(Icons.Outlined.CloudSync, "Room + MongoDB Atlas Sync", "Instant offline queue & cloud backup")
                Spacer(Modifier.height(10.dp))
                FeaturePillRow(Icons.Outlined.Lock, "Private by Design", "No bank passwords, PINs, or SMS reads")
            }

            Column(modifier = Modifier.padding(top = 24.dp)) {
                Button(
                    onClick = onGoogleSignIn,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("google_sign_in_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Text(
                            "Sign in with Google",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { showEmailDialog = true },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("email_sign_in_button"),
                ) {
                    Text("Sign in or Register with Email")
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onContinueOffline,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("continue_offline_button"),
                ) {
                    Text("Continue Offline (Local Vault)")
                }
                if (!isApiConfigured || !GoogleAuthHelper.isGoogleClientConfigured()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (!isApiConfigured) {
                            "Deploy backend/ to Render or Cloud Run and set MONGODB_API_BASE_URL in AI Studio Secrets to enable Atlas cloud sync. Offline mode works immediately."
                        } else {
                            "Email sign-in is ready! Add GOOGLE_WEB_CLIENT_ID in Secrets if you also want Google Sign-In."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (showEmailDialog) {
        EmailAuthDialog(
            isBusy = isBusy,
            isApiConfigured = isApiConfigured,
            onDismiss = { showEmailDialog = false },
            onLogin = { email, password ->
                onEmailLogin(email, password)
                showEmailDialog = false
            },
            onRegister = { name, email, password ->
                onEmailRegister(name, email, password)
                showEmailDialog = false
            },
        )
    }
}

@Composable
private fun FeaturePillRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, SpendWiseThemeExtras.colors.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun OnboardingScreen(
    initialName: String,
    onComplete: (String, String, String, Long, Long, String) -> Unit,
) {
    var name by remember { mutableStateOf(if (initialName == "Friend") "" else initialName) }
    var currency by remember { mutableStateOf("INR") }
    var country by remember { mutableStateOf("India") }
    var incomeStr by remember { mutableStateOf("") }
    var budgetStr by remember { mutableStateOf("") }
    var voiceLang by remember { mutableStateOf(SpokenLang.AUTO) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .widthIn(max = 520.dp)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
    ) {
        Text("Personalize SpendWise", style = MaterialTheme.typography.displayMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "Set up your default currency, budget, and preferred voice language. You can change these anytime.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(22.dp))

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Display Name") },
            placeholder = { Text("e.g., Aarav") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().testTag("onboarding_name_input"),
        )
        Spacer(Modifier.height(14.dp))

        Text("Default Currency", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DefaultCatalog.currencies.take(4).forEach { (code, _) ->
                FilterChip(
                    selected = currency == code,
                    onClick = { currency = code },
                    label = { Text("${FinancialEngine.currencySymbol(code)} $code") },
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        OutlinedTextField(
            value = country,
            onValueChange = { country = it },
            label = { Text("Country") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(14.dp))

        OutlinedTextField(
            value = incomeStr,
            onValueChange = { incomeStr = it },
            label = { Text("Monthly Income (optional)") },
            prefix = { Text(FinancialEngine.currencySymbol(currency)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(14.dp))

        OutlinedTextField(
            value = budgetStr,
            onValueChange = { budgetStr = it },
            label = { Text("Monthly Budget (optional)") },
            prefix = { Text(FinancialEngine.currencySymbol(currency)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))

        Text("Preferred Offline Voice Language", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                SpokenLang.AUTO to "Auto",
                SpokenLang.ENGLISH to "English",
                SpokenLang.HINDI to "हिन्दी",
                SpokenLang.MARATHI to "मराठी",
            ).forEach { (code, label) ->
                FilterChip(
                    selected = voiceLang == code,
                    onClick = { voiceLang = code },
                    label = { Text(label) },
                )
            }
        }
        Spacer(Modifier.height(28.dp))

        Button(
            onClick = {
                onComplete(
                    name.ifBlank { "Friend" },
                    currency,
                    country.ifBlank { "India" },
                    FinancialEngine.parseToMinorUnits(incomeStr) ?: 0L,
                    FinancialEngine.parseToMinorUnits(budgetStr) ?: 0L,
                    voiceLang,
                )
            },
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().height(54.dp).testTag("onboarding_finish_button"),
        ) {
            Text("Start Tracking")
        }
    }
}
