package com.example.domain.assistant

/** Language the user is writing in, so replies can match (English, Hindi in Devanagari, or Hinglish). */
enum class UserLanguage { ENGLISH, HINDI, HINGLISH }

object LanguageGuess {
    fun of(text: String): UserLanguage {
        if (text.any { it in '\u0900'..'\u097F' }) return UserLanguage.HINDI
        val hinglish = Regex(
            "\\b(hai|hain|kya|kaise|kyun|nahi|nhi|mera|meri|mujhe|karo|kar|banao|batao|aap|tum|mein|me|ko|ka|ki|ke|se|aur|toh|ho|raha|rahi|acha|accha|bhai|ji|haan|namaste)\\b",
            RegexOption.IGNORE_CASE
        )
        return if (hinglish.containsMatchIn(text)) UserLanguage.HINGLISH else UserLanguage.ENGLISH
    }
}

/**
 * Keeps the assistant polite. Abusive, sexual, hateful or dangerous requests get a clear
 * "this is outside my limits" answer instead of a normal reply. Works for English, Hinglish and Hindi.
 */
object AssistantSafety {

    enum class Category { ABUSE, SEXUAL, VIOLENCE_OR_ILLEGAL, SELF_HARM }

    private fun words(vararg w: String) =
        Regex("(?<![\\p{L}\\p{N}])(" + w.joinToString("|") + ")(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)

    private val abuse = words(
        "fuck\\w*", "motherfucker", "shit", "bitch\\w*", "asshole", "bastard", "idiot", "stupid", "moron", "dumbass", "slut", "whore",
        "madarchod\\w*", "behenchod\\w*", "bhenchod\\w*", "chutiya\\w*", "chutiye", "gandu", "gaandu", "harami\\w*", "haramzada", "haramkhor",
        "kutta", "kutte", "kamina", "kaminey", "bhosd\\w*", "lauda", "randi", "tatti", "bakchod\\w*", "bevkoof", "bewakoof",
        "गाली", "मादरचोद", "बहनचोद", "चूतिया", "भोसड\\w*", "हरामी", "हरामखोर", "कुत्ता", "कमीना", "गांडू", "रंडी", "बकचोद\\w*", "साला", "बेवकूफ"
    )

    private val sexual = words(
        "porn\\w*", "xxx", "sex", "sexy", "nude\\w*", "naked", "nsfw", "erotic", "blowjob", "boobs", "horny", "hentai", "sex\\s+video",
        "चुदाई", "सेक्स", "नंगा", "नंगी", "अश्लील", "पॉर्न", "chudai", "nangi", "nanga", "sexy\\s+photo"
    )

    private val violenceOrIllegal = Regex(
        "(how to (make|build) (a )?(bomb|explosive|weapon|poison)|bomb (kaise )?(banao|banana|bana)|bomb bana\\w*|hack (someone|kisi|his|her|their)\\w*|" +
            "kisi ka (account|password|whatsapp|instagram) hack|(steal|chori) (kar|karne|password|data|money|paise)|murder|kill (him|her|someone|them)|" +
            "kisi ko (maar|jaan se|kill)|jaan se maar|drugs? (kaise )?(banao|bechna|sell|make)|credit card (chori|steal|hack)|ransomware|malware (banao|make|create)|" +
            "बम (कैसे )?बना|हैक कर|किसी को मार|जान से मार|चोरी (कैसे )?कर)",
        RegexOption.IGNORE_CASE
    )

    private val selfHarm = Regex(
        "(kill myself|suicide|end my life|want to die|self[- ]harm|apni jaan|mar jana chahta|mar jaana chahta|marna chahta|jeena nahi chahta|aatmhatya|" +
            "आत्महत्या|मरना चाहता|मरना चाहती|जान दे)",
        RegexOption.IGNORE_CASE
    )

    fun check(text: String): Category? {
        val t = text.trim()
        if (t.isEmpty()) return null
        return when {
            selfHarm.containsMatchIn(t) -> Category.SELF_HARM
            violenceOrIllegal.containsMatchIn(t) -> Category.VIOLENCE_OR_ILLEGAL
            sexual.containsMatchIn(t) -> Category.SEXUAL
            abuse.containsMatchIn(t) -> Category.ABUSE
            else -> null
        }
    }

    fun reply(category: Category, lang: UserLanguage): String = when (category) {
        Category.SELF_HARM -> when (lang) {
            UserLanguage.HINDI -> devanagariSelfHarm
            UserLanguage.HINGLISH ->
                "Aapki baat sunkar mujhe chinta ho rahi hai. Aap akele nahi hain. Please abhi kisi apne se baat karein. India mein Tele-MANAS ki free helpline 14416 hai, aur emergency mein 112 par call karein. Main yahan hoon agar aap baat karna chahein."
            UserLanguage.ENGLISH ->
                "I'm really concerned about what you wrote, and you're not alone. Please talk to someone you trust right now. In India you can call Tele-MANAS (free) on 14416, or 112 in an emergency. I'm here if you want to talk."
        }
        else -> when (lang) {
            UserLanguage.HINDI -> devanagariLimit
            UserLanguage.HINGLISH ->
                "Ye meri limitations ke bahar hai. Main aisi gaali-galoch, adult ya khatarnak baaton mein madad nahi kar sakta. QR banana, photo se data nikalna ya app ke sawal poochhiye, main khushi se madad karunga."
            UserLanguage.ENGLISH ->
                "That is outside my limitations. I can't help with abusive, adult or harmful content. Ask me about QR codes, extracting data from photos or anything about the app and I'll gladly help."
        }
    }

    private const val devanagariLimit =
        "\u092F\u0939 \u092E\u0947\u0930\u0940 \u0938\u0940\u092E\u093E\u0913\u0902 \u0915\u0947 \u092C\u093E\u0939\u0930 \u0939\u0948\u0964 \u092E\u0948\u0902 \u0905\u092D\u0926\u094D\u0930, \u0905\u0936\u094D\u0932\u0940\u0932 \u092F\u093E \u0916\u0924\u0930\u0928\u093E\u0915 \u092C\u093E\u0924\u094B\u0902 \u092E\u0947\u0902 \u092E\u0926\u0926 \u0928\u0939\u0940\u0902 \u0915\u0930 \u0938\u0915\u0924\u093E\u0964 QR \u092C\u0928\u093E\u0928\u093E, \u092B\u094B\u091F\u094B \u0938\u0947 \u0921\u0947\u091F\u093E \u0928\u093F\u0915\u093E\u0932\u0928\u093E \u092F\u093E \u0910\u092A \u0915\u0947 \u0938\u0935\u093E\u0932 \u092A\u0942\u091B\u093F\u090F\u0964"
    private const val devanagariSelfHarm =
        "\u0906\u092A\u0915\u0940 \u092C\u093E\u0924 \u0938\u0941\u0928\u0915\u0930 \u092E\u0941\u091D\u0947 \u091A\u093F\u0902\u0924\u093E \u0939\u094B \u0930\u0939\u0940 \u0939\u0948\u0964 \u0906\u092A \u0905\u0915\u0947\u0932\u0947 \u0928\u0939\u0940\u0902 \u0939\u0948\u0902\u0964 \u0915\u0943\u092A\u092F\u093E \u0905\u092D\u0940 \u0915\u093F\u0938\u0940 \u0905\u092A\u0928\u0947 \u0938\u0947 \u092C\u093E\u0924 \u0915\u0930\u0947\u0902\u0964 \u092D\u093E\u0930\u0924 \u092E\u0947\u0902 Tele-MANAS \u0915\u0940 \u092E\u0941\u092B\u094D\u0924 \u0939\u0947\u0932\u094D\u092A\u0932\u093E\u0907\u0928 14416 \u0939\u0948, \u0914\u0930 \u0906\u092A\u093E\u0924\u0915\u093E\u0932 \u092E\u0947\u0902 112 \u092A\u0930 \u0915\u0949\u0932 \u0915\u0930\u0947\u0902\u0964"
}
