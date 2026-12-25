package com.example.domain.assistant

/** What the free Open Facts databases (Food, Beauty, Products, Pet Food) said about one barcode. */
data class VerifiedProduct(
    val barcode: String,
    val name: String,
    val brand: String?,
    val quantity: String?,
    val category: String?,
    val countryOfOrigin: String?,
    val sourceLabel: String,
    val sourceUrl: String?,
    val fromCache: Boolean
)

sealed interface OnlineLookupResult {
    data class Found(val product: VerifiedProduct) : OnlineLookupResult
    data class NotFound(val barcode: String) : OnlineLookupResult
    data class InvalidBarcode(val reason: String) : OnlineLookupResult
    /** Offline, rate limited or the server is having trouble. Says nothing about whether the product exists. */
    data class Unavailable(val message: String) : OnlineLookupResult
}

fun interface OnlineProductLookup {
    suspend fun lookup(barcode: String): OnlineLookupResult
}

/** Turns lookup results into plain text. Every value shown here comes from the database, none is guessed. */
object VerifiedProductText {

    fun describe(p: VerifiedProduct): String = buildString {
        append("Open Facts database se (community data, official GS1 verification nahi):\n")
        append("\u2022 Naam: ").append(p.name).append('\n')
        p.brand?.let { append("\u2022 Brand: ").append(it).append('\n') }
        p.quantity?.let { append("\u2022 Quantity: ").append(it).append('\n') }
        p.category?.let { append("\u2022 Category: ").append(it).append('\n') }
        p.countryOfOrigin?.let { append("\u2022 Origin: ").append(it).append('\n') }
        append("\u2022 Barcode: ").append(p.barcode).append('\n')
        append("\u2022 Source: ").append(p.sourceLabel)
        p.sourceUrl?.let { append(" \u2014 ").append(it) }
        if (p.fromCache) append("\n(Phone mein saved copy)")
    }

    fun unavailable(r: OnlineLookupResult, barcode: String): String? = when (r) {
        is OnlineLookupResult.NotFound ->
            "Barcode $barcode kisi Open Facts database (Food, Beauty, Products, Pet Food) mein nahi mila. Isliye naam ya brand main nahi bata sakta; photo ke text se jo mila wahi dikha raha hoon."
        is OnlineLookupResult.InvalidBarcode ->
            "Barcode $barcode sahi nahi lag raha (${r.reason}). Photo ya number dobara check karein."
        is OnlineLookupResult.Unavailable ->
            "Online product database abhi nahi mila (${r.message}). Internet check karke dobara try karein."
        is OnlineLookupResult.Found -> null
    }
}
