package com.example.domain.website

/**
 * Built-in catalog of all 21 professional BigBee Picker Website Studio categories.
 * Every template produces an editable, multi-section, mobile-responsive WebsiteProject.
 */
object WebsiteTemplateCatalog {

    val allCategories: List<WebsiteCategory> = WebsiteCategory.entries

    fun createFromTemplate(
        category: WebsiteCategory,
        customName: String = "",
        isGuestDraft: Boolean = true
    ): WebsiteProject {
        val siteName = customName.trim().ifBlank { defaultNameFor(category) }
        val slug = WebsiteProject.sanitizeSlug(siteName)
        val theme = WebsiteTheme(
            primaryHex = category.defaultPrimaryHex,
            accentHex = category.defaultAccentHex,
            backgroundHex = "#F8FAFC",
            surfaceHex = "#FFFFFF",
            textHex = "#0F172A",
            fontPairing = when (category) {
                WebsiteCategory.BLOG, WebsiteCategory.NEWS, WebsiteCategory.RESTAURANT -> FontPairing.EDITORIAL_SERIF
                WebsiteCategory.DOCUMENTATION, WebsiteCategory.AGENCY -> FontPairing.TECH_GEOMETRIC
                WebsiteCategory.PHOTOGRAPHY, WebsiteCategory.PORTFOLIO, WebsiteCategory.RESUME -> FontPairing.CLEAN_MINIMAL
                else -> FontPairing.MODERN_SANS
            }
        )

        val homeSections = buildSectionsForCategory(category, siteName)
        val aboutPage = WebsitePage(
            slug = "about",
            title = "About",
            sections = listOf(
                WebsiteSection(
                    type = SectionType.HERO,
                    heading = "About $siteName",
                    subheading = category.tagline,
                    body = "Built with BigBee Picker Website Studio for fast mobile loading, clean readability, and instant QR sharing.",
                    ctaLabel = "Back to Home",
                    ctaUrl = "index.html"
                ),
                WebsiteSection(
                    type = SectionType.CONTACT_FORM,
                    heading = "Send an Enquiry",
                    subheading = "Have a question or request? Reach out directly.",
                    ctaLabel = "Submit Enquiry"
                )
            )
        )

        val seo = SeoMetadata(
            metaTitle = "$siteName — ${category.displayName}",
            metaDescription = "${siteName}: ${category.tagline}. Mobile-friendly website powered by BigBee Picker.",
            keywords = listOf(siteName, category.displayName, "BigBee Picker", "Mobile Website")
        )

        return WebsiteProject(
            name = siteName,
            slug = slug,
            category = category,
            theme = theme,
            seo = seo,
            pages = listOf(
                WebsitePage(slug = "index", title = "Home", sections = homeSections),
                aboutPage
            ),
            isGuestDraft = isGuestDraft
        )
    }

    private fun defaultNameFor(category: WebsiteCategory): String = when (category) {
        WebsiteCategory.BUSINESS -> "Apex Business Solutions"
        WebsiteCategory.PORTFOLIO -> "Aarav Design Studio"
        WebsiteCategory.PERSONAL -> "My Personal Hub"
        WebsiteCategory.ECOMMERCE -> "Nova Apparel Store"
        WebsiteCategory.PRODUCT_CATALOG -> "Prime Product Catalog"
        WebsiteCategory.RESTAURANT -> "Saffron Spice Bistro"
        WebsiteCategory.SCHOOL_COLLEGE -> "Horizon Public Academy"
        WebsiteCategory.EDUCATIONAL -> "BrightPath Learning"
        WebsiteCategory.BLOG -> "The Modern Journal"
        WebsiteCategory.NEWS -> "Metro Daily Pulse"
        WebsiteCategory.LANDING_PAGE -> "LaunchPad Pro"
        WebsiteCategory.EVENT -> "Summit 2026 Live"
        WebsiteCategory.PHOTOGRAPHY -> "Lumina Lens Studio"
        WebsiteCategory.AGENCY -> "NorthStar Digital"
        WebsiteCategory.REAL_ESTATE -> "Crestline Properties"
        WebsiteCategory.RESUME -> "Professional Resume"
        WebsiteCategory.DOCUMENTATION -> "Product Docs Hub"
        WebsiteCategory.COMMUNITY -> "Creators Guild"
        WebsiteCategory.TRAVEL -> "Wanderlust Escapes"
        WebsiteCategory.DIGITAL_VISITING_CARD -> "Smart Digital Card"
        WebsiteCategory.CUSTOM -> "My Custom Website"
    }

