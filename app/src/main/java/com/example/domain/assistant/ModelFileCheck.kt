package com.example.domain.assistant

/** Recognises which kind of model file the user picked, from its first bytes. */
object ModelFileCheck {

    enum class Kind { MEDIAPIPE_TASK, TFLITE, GGUF, LITERT_LM, UNKNOWN }

    fun detect(header: ByteArray): Kind {
        fun startsWith(s: String, offset: Int = 0): Boolean =
            header.size >= offset + s.length && s.indices.all { header[offset + it] == s[it].code.toByte() }
        return when {
            startsWith("GGUF") -> Kind.GGUF
            startsWith("LITERTLM") -> Kind.LITERT_LM
            startsWith("PK") -> Kind.MEDIAPIPE_TASK
            startsWith("TFL3", 4) -> Kind.TFLITE
            else -> Kind.UNKNOWN
        }
    }

    /** Null when the file can be used; otherwise a clear explanation for the user. */
    fun problem(kind: Kind): String? = when (kind) {
        Kind.MEDIAPIPE_TASK, Kind.TFLITE -> null
        Kind.GGUF ->
            "Ye GGUF file hai (llama.cpp ke liye). BigBee Picker abhi GGUF nahi chala sakta. Gemma ka MediaPipe `.task` version import karein (Hugging Face par 'litert-community' ke Gemma .task models)."
        Kind.LITERT_LM ->
            "Ye `.litertlm` file hai, jo abhi BigBee Picker mein supported nahi hai. Usi model ka `.task` version import karein."
        Kind.UNKNOWN ->
            "Ye file pehchani nahi gayi. BigBee Picker sirf MediaPipe `.task` model files (jaise Gemma 2B/3 1B int4) chala sakta hai."
    }
}
