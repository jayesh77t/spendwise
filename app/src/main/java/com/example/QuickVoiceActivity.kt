package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.local.CategoryEntity
import com.example.data.local.SpokenLang
import com.example.data.local.SyncStatus
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionSource
import com.example.data.local.UserPrefs
import com.example.ui.screens.VoiceDraftCard
import com.example.ui.screens.WaveformBars
import com.example.ui.theme.SpendWiseTheme
import com.example.ui.theme.SpendWiseThemeExtras
import com.example.voice.OfflineLexicon
import com.example.voice.OfflineSpeechRecognizer
import com.example.voice.OfflineVoiceParser
import com.example.voice.ParsedTransactionDraft
import com.example.voice.SpeechPhase
import com.example.voice.VoiceParseResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class QuickVoiceActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as SpendWiseApp).container

        setContent {
            val prefs by container.preferences.prefsFlow.collectAsState(initial = UserPrefs())
            SpendWiseTheme(themeMode = prefs.themeMode) {
                QuickVoiceOverlayScreen(
                    container = container,
                    prefs = prefs,
                    onDismiss = { finish() },
                    onOpenFullApp = {
                        startActivity(
                            Intent(this, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            }
                        )
                        finish()
                    },
                )
            }
        }
    }

    override fun finish() {
        super.finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, android.R.anim.fade_out)
    }
}

