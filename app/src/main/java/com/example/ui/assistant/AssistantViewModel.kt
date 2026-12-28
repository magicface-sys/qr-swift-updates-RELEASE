package com.example.ui.assistant

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domain.assistant.AssistantAction
import com.example.domain.assistant.AssistantEngine
import com.example.domain.assistant.LocalLlm
import com.example.domain.container.ContainerQrRenderer
import com.example.domain.container.ContainerQrStyle
import com.example.domain.product.MlKitProductAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ChatMessage(
    val id: Long,
    val fromUser: Boolean,
    val text: String,
    val photo: ImageBitmap? = null,
    val actions: List<AssistantAction> = emptyList(),
    val qrPreview: ImageBitmap? = null
)

data class AssistantUiState(
    val messages: List<ChatMessage> = emptyList(),
    val isThinking: Boolean = false,
    val thinkingLabel: String = "",
    val attachedPhoto: Bitmap? = null,
    val modelInstalled: Boolean = false,
    val modelSizeMb: Long = 0L,
    /** Non-null while a model file is being copied in (MB copied so far). */
    val modelImportMb: Long? = null,
    val notice: String? = null
)

class AssistantViewModel(
    application: Application,
    private val engine: AssistantEngine,
    private val llm: LocalLlm,
    private val analyzer: MlKitProductAnalyzer,
    private val renderer: ContainerQrRenderer
) : ViewModel() {

    private val appContext: Context = application.applicationContext
    private var nextId = 1L
    private var job: Job? = null

    private val _state = MutableStateFlow(
        AssistantUiState(
            messages = listOf(
                ChatMessage(
                    id = 0L,
                    fromUser = false,
                    text = "Namaste! Main BigBee Picker Assistant hoon. QR banwa sakte hain, photo se container IDs ya product ka data nikalwa sakte hain, " +
                        "ya app ke baare mein kuch bhi puchh sakte hain. Sab kuch aapke phone par hi chalta hai."
                )
            ),
            modelInstalled = llm.isInstalled,
            modelSizeMb = llm.modelSizeMb
        )
    )
    val state: StateFlow<AssistantUiState> = _state.asStateFlow()

    fun attachPhoto(uri: Uri) {
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                runCatching { analyzer.decodeGalleryBitmap(appContext, uri, 3000) }.getOrNull()
            }
            _state.update {
                if (bitmap == null) it.copy(notice = "Photo khol nahi paya. Dusri photo try karein.")
                else it.copy(attachedPhoto = bitmap)
            }
        }
    }

    fun removePhoto() = _state.update { it.copy(attachedPhoto = null) }

    fun send(rawText: String) {
        val text = rawText.trim()
        val photo = _state.value.attachedPhoto
        if ((text.isEmpty() && photo == null) || _state.value.isThinking) return

        val thumb = photo?.let { thumbnail(it) }
        val userMessage = ChatMessage(nextId++, true, text.ifEmpty { "(photo)" }, photo = thumb)
        _state.update {
            it.copy(
                messages = it.messages + userMessage,
                attachedPhoto = null,
                isThinking = true,
                thinkingLabel = if (photo != null) "Photo padh raha hoon\u2026" else "Soch raha hoon\u2026"
            )
        }
        job = viewModelScope.launch {
            val message = try {
                val r = engine.handle(text, photo)
                val qr = r.qrContent?.let { content ->
                    withContext(Dispatchers.Default) {
                        renderer.render(content, ContainerQrStyle(sizePx = 384, showCaption = false)).getOrNull()
                    }
                }
                ChatMessage(nextId++, false, r.text, actions = r.actions, qrPreview = qr?.asImageBitmap())
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                ChatMessage(nextId++, false, "Kuch gadbad ho gayi: ${e.message ?: "unknown error"}")
            }
            _state.update { it.copy(messages = it.messages + message, isThinking = false, thinkingLabel = "") }
        }
    }

    private fun thumbnail(bitmap: Bitmap): ImageBitmap {
        val scale = 320f / maxOf(bitmap.width, bitmap.height)
        val t = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true) else bitmap
        return t.asImageBitmap()
    }

    fun clearChat() {
        job?.cancel()
        _state.update { it.copy(messages = it.messages.take(1), isThinking = false, thinkingLabel = "", attachedPhoto = null) }
    }

    fun importModel(uri: Uri) {
        if (_state.value.modelImportMb != null) return
        viewModelScope.launch {
            _state.update { it.copy(modelImportMb = 0L) }
            val result = llm.importModel(uri) { mb -> _state.update { s -> s.copy(modelImportMb = mb) } }
            _state.update {
                it.copy(
                    modelImportMb = null,
                    modelInstalled = llm.isInstalled,
                    modelSizeMb = llm.modelSizeMb,
                    notice = if (result.isSuccess) "AI model install ho gaya." else (result.exceptionOrNull()?.message ?: "Model import nahi hua.")
                )
            }
        }
    }

    fun removeModel() {
        viewModelScope.launch {
            llm.remove()
            _state.update { it.copy(modelInstalled = false, modelSizeMb = 0L, notice = "AI model hata diya.") }
        }
    }

    fun consumeNotice() = _state.update { it.copy(notice = null) }

    override fun onCleared() {
        llm.release()
    }

    class Factory(
        private val application: Application,
        private val engine: AssistantEngine,
        private val llm: LocalLlm,
        private val analyzer: MlKitProductAnalyzer,
        private val renderer: ContainerQrRenderer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            AssistantViewModel(application, engine, llm, analyzer, renderer) as T
    }
}
