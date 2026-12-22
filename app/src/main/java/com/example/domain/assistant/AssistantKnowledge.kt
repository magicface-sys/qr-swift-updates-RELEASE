package com.example.domain.assistant

/** Built-in troubleshooting answers (work offline, no model needed) and the prompt for the optional local LLM. */
object AssistantKnowledge {

    private data class Faq(val keywords: List<String>, val answer: String)

    private val faqs = listOf(
        Faq(
            listOf("namaste", "hello", "hi", "hey", "hii", "thanks", "thank", "shukriya", "dhanyavad"),
            "Namaste! Main Switz ka assistant hoon. QR banwana ho, photo se container ID ya product data nikalna ho, ya app ka koi sawal ho \u2014 bataiye."
        ),
        Faq(
            listOf("crash", "band ho", "hang", "freeze", "slow", "bug", "error"),
            "App crash ya hang ho to: 1) App band karke dobara kholein. 2) Phone restart karein. 3) Settings mein latest version check karein. " +
                "4) Phir bhi na chale to kya karte waqt problem aayi wo bataiye, main madad karunga."
        ),
        Faq(
            listOf("scan", "scanner", "camera"),
            "QR scan na ho to: 1) Camera permission check karein. 2) QR ko seedha aur achchi roshni mein rakhein. " +
                "3) Phone ko 15-30 cm door rakhein. 4) Gallery se QR ki photo bhi scan kar sakte hain. Kam contrast ya bahut chhota QR scan nahi hota."
        ),
        Faq(
            listOf("bulk", "2000", "500 qr", "ek saath"),
            "Bulk QR mein ek baar mein 2,000 tak entries ban sakti hain. Har line ek QR hoti hai. " +
                "Bulk screen mein CSV/TXT import, ZIP ya PDF export bhi hai."
        ),
        Faq(
            listOf("container", "container id", "container ids"),
            "Generate Container mein container IDs ki photo ya text daalein. Sirf asli container IDs uthti hain; naam, date aur bin location (Z-16-A-15) ignore hote hain. " +
                "Do line mein toti ID apne aap ek line mein judti hai."
        ),
        Faq(
            listOf("zip", "pdf", "export", "save", "download"),
            "Export ke liye Bulk ya Generate Container mein 'Save ZIP' ya 'Save PDF' dabayein. Save karne ki jagah phone ka file picker puchta hai. " +
                "Share ke liye 'Share ZIP' use karein."
        ),
        Faq(
            listOf("login", "sign in", "google", "account", "sync"),
            "Sign in Settings ya Profile se hota hai. Guest mode mein bhi QR banana aur scan karna chalta hai. " +
                "Sirf theme, accent aur style account se sync hote hain; font, text size aur background image sirf is phone par rehte hain."
        ),
        Faq(
            listOf("font", "text size", "background", "theme", "dark", "light"),
            "Home > Settings > Customize Themes mein font, text size (85-130%), accent, dark/light aur background image badal sakte hain."
        ),
        Faq(
            listOf("notification", "bell", "alert"),
            "Bell icon se Notification Center khulta hai. Settings (gear) mein vibration, lock-screen privacy aur categories control hoti hain. " +
                "Phone ki system settings mein Switz ki notifications band na hon, ye bhi check karein."
        ),
        Faq(
            listOf("update", "version", "new release"),
            "Naya update aane par app notification deta hai. Latest APK GitHub Releases se milti hai."
        ),
        Faq(
            listOf("history", "delete", "backup", "restore", "import"),
            "History mein purane QR milte hain. Import/Export screen se backup bana sakte hain aur restore kar sakte hain."
        ),
        Faq(
            listOf("privacy", "upload", "safe", "secure", "private", "internet"),
            "Photo ka OCR, barcode aur ye assistant phone par hi chalte hain. Photo kahin upload nahi hoti."
        )
    )

    /** Best matching troubleshooting answer, or null when nothing fits well. */
    fun faqAnswer(question: String): String? {
        val q = question.lowercase()
        val scored = faqs.map { faq ->
            faq to faq.keywords.count { k ->
                val tail = if (k.length >= 5) "[a-z]*" else "(?![a-z])"
                Regex("(?<![a-z0-9])" + Regex.escape(k) + tail).containsMatchIn(q)
            }
        }
        val best = scored.maxByOrNull { it.second } ?: return null
        return if (best.second >= 1 && q.length <= 160) best.first.answer else null
    }

    val capabilities: String = """
        Main Switz ka assistant hoon. Main ye kar sakta hoon:
        - Text, link ya Wi-Fi jaisi cheez ka QR banana ("qr banao for https://...").
        - Bahut saari IDs ya lines ka bulk QR banana (Bulk screen mein preview milta hai).
        - Photo mein se container IDs nikalna ("is photo se container IDs nikalo").
        - Product ki photo se barcode, SKU, price/MRP, weight, expiry, batch batana.
        - Photo mein koi text ya cheez dhundhna ("photo mein Maggi dhundho").
        - App ke issues aur sawalon ka jawab dena.
    """.trimIndent()

    val systemPrompt: String = """
        You are Switz Assistant, a helpful assistant inside the Switz Android app (QR code generator, scanner,
        bulk QR maker, container ID QR tool and product finder). Answer in the same language the user writes in
        (Hindi, Hinglish or English). Be short, practical and accurate. If you are not sure, say so instead of guessing.
        Never invent product data: use only the facts given to you. Switz works offline and never uploads photos.
    """.trimIndent()
}
