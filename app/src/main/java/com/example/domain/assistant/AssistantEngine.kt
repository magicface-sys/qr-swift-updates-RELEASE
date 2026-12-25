package com.example.domain.assistant

import android.graphics.Bitmap
import com.example.domain.container.ContainerIdParser
import com.example.domain.product.MlKitProductAnalyzer
import com.example.security.AiSafetyGuard

/**
 * The assistant brain. Everything runs on the phone: rules and ML Kit for QR, container and product
 * tasks, plus the optional local language model for open questions.
 */
class AssistantEngine(
    private val analyzer: MlKitProductAnalyzer,
    private val labeler: PhotoLabeler,
    private val llm: LocalLlm,
    private val onlineLookup: OnlineProductLookup? = null
) {
    val hasLanguageModel: Boolean get() = llm.isInstalled

    suspend fun handle(text: String, image: Bitmap?): AssistantReply {
        val lang = LanguageGuess.of(text)
        AssistantSafety.check(text)?.let { return AssistantReply(AssistantSafety.reply(it, lang)) }
        if (image == null) SmallTalk.reply(text, lang)?.let { return AssistantReply(it) }
        return when (val intent = IntentRouter.route(text, hasImage = image != null)) {
            is AssistantIntent.CreateQr -> createQr(intent.content)
            is AssistantIntent.BulkQr -> bulkQr(intent.items)
            AssistantIntent.Help -> AssistantReply(AssistantKnowledge.capabilities)
            is AssistantIntent.BarcodeLookup -> barcodeLookup(intent.code)
            is AssistantIntent.Chat -> chat(intent.text)
            else -> photoTask(intent, text, image ?: return AssistantReply("Pehle photo attach karein."))
        }
    }

    private fun createQr(content: String): AssistantReply {
        if (content.isBlank()) {
            return AssistantReply("QR mein kya daalna hai? Text, link ya number likhiye, jaise: qr banao for https://example.com")
        }
        return AssistantReply(
            text = "Ye lijiye, \"${content.take(80)}\" ka QR taiyaar hai.",
            actions = listOf(AssistantAction.OpenGenerator(content)),
            qrContent = content
        )
    }

    private fun bulkQr(items: List<String>): AssistantReply {
        val clean = items.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (clean.isEmpty()) return AssistantReply("Bulk QR ke liye kuch entries nahi mili.")
        val shown = clean.take(5).joinToString("\n") { "\u2022 $it" } + if (clean.size > 5) "\n\u2026 aur ${clean.size - 5}" else ""
        return AssistantReply(
            text = "${clean.size} entries mili:\n$shown\n\nBulk screen mein QR preview dekh sakte hain.",
            actions = listOf(AssistantAction.OpenBulk(clean))
        )
    }

    private suspend fun barcodeLookup(code: String): AssistantReply {
        val lookup = onlineLookup ?: return AssistantReply("Online product lookup is build mein available nahi hai.")
        val result = lookup.lookup(code)
        return if (result is OnlineLookupResult.Found) {
            AssistantReply(VerifiedProductText.describe(result.product), listOf(AssistantAction.OpenGenerator(result.product.barcode)))
        } else {
            AssistantReply(VerifiedProductText.unavailable(result, code) ?: "Kuch jawab nahi mila.")
        }
    }

    /** Looks the first barcode found in the photo up in the free Open Facts databases. Null when there is none. */
    private suspend fun verifiedFor(barcodes: List<String>): Pair<String, OnlineLookupResult>? {
        val lookup = onlineLookup ?: return null
        val code = barcodes.map { it.filter(Char::isDigit) }.firstOrNull { it.length in 8..14 } ?: return null
        return code to lookup.lookup(code)
    }

    private suspend fun chat(text: String): AssistantReply {
        AssistantKnowledge.faqAnswer(text)?.let { return AssistantReply(it) }
        if (llm.isInstalled) {
            val result = llm.generate(text)
            return result.fold(
                onSuccess = { AssistantReply(AiSafetyGuard.sanitizeAssistantOutput(it).ifBlank { "Mujhe iska jawab nahi mila." }) },
                onFailure = { AssistantReply("AI model chalane mein dikkat aayi: ${it.message ?: "unknown"}") }
            )
        }
        return AssistantReply(
            "Is sawal ka free-form jawab dene ke liye phone par AI model chahiye. Upar settings (\u2699) se model file import karein. " +
                "Tab tak main ye sab kar sakta hoon:\n\n${AssistantKnowledge.capabilities}"
        )
    }

    private suspend fun photoTask(intent: AssistantIntent, text: String, image: Bitmap): AssistantReply {
        val scan = analyzer.analyzeBitmap(image)
        val ocr = scan.combinedOcrText
        return when (intent) {
            AssistantIntent.ExtractContainers -> {
                val parsed = ContainerIdParser.parse(ocr)
                if (parsed.ids.isEmpty()) {
                    AssistantReply("Is photo mein koi container ID nahi mili. Seedhi aur saaf photo try karein.")
                } else {
                    val shown = parsed.ids.take(8).joinToString("\n") { "\u2022 $it" } + if (parsed.ids.size > 8) "\n\u2026 aur ${parsed.ids.size - 8}" else ""
                    AssistantReply(
                        "${parsed.ids.size} container ID mili (naam, date aur location chhod diye):\n$shown\n\nQR banane se pehle ek baar list check kar lein.",
                        actions = listOf(AssistantAction.OpenBulk(parsed.ids))
                    )
                }
            }
            AssistantIntent.ReadText -> AssistantReply(
                if (ocr.isBlank()) "Photo mein koi text nahi mila. Seedhi aur saaf photo try karein." else "Photo ka text:\n\n${ocr.take(3000)}"
            )
            is AssistantIntent.FindInPhoto -> findInPhoto(intent.query, ocr, image)
            AssistantIntent.DescribePhoto -> {
                val labels = labeler.label(image).take(8)
                val sb = StringBuilder()
                if (labels.isNotEmpty()) sb.append("Photo mein dikh raha hai: ").append(labels.joinToString(", ") { it.first }).append(".")
                if (ocr.isNotBlank()) sb.append("\n\nPhoto ka text:\n").append(ocr.take(600))
                AssistantReply(if (sb.isBlank()) "Photo mein kuch pehchaan nahi paya." else sb.toString())
            }
            is AssistantIntent.ProductInfo -> productInfo(intent.question, scan.barcodes.map { it.rawValue }, ocr, scan.inferredProductName, image)
            else -> AssistantReply("Ye kaam mujhse nahi ho paya.")
        }
    }

    private suspend fun findInPhoto(query: String, ocr: String, image: Bitmap): AssistantReply {
        val q = query.trim().lowercase()
        val textHits = ocr.lines().map { it.trim() }.filter { it.isNotEmpty() && it.lowercase().contains(q) }
        val labelHits = labeler.label(image).filter { it.first.lowercase().contains(q) || q.contains(it.first.lowercase()) }
        if (textHits.isEmpty() && labelHits.isEmpty()) {
            return AssistantReply("Photo mein \"$query\" nahi mila.")
        }
        val sb = StringBuilder("\"$query\" mil gaya.")
        if (textHits.isNotEmpty()) sb.append("\n\nText mein:\n").append(textHits.take(8).joinToString("\n") { "\u2022 $it" })
        if (labelHits.isNotEmpty()) sb.append("\n\nObject ke roop mein: ").append(labelHits.joinToString(", ") { "${it.first} (${(it.second * 100).toInt()}%)" })
        return AssistantReply(sb.toString())
    }

    private suspend fun productInfo(
        question: String,
        barcodes: List<String>,
        ocr: String,
        inferredName: String,
        image: Bitmap
    ): AssistantReply {
        val verified = verifiedFor(barcodes)
        val verifiedProduct = (verified?.second as? OnlineLookupResult.Found)?.product
        val facts = ProductDataExtractor.extract(ocr, barcodes, verifiedProduct?.name ?: inferredName)
        // Name, brand, size, category and origin questions are answered from the database; price, dates and batch only from the pack.
        if (verifiedProduct != null && Regex("naam|name|brand|company|kisne|category|origin|country|quantity|size|kya hai|what is", RegexOption.IGNORE_CASE).containsMatchIn(question) &&
            ProductDataExtractor.answer(question, facts) == null
        ) {
            return withQrAction(VerifiedProductText.describe(verifiedProduct), facts)
        }
        val verifiedNote = when {
            verifiedProduct != null -> "\n\n" + VerifiedProductText.describe(verifiedProduct)
            verified != null -> VerifiedProductText.unavailable(verified.second, verified.first)?.let { "\n\n$it" }.orEmpty()
            else -> ""
        }
        if (question.isBlank()) {
            val labels = labeler.label(image).take(3).joinToString(", ") { it.first }
            val extra = if (labels.isNotBlank()) "\n\nPhoto mein: $labels" else ""
            return withQrAction(ProductDataExtractor.summary(facts) + extra + verifiedNote, facts)
        }
        if (Regex("damage|kharab|toota|phata|dent", RegexOption.IGNORE_CASE).containsMatchIn(question)) {
            return AssistantReply(
                "Packaging damage pehchanne ka model abhi app mein nahi hai, isliye main ise sach-much check nahi kar sakta. " +
                    "Product ka data chahiye to price, expiry, batch jaisa kuch puchhiye."
            )
        }
        ProductDataExtractor.answer(question, facts)?.let { return withQrAction(it + verifiedNote, facts) }
        if (llm.isInstalled && !facts.isEmpty) {
            val prompt = "Product photo se mila data:\n${ProductDataExtractor.summary(facts)}\n\nPhoto ka text:\n${ocr.take(1500)}\n\n" +
                "Sawal: $question\nSirf upar ke data ke basis par jawab do. Jo data nahi hai use mat banao."
            return llm.generate(prompt).fold(
                onSuccess = { withQrAction(it, facts) },
                onFailure = { withQrAction(ProductDataExtractor.summary(facts), facts) }
            )
        }
        return withQrAction(ProductDataExtractor.summary(facts) + verifiedNote, facts)
    }

    private fun withQrAction(text: String, facts: ProductFacts): AssistantReply {
        val code = facts.barcodes.firstOrNull()
        return if (code != null && text.isNotBlank()) {
            AssistantReply(text, listOf(AssistantAction.OpenGenerator(code)))
        } else {
            AssistantReply(text)
        }
    }
}