    private fun buildSectionsForCategory(category: WebsiteCategory, siteName: String): List<WebsiteSection> {
        val hero = WebsiteSection(
            type = SectionType.HERO,
            heading = heroHeadline(category, siteName),
            subheading = category.tagline,
            body = heroBody(category, siteName),
            ctaLabel = primaryCtaLabel(category),
            ctaUrl = "#contact"
        )

        val middleSections: List<WebsiteSection> = when (category) {
            WebsiteCategory.ECOMMERCE, WebsiteCategory.PRODUCT_CATALOG, WebsiteCategory.RESTAURANT -> listOf(
                WebsiteSection(
                    type = SectionType.PRODUCTS,
                    heading = if (category == WebsiteCategory.RESTAURANT) "Signature Dishes" else "Featured Collection",
                    subheading = "Browse items and tap to send an instant WhatsApp or web enquiry.",
                    items = listOf(
                        SectionItem(
                            title = if (category == WebsiteCategory.RESTAURANT) "Chef's Royal Thali" else "Signature Essential",
                            subtitle = "Crafted with premium quality and fast doorstep support.",
                            priceOrMeta = if (category == WebsiteCategory.RESTAURANT) "₹499" else "₹1,499"
                        ),
                        SectionItem(
                            title = if (category == WebsiteCategory.RESTAURANT) "Smoky Tandoori Platter" else "Pro Edition Pack",
                            subtitle = "Customer favorite with verified ratings and instant availability.",
                            priceOrMeta = if (category == WebsiteCategory.RESTAURANT) "₹649" else "₹2,799"
                        ),
                        SectionItem(
                            title = if (category == WebsiteCategory.RESTAURANT) "Artisan Cold Brew" else "Deluxe Bundle",
                            subtitle = "Best value choice designed for everyday reliability.",
                            priceOrMeta = if (category == WebsiteCategory.RESTAURANT) "₹249" else "₹3,999"
                        )
                    )
                ),
                WebsiteSection(
                    type = SectionType.WHATSAPP_CTA,
                    heading = "Order or Enquire on WhatsApp",
                    subheading = "Get instant replies, bulk quotes, and order updates.",
                    ctaLabel = "Chat on WhatsApp",
                    whatsappNumber = "+919876543210"
                )
            )

            WebsiteCategory.PHOTOGRAPHY, WebsiteCategory.PORTFOLIO, WebsiteCategory.TRAVEL -> listOf(
                WebsiteSection(
                    type = SectionType.GALLERY,
                    heading = "Curated Highlights",
                    subheading = "Selected works and visual stories optimized for crisp viewing.",
                    items = listOf(
                        SectionItem(title = "Golden Hour Series", subtitle = "Editorial composition & natural light", priceOrMeta = "Featured"),
                        SectionItem(title = "Minimal Architecture", subtitle = "Clean lines and balanced geometry", priceOrMeta = "2026"),
                        SectionItem(title = "Signature Collection", subtitle = "Client commission highlight", priceOrMeta = "Showcase")
                    )
                ),
                WebsiteSection(
                    type = SectionType.TESTIMONIALS,
                    heading = "Client Praise",
                    items = listOf(
                        SectionItem(title = "Priya Sharma", subtitle = "\"Exceeded every expectation with stunning attention to detail.\"", priceOrMeta = "★★★★★"),
                        SectionItem(title = "Rohan Verma", subtitle = "\"Fast turnaround, super responsive, and genuinely memorable work.\"", priceOrMeta = "★★★★★")
                    )
                )
            )

            WebsiteCategory.BLOG, WebsiteCategory.NEWS, WebsiteCategory.DOCUMENTATION -> listOf(
                WebsiteSection(
                    type = SectionType.BLOG_POSTS,
                    heading = if (category == WebsiteCategory.DOCUMENTATION) "Core Guides" else "Latest Stories",
                    subheading = "Clear, structured reading designed for desktop and mobile.",
                    items = listOf(
                        SectionItem(title = "Getting Started in 5 Minutes", subtitle = "Step-by-step overview of essentials, shortcuts, and best practices.", priceOrMeta = "5 min read"),
                        SectionItem(title = "Key Trends to Watch This Year", subtitle = "Practical insights, real data, and actionable takeaways.", priceOrMeta = "7 min read"),
                        SectionItem(title = "Complete Reference Guide", subtitle = "Everything you need organized in one searchable place.", priceOrMeta = "Updated Today")
                    )
                ),
                WebsiteSection(
                    type = SectionType.NEWSLETTER,
                    heading = "Stay Updated",
                    subheading = "Receive curated updates without spam.",
                    ctaLabel = "Subscribe"
                )
            )

            WebsiteCategory.DIGITAL_VISITING_CARD, WebsiteCategory.RESUME, WebsiteCategory.PERSONAL -> listOf(
                WebsiteSection(
                    type = SectionType.FEATURES,
                    heading = "Quick Highlights",
                    subheading = "Connect directly via phone, email, WhatsApp, or QR scan.",
                    items = listOf(
                        SectionItem(title = "Core Expertise", subtitle = "Strategy, product execution, and client delivery.", priceOrMeta = "8+ Years"),
                        SectionItem(title = "Direct Contact", subtitle = "Tap below to message on WhatsApp or send an email.", priceOrMeta = "Available"),
                        SectionItem(title = "Location & Hours", subtitle = "Mon–Sat • 10:00 AM – 7:00 PM IST", priceOrMeta = "India / Remote")
                    )
                ),
                WebsiteSection(
                    type = SectionType.WHATSAPP_CTA,
                    heading = "Connect Instantly",
                    subheading = "Save my contact or start a direct WhatsApp chat.",
                    ctaLabel = "Message on WhatsApp",
                    whatsappNumber = "+919876543210"
                )
            )

            else -> listOf(
                WebsiteSection(
                    type = SectionType.FEATURES,
                    heading = "Why Choose $siteName",
                    subheading = "Clear value, modern experience, and dependable results.",
                    items = listOf(
                        SectionItem(title = "Fast & Reliable", subtitle = "Engineered for speed and smooth customer journeys.", priceOrMeta = "01"),
                        SectionItem(title = "Transparent Pricing", subtitle = "Clear packages tailored for individuals and teams.", priceOrMeta = "02"),
                        SectionItem(title = "Dedicated Support", subtitle = "Direct human assistance via form or WhatsApp.", priceOrMeta = "03")
                    )
                ),
                WebsiteSection(
                    type = SectionType.FAQ,
                    heading = "Frequently Asked Questions",
                    items = listOf(
                        SectionItem(title = "How quickly can we get started?", subtitle = "Send an enquiry below and we respond within 24 hours."),
                        SectionItem(title = "Do you support custom requirements?", subtitle = "Yes, every solution can be tailored to your exact needs.")
                    )
                ),
                WebsiteSection(
                    type = SectionType.WHATSAPP_CTA,
                    heading = "Need Quick Answers?",
                    subheading = "Reach our team directly on WhatsApp.",
                    ctaLabel = "Chat on WhatsApp",
                    whatsappNumber = "+919876543210"
                )
            )
        }

        val contact = WebsiteSection(
            type = SectionType.CONTACT_FORM,
            heading = "Get in Touch",
            subheading = "Leave your details and we will follow up promptly.",
            ctaLabel = "Send Message"
        )

        val footer = WebsiteSection(
            type = SectionType.FOOTER,
            heading = siteName,
            subheading = "© 2026 $siteName. Built with BigBee Picker Website Studio.",
            body = "Privacy-first static website."
        )

        return buildList {
            add(hero)
            addAll(middleSections)
            add(contact)
            add(footer)
        }
    }

