package com.example.domain.assistant

import android.content.Context
import android.net.Uri
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Optional on-device language model (MediaPipe LLM Inference, e.g. a Gemma `.task` file).
 * The model never leaves the phone and nothing is sent to a server. The assistant still works
 * without it for QR, container, product and photo tasks.
 */
class LocalLlm(private val context: Context) {

    private val modelFile: File get() = File(File(context.filesDir, "ai"), MODEL_NAME)
    private val mutex = Mutex()
    private var engine: LlmInference? = null

    val isInstalled: Boolean get() = modelFile.exists() && modelFile.length() > MIN_MODEL_BYTES
    val modelSizeMb: Long get() = if (modelFile.exists()) modelFile.length() / (1024 * 1024) else 0L

    /** Copies a user-chosen model file into private app storage. */
    suspend fun importModel(uri: Uri, onProgressMb: (Long) -> Unit): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "ai").apply { mkdirs() }
            val tmp = File(dir, "$MODEL_NAME.tmp")
            var copied = 0L
            context.contentResolver.openInputStream(uri)?.use { input ->
                tmp.outputStream().use { out ->
                    val buffer = ByteArray(1 shl 20)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        copied += n
                        onProgressMb(copied / (1024 * 1024))
                    }
                }
            } ?: error("Could not open the selected file.")
            require(copied > MIN_MODEL_BYTES) { "This file is too small to be a language model." }
            release()
            if (!tmp.renameTo(modelFile)) {
                tmp.copyTo(modelFile, overwrite = true)
                tmp.delete()
            }
        }.onFailure { File(File(context.filesDir, "ai"), "$MODEL_NAME.tmp").delete() }
    }

    suspend fun remove() = withContext(Dispatchers.IO) {
        release()
        runCatching { modelFile.delete() }
        Unit
    }

    /** Generates a reply. Takes a while on phones, so call it from a background coroutine. */
    suspend fun generate(userPrompt: String): Result<String> = withContext(Dispatchers.Default) {
        mutex.withLock {
            runCatching {
                check(isInstalled) { "No AI model installed." }
                val llm = engine ?: run {
                    val options = LlmInference.LlmInferenceOptions.builder()
                        .setModelPath(modelFile.absolutePath)
                        .setMaxTokens(1024)
                        .build()
                    LlmInference.createFromOptions(context, options).also { engine = it }
                }
                llm.generateResponse(gemmaPrompt(userPrompt)).trim()
            }
        }
    }

    fun release() {
        runCatching { engine?.close() }
        engine = null
    }

    companion object {
        const val MODEL_NAME = "model.task"
        private const val MIN_MODEL_BYTES = 50L * 1024 * 1024

        /** Gemma chat format. Other model families also accept plain text, just less precisely. */
        fun gemmaPrompt(user: String): String =
            "<start_of_turn>user\n${AssistantKnowledge.systemPrompt}\n\n$user<end_of_turn>\n<start_of_turn>model\n"
    }
}
