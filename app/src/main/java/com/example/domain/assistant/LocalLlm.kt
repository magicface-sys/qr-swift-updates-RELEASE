package com.example.domain.assistant

import android.content.Context
import android.net.Uri
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.CancellationException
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
    private val engineManager = ManagedEngine(
        create = {
            val options = LlmInference.LlmInferenceOptions.builder()
                .setModelPath(modelFile.absolutePath)
                .setMaxTokens(1024)
                .build()
            LlmInference.createFromOptions(context, options)
        },
        close = { llm -> runCatching { llm.close() } }
    )

    val isInstalled: Boolean get() = modelFile.exists() && modelFile.length() > MIN_MODEL_BYTES
    val modelSizeMb: Long get() = if (modelFile.exists()) modelFile.length() / (1024 * 1024) else 0L

    /** Copies a user-chosen model file into private app storage. */
    suspend fun importModel(uri: Uri, onProgressMb: (Long) -> Unit): Result<Unit> = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "ai").apply { mkdirs() }
        val tmp = File(dir, "$MODEL_NAME.tmp")
        try {
            var copied = 0L
            context.contentResolver.openInputStream(uri)?.use { input ->
                tmp.outputStream().use { out ->
                    val buffer = ByteArray(1 shl 20)
                    var checked = false
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        if (!checked) {
                            checked = true
                            ModelFileCheck.problem(ModelFileCheck.detect(buffer.copyOf(minOf(n, 16))))?.let { error(it) }
                        }
                        out.write(buffer, 0, n)
                        copied += n
                        onProgressMb(copied / (1024 * 1024))
                    }
                }
            } ?: error("Could not open the selected file.")
            require(copied > MIN_MODEL_BYTES) { "This file is too small to be a language model." }
            mutex.withLock {
                release()
                if (!tmp.renameTo(modelFile)) {
                    tmp.copyTo(modelFile, overwrite = true)
                    tmp.delete()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            tmp.delete()
            throw e
        } catch (e: Throwable) {
            tmp.delete()
            Result.failure(e)
        }
    }

    suspend fun remove() = withContext(Dispatchers.IO) {
        mutex.withLock {
            release()
            runCatching { modelFile.delete() }
        }
        Unit
    }

    /** Generates a reply. Takes a while on phones, so call it from a background coroutine. */
    suspend fun generate(userPrompt: String): Result<String> = withContext(Dispatchers.Default) {
        mutex.withLock {
            var llm: LlmInference? = null
            try {
                check(isInstalled) { "No AI model installed." }
                llm = engineManager.acquire()
                Result.success(llm.generateResponse(gemmaPrompt(userPrompt)).trim())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Result.failure(IllegalStateException(friendlyError(e), e))
            } finally {
                if (llm != null) engineManager.releaseUse()
            }
        }
    }

    /**
     * Non-blocking release safe to call from main-thread lifecycle callbacks (e.g. onCleared).
     * If inference is currently running, actual close is deferred until the in-flight call finishes.
     */
    fun release() {
        engineManager.requestRelease()
    }

    /**
     * Reference-counted engine lifecycle manager that prevents closing a native inference handle
     * while a call is in flight and avoids blocking callers of [requestRelease].
     */
    internal class ManagedEngine<T : Any>(
        private val create: () -> T,
        private val close: (T) -> Unit
    ) {
        private val lock = Any()
        private var instance: T? = null
        private var inFlight = 0
        private var pendingRelease = false

        fun acquire(): T = synchronized(lock) {
            pendingRelease = false
            val current = instance ?: create().also { instance = it }
            inFlight++
            current
        }

        fun releaseUse() {
            val toClose: T? = synchronized(lock) {
                check(inFlight > 0) { "releaseUse called without matching acquire" }
                inFlight--
                if (inFlight == 0 && pendingRelease) {
                    val detached = instance
                    instance = null
                    pendingRelease = false
                    detached
                } else {
                    null
                }
            }
            if (toClose != null) close(toClose)
        }

        fun requestRelease() {
            val toClose: T? = synchronized(lock) {
                if (inFlight > 0) {
                    pendingRelease = true
                    null
                } else {
                    val detached = instance
                    instance = null
                    pendingRelease = false
                    detached
                }
            }
            if (toClose != null) close(toClose)
        }
    }

    companion object {
        /** Turns a native/engine failure into something the user can act on. */
        fun friendlyError(e: Throwable): String {
            val msg = e.message.orEmpty()
            return when {
                e is OutOfMemoryError || msg.contains("memory", true) ->
                    "Phone ki memory kam padi. Chhota model (jaise Gemma 1B/2B int4) import karein aur baaki apps band karein."
                msg.contains("model", true) || msg.contains("load", true) || msg.contains("init", true) ->
                    "Model load nahi hua. File poori copy hui ya nahi check karein, ya doosra `.task` model try karein."
                else -> msg.ifBlank { "Model chalane mein dikkat aayi." }
            }
        }

        const val MODEL_NAME = "model.task"
        private const val MIN_MODEL_BYTES = 50L * 1024 * 1024

        /** Gemma chat format. Other model families also accept plain text, just less precisely. */
        fun gemmaPrompt(user: String): String =
            "<start_of_turn>user\n${AssistantKnowledge.systemPrompt}\n\n$user<end_of_turn>\n<start_of_turn>model\n"
    }
}