    private fun heroHeadline(category: WebsiteCategory, siteName: String): String = when (category) {
        WebsiteCategory.ECOMMERCE -> "Elevate Your Everyday Style at $siteName"
        WebsiteCategory.RESTAURANT -> "Authentic Flavors, Crafted Fresh at $siteName"
        WebsiteCategory.SCHOOL_COLLEGE -> "Shaping Tomorrow's Leaders at $siteName"
        WebsiteCategory.REAL_ESTATE -> "Discover Verified Homes with $siteName"
        WebsiteCategory.DIGITAL_VISITING_CARD -> "$siteName — Tap, Connect & Share"
        WebsiteCategory.EVENT -> "Join Us Live at $siteName"
        WebsiteCategory.RESUME -> "Hi, Welcome to $siteName"
        else -> "Welcome to $siteName"
    }

    private fun heroBody(category: WebsiteCategory, siteName: String): String =
        "$siteName delivers a fast, mobile-first experience built for ${category.displayName.lowercase()} audiences with direct enquiry and QR sharing."

    private fun primaryCtaLabel(category: WebsiteCategory): String = when (category) {
        WebsiteCategory.ECOMMERCE, WebsiteCategory.PRODUCT_CATALOG -> "Browse Products"
        WebsiteCategory.RESTAURANT -> "View Menu"
        WebsiteCategory.EVENT -> "Reserve Spot"
        WebsiteCategory.SCHOOL_COLLEGE, WebsiteCategory.EDUCATIONAL -> "Apply Now"
        WebsiteCategory.DIGITAL_VISITING_CARD -> "Connect Now"
        else -> "Get Started"
    }
}