@Composable
private fun QuickVoiceOverlayScreen(
    container: AppContainer,
    prefs: UserPrefs,
    onDismiss: () -> Unit,
    onOpenFullApp: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val extras = SpendWiseThemeExtras.colors

    var visible by remember { mutableStateOf(false) }
    var selectedLang by remember(prefs.preferredVoiceLang) { mutableStateOf(prefs.preferredVoiceLang) }
    var categories by remember { mutableStateOf<List<CategoryEntity>>(emptyList()) }
    var voiceResult by remember { mutableStateOf<VoiceParseResult?>(null) }
    var parsing by remember { mutableStateOf(false) }
    var savedCount by remember { mutableStateOf<Int?>(null) }
    var localError by remember { mutableStateOf<String?>(null) }
    var autoStarted by remember { mutableStateOf(false) }

    val speechRecognizer = remember { OfflineSpeechRecognizer(context) }
    val capture by speechRecognizer.state.collectAsState()

    DisposableEffect(Unit) {
        onDispose { speechRecognizer.stopAndDestroy() }
    }

    fun parseTranscript(raw: String, lang: String) {
        if (raw.isBlank()) return
        parsing = true
        localError = null
        scope.launch {
            try {
                container.repository.ensureDefaultsSeeded(prefs.currency)
                val snapshot = container.repository.getAllSnapshot()
                categories = snapshot.categories
                val detected = if (lang == SpokenLang.AUTO) OfflineLexicon.detectLanguage(raw) else lang
                val mlKit = try {
                    container.translatorManager.translateOfflineIfReady(raw, detected)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    null
                }
                val defaultAccount = snapshot.accounts.firstOrNull { !it.archived }?.id ?: "acc_upi_primary"
                val parsed = OfflineVoiceParser.parse(
                    rawTranscript = raw,
                    selectedLang = lang,
                    mlKitTranslatedEnglish = mlKit,
                    existingTransactions = snapshot.transactions,
                    categories = snapshot.categories,
                    defaultAccountId = defaultAccount,
                    defaultCurrency = prefs.currency,
                )
                voiceResult = parsed
                if (parsed.drafts.isEmpty()) {
                    localError = "Could not detect an expense. Try saying an amount and item."
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                localError = e.message ?: "Could not parse voice entry."
            } finally {
                parsing = false
            }
        }
    }

    fun beginListening() {
        localError = null
        voiceResult = null
        val activeLocale = if (selectedLang == SpokenLang.AUTO) SpokenLang.ENGLISH else selectedLang
        speechRecognizer.startListening(activeLocale) { transcript ->
            parseTranscript(transcript, selectedLang)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            beginListening()
        } else {
            localError = "Microphone permission is required for quick voice entry."
        }
    }

    fun toggleMic() {
        when (capture.phase) {
            SpeechPhase.PREPARING, SpeechPhase.LISTENING -> speechRecognizer.stopListening()
            SpeechPhase.PROCESSING -> Unit
            else -> {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) beginListening()
                else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    fun saveDrafts() {
        val result = voiceResult ?: return
        val selected = result.drafts.filter { it.selected && it.amountMinor > 0L }
        if (selected.isEmpty()) {
            localError = "Enter a valid amount before saving."
            return
        }
        scope.launch {
            val userPrefs = container.preferences.prefsFlow.first()
            val entities = selected.map { draft ->
                val langLabel = when (result.detectedLanguage) {
                    SpokenLang.HINDI -> "Hindi"
                    SpokenLang.MARATHI -> "Marathi"
                    else -> "English"
                }
                TransactionEntity(
                    accountId = draft.accountId,
                    type = draft.type,
                    amountMinor = draft.amountMinor,
                    currency = draft.currency,
                    description = draft.description.ifBlank { "Voice Expense" },
                    categoryId = draft.categoryId,
                    subcategoryName = draft.subcategoryName,
                    merchant = draft.merchant,
                    paymentMethod = draft.paymentMethod,
                    transactionEpochDay = draft.epochDay,
                    transactionTimeMillis = System.currentTimeMillis(),
                    notes = "Quick Voice • Saved in English from $langLabel (${result.translationSource})",
                    originalTranscript = if (userPrefs.saveOriginalTranscript) result.rawTranscript else "",
                    spokenLanguage = result.detectedLanguage,
                    source = TransactionSource.VOICE,
                    syncStatus = SyncStatus.PENDING_CREATE,
                )
            }
            container.repository.saveTransactionsBatch(entities)
            savedCount = entities.size
            Toast.makeText(
                context,
                "Saved ${entities.size} expense(s) in SpendWise",
                Toast.LENGTH_SHORT,
            ).show()
            delay(900)
            onDismiss()
        }
    }

    LaunchedEffect(Unit) {
        visible = true
        container.repository.ensureDefaultsSeeded(prefs.currency)
        categories = container.repository.getAllSnapshot().categories
        if (!autoStarted) {
            autoStarted = true
            delay(180)
            toggleMic()
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "quickVoicePulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.22f,
        animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse),
        label = "quickVoicePulseVal",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.58f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.92f, animationSpec = spring(dampingRatio = 0.78f)),
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                shadowElevation = 24.dp,
                border = BorderStroke(1.dp, extras.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .heightIn(max = 680.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(extras.heroStart, extras.heroEnd))
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Outlined.Mic,
                                contentDescription = null,
                                tint = extras.accentGlow,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Quick Voice Entry", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Offline • EN / हिन्दी / मराठी",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = onOpenFullApp,
                            modifier = Modifier.testTag("quick_voice_open_app_button"),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = "Open SpendWise",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("quick_voice_close_button"),
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = "Close quick voice")
                        }
                    }

                    if (savedCount != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                Icons.Outlined.CheckCircle,
                                contentDescription = "Saved",
                                tint = extras.income,
                                modifier = Modifier.size(56.dp),
                            )
                            Text(
                                "Saved $savedCount transaction(s) in English!",
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        // Compact language pills
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val langs = listOf(
                                SpokenLang.AUTO to "Auto",
                                SpokenLang.ENGLISH to "EN",
                                SpokenLang.HINDI to "हिन्दी",
                                SpokenLang.MARATHI to "मराठी",
                            )
                            items(langs) { (code, label) ->
                                FilterChip(
                                    selected = selectedLang == code,
                                    onClick = {
                                        selectedLang = code
                                        if (capture.isListening) {
                                            speechRecognizer.stopAndDestroy()
                                            beginListening()
                                        }
                                    },
                                    label = { Text(label) },
                                )
                            }
                        }

                        // Compact hero mic capture panel
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = Color.Transparent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    brush = Brush.linearGradient(listOf(extras.heroStart, extras.heroEnd)),
                                    shape = RoundedCornerShape(22.dp),
                                ),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    modifier = Modifier.size(92.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (capture.isListening) {
                                        Box(
                                            modifier = Modifier
                                                .size(72.dp)
                                                .scale(pulse)
                                                .clip(CircleShape)
                                                .background(extras.accentGlow.copy(alpha = 0.22f)),
                                        )
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = if (capture.isListening) extras.accentGlow else Color.White.copy(alpha = 0.16f),
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(CircleShape)
                                            .clickable { toggleMic() }
                                            .testTag("quick_voice_mic_button"),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (capture.isListening) Icons.Outlined.Stop else Icons.Outlined.Mic,
                                                contentDescription = if (capture.isListening) "Stop listening" else "Start listening",
                                                tint = if (capture.isListening) extras.heroStart else Color.White,
                                                modifier = Modifier.size(30.dp),
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                WaveformBars(
                                    active = capture.isListening,
                                    level = capture.rmsDb,
                                    barColor = extras.accentGlow,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = when {
                                        parsing -> "Translating & extracting…"
                                        capture.phase == SpeechPhase.PREPARING -> "Opening microphone…"
                                        capture.phase == SpeechPhase.LISTENING -> "Listening… tap to finish"
                                        capture.phase == SpeechPhase.PROCESSING -> "Processing speech…"
                                        voiceResult != null -> "Review below or tap mic again"
                                        else -> "Tap mic to speak an expense"
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                )
                                if (parsing) {
                                    Spacer(Modifier.height(8.dp))
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = extras.accentGlow,
                                    )
                                }
                                if (capture.partialText.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "\"${capture.partialText}\"",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = extras.accentGlow,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                                val err = localError ?: capture.errorMessage
                                if (!err.isNullOrBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = err,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFFCA5A5),
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }

                        // Inline parsed draft review
                        voiceResult?.let { result ->
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "English: \"${result.translatedEnglish}\"",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                result.drafts.forEach { draft ->
                                    VoiceDraftCard(
                                        draft = draft,
                                        categories = categories,
                                        onUpdate = { updated: ParsedTransactionDraft ->
                                            voiceResult = result.copy(
                                                drafts = result.drafts.map { if (it.id == updated.id) updated else it }
                                            )
                                        },
                                        onRemove = {
                                            val remaining = result.drafts.filterNot { it.id == draft.id }
                                            voiceResult = if (remaining.isEmpty()) null else result.copy(drafts = remaining)
                                        },
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = { toggleMic() },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f).height(48.dp),
                                    ) {
                                        Text("Retry")
                                    }
                                    Button(
                                        onClick = { saveDrafts() },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1.6f)
                                            .height(48.dp)
                                            .testTag("quick_voice_save_button"),
                                    ) {
                                        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Save")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
