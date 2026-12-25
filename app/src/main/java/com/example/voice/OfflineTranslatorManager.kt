package com.example.voice

import com.example.data.local.SpokenLang
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

data class TranslationModelState(
    val hindiDownloaded: Boolean = false,
    val marathiDownloaded: Boolean = false,
    val isDownloadingHindi: Boolean = false,
    val isDownloadingMarathi: Boolean = false,
    val statusMessage: String = "Offline dictionary active. Setting up Hindi & Marathi packs in background…",
)

class OfflineTranslatorManager {

    private val modelManager: RemoteModelManager by lazy { RemoteModelManager.getInstance() }
    private val autoDownloadTriggered = AtomicBoolean(false)
    private val _state = MutableStateFlow(TranslationModelState())
    val state: StateFlow<TranslationModelState> = _state.asStateFlow()

    /** Checks installed packs and silently auto-downloads missing HI/MR packs once per launch. */
    fun refreshDownloadedModels(autoDownloadMissing: Boolean = false) {
        try {
            modelManager.getDownloadedModels(TranslateRemoteModel::class.java)
                .addOnSuccessListener { models ->
                    val langs = models.map { it.language }.toSet()
                    val hi = langs.contains(TranslateLanguage.HINDI)
                    val mr = langs.contains(TranslateLanguage.MARATHI)
                    _state.value = _state.value.copy(
                        hindiDownloaded = hi,
                        marathiDownloaded = mr,
                        statusMessage = when {
                            hi && mr -> "Hindi & Marathi on-device ML Kit packs ready offline."
                            hi -> "Hindi pack ready offline. Setting up Marathi…"
                            mr -> "Marathi pack ready offline. Setting up Hindi…"
                            else -> "Built-in offline dictionary active. Setting up Hindi & Marathi packs (~30 MB each)…"
                        },
                    )
                    if (autoDownloadMissing && (!hi || !mr) && autoDownloadTriggered.compareAndSet(false, true)) {
                        if (!hi && !_state.value.isDownloadingHindi) downloadModel(SpokenLang.HINDI, silent = true)
                        if (!mr && !_state.value.isDownloadingMarathi) downloadModel(SpokenLang.MARATHI, silent = true)
                    }
                }
                .addOnFailureListener {
                    _state.value = _state.value.copy(
                        statusMessage = "Built-in offline dictionary active.",
                    )
                }
        } catch (_: Exception) {
            _state.value = _state.value.copy(
                statusMessage = "Built-in offline dictionary active.",
            )
        }
    }

    fun downloadModel(lang: String, silent: Boolean = false) {
        val isMarathi = lang == SpokenLang.MARATHI
        if (isMarathi && _state.value.isDownloadingMarathi) return
        if (!isMarathi && _state.value.isDownloadingHindi) return

        val mlLang = if (isMarathi) TranslateLanguage.MARATHI else TranslateLanguage.HINDI
        _state.value = if (isMarathi) {
            _state.value.copy(
                isDownloadingMarathi = true,
                statusMessage = if (silent) "Setting up Hindi & Marathi offline packs silently…" else "Downloading Marathi offline pack…",
            )
        } else {
            _state.value.copy(
                isDownloadingHindi = true,
                statusMessage = if (silent) "Setting up Hindi & Marathi offline packs silently…" else "Downloading Hindi offline pack…",
            )
        }
        val model = TranslateRemoteModel.Builder(mlLang).build()
        val conditions = DownloadConditions.Builder().build()
        modelManager.download(model, conditions)
            .addOnSuccessListener {
                _state.value = _state.value.copy(
                    isDownloadingHindi = if (!isMarathi) false else _state.value.isDownloadingHindi,
                    isDownloadingMarathi = if (isMarathi) false else _state.value.isDownloadingMarathi,
                )
                refreshDownloadedModels(autoDownloadMissing = false)
            }
            .addOnFailureListener { err ->
                _state.value = _state.value.copy(
                    isDownloadingHindi = if (!isMarathi) false else _state.value.isDownloadingHindi,
                    isDownloadingMarathi = if (isMarathi) false else _state.value.isDownloadingMarathi,
                    statusMessage = if (silent) {
                        "Built-in offline dictionary active. Connect to internet to finish HI/MR pack setup."
                    } else {
                        "Download failed (${err.localizedMessage ?: "Check connection"}). Dictionary fallback remains active."
                    },
                )
            }
    }

    fun deleteModel(lang: String) {
        val mlLang = if (lang == SpokenLang.MARATHI) TranslateLanguage.MARATHI else TranslateLanguage.HINDI
        val model = TranslateRemoteModel.Builder(mlLang).build()
        modelManager.deleteDownloadedModel(model)
            .addOnSuccessListener { refreshDownloadedModels(autoDownloadMissing = false) }
    }

    /** Translates strictly on-device using ML Kit ONLY if the model is already downloaded locally. Never hits cloud. */
    suspend fun translateOfflineIfReady(text: String, sourceLang: String): String? {
        if (sourceLang == SpokenLang.ENGLISH) return null
        val isReady = if (sourceLang == SpokenLang.MARATHI) _state.value.marathiDownloaded else _state.value.hindiDownloaded
        if (!isReady) return null

        val mlSource = if (sourceLang == SpokenLang.MARATHI) TranslateLanguage.MARATHI else TranslateLanguage.HINDI
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(mlSource)
            .setTargetLanguage(TranslateLanguage.ENGLISH)
            .build()
        val translator = Translation.getClient(options)
        return suspendCancellableCoroutine { cont ->
            val normalized = OfflineLexicon.normalizeDigits(text)
            translator.translate(normalized)
                .addOnSuccessListener { translated ->
                    translator.close()
                    if (cont.isActive) cont.resume(translated)
                }
                .addOnFailureListener {
                    translator.close()
                    if (cont.isActive) cont.resume(null)
                }
            cont.invokeOnCancellation { translator.close() }
        }
    }
}
