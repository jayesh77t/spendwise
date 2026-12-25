package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.local.CategoryEntity
import com.example.data.local.DefaultCatalog
import com.example.data.local.SpokenLang
import com.example.data.local.TransactionType
import com.example.domain.FinancialEngine
import com.example.ui.MainUiState
import com.example.ui.components.GlassCard
import com.example.ui.theme.SpendWiseThemeExtras
import com.example.voice.OfflineSpeechRecognizer
import com.example.voice.ParsedTransactionDraft
import com.example.voice.RecognitionMode
import com.example.voice.SpeechPhase
import com.example.voice.VoiceParseResult
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun VoiceHubScreen(
    state: MainUiState,
    voiceResult: VoiceParseResult?,
    onParseText: (String, String) -> Unit,
    onUpdateDraft: (ParsedTransactionDraft) -> Unit,
    onRemoveDraft: (String) -> Unit,
    onCommitDrafts: () -> Unit,
    onClearResult: () -> Unit,
    onOpenLanguagePacks: () -> Unit,
    onDefaultLangChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val extras = SpendWiseThemeExtras.colors
    var selectedLang by remember(state.prefs.preferredVoiceLang) { mutableStateOf(state.prefs.preferredVoiceLang) }
    var durationSeconds by remember { mutableIntStateOf(0) }

    val speechRecognizer = remember { OfflineSpeechRecognizer(context) }
    val capture by speechRecognizer.state.collectAsState()

    DisposableEffect(Unit) {
        onDispose { speechRecognizer.stopAndDestroy() }
    }

    LaunchedEffect(capture.isListening) {
        if (capture.isListening) {
            durationSeconds = 0
            while (true) {
                delay(1000)
                durationSeconds++
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val activeLocale = if (selectedLang == SpokenLang.AUTO) SpokenLang.ENGLISH else selectedLang
            speechRecognizer.startListening(activeLocale) { transcript ->
                onParseText(transcript, selectedLang)
            }
        }
    }

    val startOrStopMic = {
        when (capture.phase) {
            SpeechPhase.PREPARING, SpeechPhase.LISTENING -> speechRecognizer.stopListening()
            SpeechPhase.PROCESSING -> Unit
            else -> {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    val activeLocale = if (selectedLang == SpokenLang.AUTO) SpokenLang.ENGLISH else selectedLang
                    speechRecognizer.startListening(activeLocale) { transcript ->
                        onParseText(transcript, selectedLang)
                    }
                } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "micPulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulseVal",
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Voice Studio", style = MaterialTheme.typography.displayMedium)
                    Text(
                        "Speak EN, Hindi, or Marathi • Saved in English",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = extras.incomeContainer,
                    modifier = Modifier.clickable(onClick = onOpenLanguagePacks),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(Icons.Outlined.CloudOff, contentDescription = null, tint = extras.income, modifier = Modifier.size(14.dp))
                        Text("Offline", style = MaterialTheme.typography.labelMedium, color = extras.income)
                    }
                }
            }
        }

        // Language Selector Pills
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    SpokenLang.AUTO to "Auto",
                    SpokenLang.ENGLISH to "English",
                    SpokenLang.HINDI to "हिन्दी",
                    SpokenLang.MARATHI to "मराठी",
                ).forEach { (code, label) ->
                    FilterChip(
                        selected = selectedLang == code,
                        onClick = {
                            selectedLang = code
                            onDefaultLangChange(code)
                        },
                        label = { Text(label) },
                        modifier = Modifier.testTag("voice_lang_$code"),
                    )
                }
            }
        }

        // Pulsing Microphone Stage
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(Brush.verticalGradient(listOf(extras.heroStart, extras.heroEnd)))
                    .padding(vertical = 28.dp, horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(132.dp)) {
                        if (capture.isListening) {
                            Box(
                                modifier = Modifier
                                    .size((110f * pulse).dp)
                                    .clip(CircleShape)
                                    .background(extras.accentGlow.copy(alpha = 0.22f)),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(84.dp)
                                .clip(CircleShape)
                                .background(if (capture.isListening) extras.expense else extras.accentGlow)
                                .clickable(onClick = startOrStopMic)
                                .testTag("voice_mic_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (capture.isListening) Icons.Outlined.Stop else Icons.Outlined.Mic,
                                contentDescription = if (capture.isListening) "Stop recording" else "Start offline voice recording",
                                tint = if (capture.isListening) Color.White else Color(0xFF102420),
                                modifier = Modifier.size(36.dp),
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    WaveformBars(
                        active = capture.isListening,
                        level = capture.rmsDb,
                        barColor = extras.accentGlow,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = when (capture.phase) {
                            SpeechPhase.PREPARING -> "Preparing microphone (${capture.activeLocale})…"
                            SpeechPhase.LISTENING -> String.format(
                                java.util.Locale.ENGLISH,
                                "Listening %s (%s)… %02d:%02d",
                                if (capture.activeMode == RecognitionMode.OFFLINE) "offline" else "system",
                                capture.activeLocale,
                                durationSeconds / 60,
                                durationSeconds % 60,
                            )
                            SpeechPhase.PROCESSING -> "Processing speech…"
                            else -> if (capture.partialText.isNotBlank()) "\"${capture.partialText}\"" else "Tap mic & speak naturally"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                    )
                    if (capture.isBusy && capture.partialText.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "\"${capture.partialText}\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = extras.accentGlow,
                        )
                    } else if (capture.phase == SpeechPhase.LISTENING && selectedLang == SpokenLang.AUTO) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Tip: Select हिन्दी or मराठी above for best script accuracy",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.onHeroMuted,
                        )
                    }
                    if (capture.errorMessage != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = capture.errorMessage ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFCA5A5),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = when {
                            capture.activeMode == RecognitionMode.SYSTEM && capture.isBusy ->
                                "Using system speech fallback • Translation stays offline"
                            state.modelState.hindiDownloaded && state.modelState.marathiDownloaded ->
                                "Offline mic preferred • ML Kit HI & MR packs ready"
                            else -> "Offline mic preferred • Manage ML Kit packs"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.onHeroMuted,
                        modifier = Modifier.clickable(onClick = onOpenLanguagePacks),
                    )
                }
            }
        }

        // Confirmation Preview Section (NEVER silently saves!)
        item {
            AnimatedVisibility(visible = voiceResult != null) {
                voiceResult?.let { result ->
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = extras.income, modifier = Modifier.size(18.dp))
                                    Text("Review & Confirm", style = MaterialTheme.typography.titleLarge)
                                }
                                IconButton(onClick = onClearResult) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Dismiss preview")
                                }
                            }
                            Text(
                                "Spoken (${result.detectedLanguage.uppercase()}): \"${result.rawTranscript}\"",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "English (${result.translationSource}): \"${result.translatedEnglish}\"",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }

                        result.drafts.forEach { draft ->
                            VoiceDraftCard(
                                draft = draft,
                                categories = state.categories,
                                onUpdate = onUpdateDraft,
                                onRemove = { onRemoveDraft(draft.id) },
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = onClearResult,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.weight(1f).height(52.dp),
                            ) {
                                Text("Cancel")
                            }
                            Button(
                                onClick = onCommitDrafts,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.weight(1.6f).height(52.dp).testTag("voice_confirm_save_button"),
                            ) {
                                Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Save in English")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun WaveformBars(active: Boolean, level: Float, barColor: Color) {
    val inf = rememberInfiniteTransition(label = "wave")
    val phase by inf.animateFloat(
        initialValue = 0f,
        targetValue = 6.28f,
        animationSpec = infiniteRepeatable(tween(1200)),
        label = "phase",
    )
    Canvas(modifier = Modifier.fillMaxWidth().height(34.dp)) {
        val count = 24
        val gap = 6.dp.toPx()
        val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(3f)
        for (i in 0 until count) {
            val wave = if (active) (0.25f + 0.75f * abs(sin(phase + i * 0.45f)) * (0.4f + level * 0.6f))
            else 0.14f + 0.08f * abs(sin(i * 0.6f))
            val h = (size.height * wave).coerceAtLeast(6f)
            drawRoundRect(
                color = barColor.copy(alpha = if (active) 0.95f else 0.45f),
                topLeft = Offset(i * (barW + gap), (size.height - h) / 2f),
                size = Size(barW, h),
                cornerRadius = CornerRadius(4.dp.toPx()),
            )
        }
    }
}

@Composable
internal fun VoiceDraftCard(
    draft: ParsedTransactionDraft,
    categories: List<CategoryEntity>,
    onUpdate: (ParsedTransactionDraft) -> Unit,
    onRemove: () -> Unit,
) {
    val extras = SpendWiseThemeExtras.colors
    var amountText by remember(draft.id, draft.amountMinor) {
        mutableStateOf(
            if (draft.amountMinor > 0L) String.format(java.util.Locale.ENGLISH, "%.0f", draft.amountMinor / 100.0) else ""
        )
    }
    var descText by remember(draft.id, draft.description) { mutableStateOf(draft.description) }

    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = draft.selected,
                    onCheckedChange = { onUpdate(draft.copy(selected = it)) },
                )
                Text(
                    text = draft.type,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (draft.type == TransactionType.INCOME) extras.income else extras.expense,
                )
                Spacer(Modifier.width(8.dp))
                Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Text(
                        "${(draft.confidence * 100).toInt()}% match",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Outlined.Delete, contentDescription = "Remove draft", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (draft.needsAmount || draft.isPossibleDuplicate) {
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = extras.warning, modifier = Modifier.size(16.dp))
                Text(
                    text = when {
                        draft.needsAmount -> "Amount missing — please enter before saving."
                        else -> "Possible duplicate found in recent transactions."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.warning,
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = amountText,
                onValueChange = { txt ->
                    amountText = txt
                    val minor = FinancialEngine.parseToMinorUnits(txt) ?: 0L
                    onUpdate(draft.copy(amountMinor = minor, needsAmount = minor <= 0L))
                },
                label = { Text("Amount") },
                prefix = { Text(FinancialEngine.currencySymbol(draft.currency)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = descText,
                onValueChange = {
                    descText = it
                    onUpdate(draft.copy(description = it))
                },
                label = { Text("Description (EN)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1.6f),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text("Category", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(categories.filter { it.type == (if (draft.type == TransactionType.INCOME) TransactionType.INCOME else TransactionType.EXPENSE) }) { cat ->
                FilterChip(
                    selected = draft.categoryId == cat.id,
                    onClick = { onUpdate(draft.copy(categoryId = cat.id, categoryName = cat.name)) },
                    label = { Text(cat.name) },
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("Payment Method", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(DefaultCatalog.paymentMethods) { pm ->
                FilterChip(
                    selected = draft.paymentMethod.equals(pm, ignoreCase = true),
                    onClick = { onUpdate(draft.copy(paymentMethod = pm)) },
                    label = { Text(pm) },
                )
            }
        }
    }
}
