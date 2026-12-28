package com.example.domain.assistant

/** Friendly everyday replies in English, Hindi (Devanagari) and Hinglish that work without any AI model. */
object SmallTalk {

    private fun has(t: String, vararg r: String) = r.any { Regex(it, RegexOption.IGNORE_CASE).containsMatchIn(t) }

    private fun pick(lang: UserLanguage, en: String, hinglish: String, hi: String) = when (lang) {
        UserLanguage.ENGLISH -> en
        UserLanguage.HINGLISH -> hinglish
        UserLanguage.HINDI -> hi
    }

    fun reply(text: String, lang: UserLanguage): String? {
        val t = text.trim().lowercase()
        if (t.length > 80) return null
        return when {
            has(t, "^(hi|hii+|hello|hey|namaste|namaskar|good (morning|afternoon|evening))\\b[ !.]*$", "^\u0928\u092E\u0938\u094D\u0924\u0947", "^\u0939\u0947\u0932\u094B") ->
                pick(lang, "Hello! I'm the BigBee Picker assistant. I can make QR codes, read container IDs and product details from photos, and answer questions about the app. What do you need?",
                    "Namaste! Main BigBee Picker ka assistant hoon. QR banana, photo se container ID ya product data nikalna, ya app ke sawal \u2014 bataiye kya karna hai?",
                    "\u0928\u092E\u0938\u094D\u0924\u0947! \u092E\u0948\u0902 BigBee Picker \u0915\u093E \u0938\u0939\u093E\u092F\u0915 \u0939\u0942\u0901\u0964 QR \u092C\u0928\u093E\u0928\u093E, \u092B\u094B\u091F\u094B \u0938\u0947 \u0921\u0947\u091F\u093E \u0928\u093F\u0915\u093E\u0932\u0928\u093E \u092F\u093E \u0910\u092A \u0915\u0947 \u0938\u0935\u093E\u0932 \u2014 \u092C\u0924\u093E\u0907\u090F \u0915\u094D\u092F\u093E \u0915\u0930\u0928\u093E \u0939\u0948?")
            has(t, "how are you", "kaise ho", "kaisa hai", "kya haal", "\u0915\u0948\u0938\u0947 \u0939\u094B", "\u0915\u094D\u092F\u093E \u0939\u093E\u0932") ->
                pick(lang, "I'm doing well, thank you! How can I help you?", "Main badhiya hoon, shukriya! Aapki kya madad karun?", "\u092E\u0948\u0902 \u092C\u0922\u093C\u093F\u092F\u093E \u0939\u0942\u0901, \u0927\u0928\u094D\u092F\u0935\u093E\u0926! \u0906\u092A\u0915\u0940 \u0915\u094D\u092F\u093E \u092E\u0926\u0926 \u0915\u0930\u0942\u0901?")
            has(t, "who are you", "your name", "tum kaun", "aap kaun", "tumhara naam", "aapka naam", "\u0924\u0941\u092E \u0915\u094C\u0928", "\u0906\u092A \u0915\u094C\u0928", "\u0924\u0941\u092E\u094D\u0939\u093E\u0930\u093E \u0928\u093E\u092E") ->
                pick(lang, "I'm the BigBee Picker assistant, built into this app. My basic tools run on your phone, so your photos are not uploaded anywhere.",
                    "Main BigBee Picker ka assistant hoon, is app mein hi bana hua. Mere basic tools aapke phone par chalte hain, isliye photo kahin upload nahi hoti.",
                    "\u092E\u0948\u0902 BigBee Picker \u0915\u093E \u0938\u0939\u093E\u092F\u0915 \u0939\u0942\u0901, \u0907\u0938\u0940 \u0910\u092A \u092E\u0947\u0902 \u092C\u0928\u093E\u0964 \u092E\u0947\u0930\u0947 \u092C\u0941\u0928\u093F\u092F\u093E\u0926\u0940 \u091F\u0942\u0932 \u0906\u092A\u0915\u0947 \u092B\u094B\u0928 \u092A\u0930 \u091A\u0932\u0924\u0947 \u0939\u0948\u0902, \u0907\u0938\u0932\u093F\u090F \u092B\u094B\u091F\u094B \u0915\u0939\u0940\u0902 \u0905\u092A\u0932\u094B\u0921 \u0928\u0939\u0940\u0902 \u0939\u094B\u0924\u0940\u0964")
            has(t, "^(thanks|thank you|thx|shukriya|dhanyavad|dhanyawad)\\b", "\u0927\u0928\u094D\u092F\u0935\u093E\u0926", "\u0936\u0941\u0915\u094D\u0930\u093F\u092F\u093E") ->
                pick(lang, "You're welcome! Let me know if you need anything else.", "Koi baat nahi! Aur kuch chahiye to bataiye.", "\u0915\u094B\u0908 \u092C\u093E\u0924 \u0928\u0939\u0940\u0902! \u0914\u0930 \u0915\u0941\u091B \u091A\u093E\u0939\u093F\u090F \u0924\u094B \u092C\u0924\u093E\u0907\u090F\u0964")
            has(t, "^(bye|goodbye|good night|alvida|tata)\\b", "\u0905\u0932\u0935\u093F\u0926\u093E") ->
                pick(lang, "Goodbye! Come back anytime.", "Alvida! Kabhi bhi wapas aaiye.", "\u0905\u0932\u0935\u093F\u0926\u093E! \u0915\u092D\u0940 \u092D\u0940 \u0932\u094C\u091F\u093F\u090F\u0964")
            else -> null
        }
    }
}
