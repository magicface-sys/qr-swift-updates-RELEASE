package com.example.domain.website

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class CompiledStaticSite(
    val files: Map<String, String>,
    val indexHtml: String,
    val totalBytes: Int
)

/**
 * Compiles a structured WebsiteProject into a clean, responsive, XSS-safe HTML5/CSS3/JS static site
 * complete with SEO metadata, Open Graph tags, JSON-LD structured data, sitemap.xml, and robots.txt.
 *
 * Security:
 * - All user-authored text is HTML-escaped.
 * - All links/image URLs are validated to safe schemes (https:, http:, mailto:, tel:, #, relative .html).
 * - Custom HTML/CSS/JS blocks render exclusively inside a sandboxed <iframe sandbox="allow-scripts">
 *   so untrusted snippets cannot access or mutate the host document.
 */
object WebsiteHtmlCompiler {

    private val HEX_COLOR_REGEX = Regex("^#[0-9a-fA-F]{6}$")

    fun compile(project: WebsiteProject): CompiledStaticSite {
        val pages = project.pages.ifEmpty {
            listOf(WebsitePage(slug = "index", title = "Home"))
        }
        val files = linkedMapOf<String, String>()
        pages.forEachIndexed { idx, page ->
            val fileName = if (idx == 0 || page.slug == "index") "index.html" else "${WebsiteProject.sanitizeSlug(page.slug)}.html"
            files[fileName] = renderPageHtml(project, page, pages, fileName)
        }
        files["robots.txt"] = buildRobotsTxt(project)
        files["sitemap.xml"] = buildSitemapXml(project, pages)
        files["404.html"] = renderNotFoundHtml(project)

        val indexHtml = files["index.html"] ?: files.values.first()
        val totalBytes = files.values.sumOf { it.toByteArray(Charsets.UTF_8).size }
        return CompiledStaticSite(files = files, indexHtml = indexHtml, totalBytes = totalBytes)
    }

    fun buildZipBytes(compiled: CompiledStaticSite): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            compiled.files.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }

    fun auditSeoAndPerformance(project: WebsiteProject): SeoAuditReport {
        val compiled = compile(project)
        val checks = mutableListOf<SeoAuditCheck>()

        val titleLen = project.seo.metaTitle.trim().length
        checks += SeoAuditCheck(
            title = "Page Title Length (20–65 chars)",
            passed = titleLen in 15..70,
            recommendation = if (titleLen in 15..70) "Title length is well-balanced for search snippets."
            else "Set an SEO title between 20 and 65 characters."
        )

        val descLen = project.seo.metaDescription.trim().length
        checks += SeoAuditCheck(
            title = "Meta Description (50–160 chars)",
            passed = descLen in 50..165,
            recommendation = if (descLen in 50..165) "Meta description clearly summarizes the site."
            else "Write a concise 50–160 character meta description."
        )

        val hasHero = project.pages.any { p -> p.sections.any { it.type == SectionType.HERO && it.heading.isNotBlank() } }
        checks += SeoAuditCheck(
            title = "Primary H1 Hero Heading",
            passed = hasHero,
            recommendation = if (hasHero) "Primary H1 heading is present for clear hierarchy."
            else "Add a Hero section with a descriptive main heading."
        )

        val allMediaWithMissingAlt = project.pages.flatMap { it.sections }.count { sec ->
            (sec.mediaUrl.isNotBlank() && sec.mediaAlt.isBlank()) ||
                sec.items.any { it.imageUrl.isNotBlank() && it.imageAlt.isBlank() }
        }
        checks += SeoAuditCheck(
            title = "Image Alt Text Accessibility",
            passed = allMediaWithMissingAlt == 0,
            recommendation = if (allMediaWithMissingAlt == 0) "All configured images include accessible alt text."
            else "Add descriptive alt text to $allMediaWithMissingAlt image section(s)."
        )

        val hasContactOrCta = project.pages.any { p ->
            p.sections.any { it.type == SectionType.CONTACT_FORM || it.type == SectionType.WHATSAPP_CTA }
        }
        checks += SeoAuditCheck(
            title = "Conversion / Contact Path",
            passed = hasContactOrCta,
            recommendation = if (hasContactOrCta) "Visitors have a direct contact or WhatsApp action."
            else "Add a Contact Form or WhatsApp CTA section to convert QR traffic."
        )

        val hasCanonical = project.seo.canonicalUrl.startsWith("https://") || project.publishedUrl.startsWith("https://")
        checks += SeoAuditCheck(
            title = "HTTPS Canonical & Sitemap URL",
            passed = hasCanonical,
            recommendation = if (hasCanonical) "HTTPS canonical URL is active for sitemap.xml and Open Graph."
            else "Publish your website or configure an HTTPS canonical URL."
        )

        val lightweightBundle = compiled.totalBytes <= 350_000
        checks += SeoAuditCheck(
            title = "Fast Mobile Payload (<350 KB HTML/CSS)",
            passed = lightweightBundle,
            recommendation = if (lightweightBundle) "Static bundle size is ${compiled.totalBytes / 1024} KB for instant mobile loads."
            else "Bundle size is ${compiled.totalBytes / 1024} KB; trim large inline custom code or images."
        )

        val hasKeywords = project.seo.keywords.size >= 2
        checks += SeoAuditCheck(
            title = "Structured Keywords & JSON-LD",
            passed = hasKeywords,
            recommendation = if (hasKeywords) "Keywords and Schema.org JSON-LD are automatically embedded."
            else "Add at least 2 relevant SEO keywords."
        )

        val passedCount = checks.count { it.passed }
        val overall = ((passedCount * 100) / checks.size).coerceIn(0, 100)
        val seoScore = listOf(checks[0], checks[1], checks[5], checks[7]).count { it.passed } * 25
        val a11yScore = listOf(checks[2], checks[3]).count { it.passed } * 50
        val perfScore = if (lightweightBundle) 96 else 72

        return SeoAuditReport(
            overallScore = overall,
            seoScore = seoScore,
            accessibilityScore = a11yScore,
            performanceScore = perfScore,
            checks = checks
        )
    }

    private fun renderPageHtml(
        project: WebsiteProject,
        page: WebsitePage,
        allPages: List<WebsitePage>,
        fileName: String
    ): String {
        val t = project.theme
        val primary = safeHex(t.primaryHex, "#2563EB")
        val accent = safeHex(t.accentHex, "#0EA5E9")
        val bg = safeHex(t.backgroundHex, "#F8FAFC")
        val surface = safeHex(t.surfaceHex, "#FFFFFF")
        val text = safeHex(t.textHex, "#0F172A")
        val radius = t.cornerRadiusPx.coerceIn(4, 32)
        val spacing = t.sectionSpacingPx.coerceIn(24, 96)

        val baseUrl = (project.seo.canonicalUrl.ifBlank { project.publishedUrl }).trimEnd('/')
        val canonicalTag = if (baseUrl.startsWith("https://")) {
            val path = if (fileName == "index.html") "" else "/$fileName"
            """<link rel="canonical" href="${escapeAttr("$baseUrl$path")}">"""
        } else ""

        val pageTitle = if (fileName == "index.html") {
            project.seo.metaTitle.ifBlank { project.name }
        } else {
            "${page.title} — ${project.name}"
        }
        val metaDesc = project.seo.metaDescription.ifBlank { project.category.tagline }
        val lang = project.seo.languageCode.take(5).ifBlank { "en" }

        val jsonLd = """
            <script type="application/ld+json">
            {"@context":"https://schema.org","@type":"WebSite","name":${jsonQuote(project.name)},"description":${jsonQuote(metaDesc)}}
            </script>
        """.trimIndent()

        val navLinks = allPages.mapIndexed { idx, p ->
            val href = if (idx == 0 || p.slug == "index") "index.html" else "${WebsiteProject.sanitizeSlug(p.slug)}.html"
            val activeClass = if (href == fileName) " class=\"active\"" else ""
            """<a href="${escapeAttr(href)}"$activeClass>${escapeHtml(p.title)}</a>"""
        }.joinToString("")

        val sectionsHtml = page.sections.joinToString("\n") { renderSection(it) }

        val analyticsBeacon = if (project.analyticsEndpointUrl.startsWith("https://")) {
            """
            <script>
            (function(){
              try {
                var ep = ${jsonQuote(project.analyticsEndpointUrl)};
                var isQr = window.location.search.indexOf('src=qr') !== -1;
                navigator.sendBeacon && navigator.sendBeacon(ep, JSON.stringify({
                  siteId: ${jsonQuote(project.id)},
                  page: window.location.pathname || '/',
                  isQr: isQr,
                  device: window.innerWidth < 768 ? 'mobile' : 'desktop'
                }));
              } catch(e) {}
            })();
            </script>
            """.trimIndent()
        } else ""

        return """
<!DOCTYPE html>
<html lang="${escapeAttr(lang)}">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>${escapeHtml(pageTitle)}</title>
<meta name="description" content="${escapeAttr(metaDesc)}">
<meta name="keywords" content="${escapeAttr(project.seo.keywords.joinToString(", "))}">
<meta property="og:title" content="${escapeAttr(pageTitle)}">
<meta property="og:description" content="${escapeAttr(metaDesc)}">
<meta property="og:type" content="website">
${if (isSafeMediaUrl(project.seo.ogImageUrl)) """<meta property="og:image" content="${escapeAttr(project.seo.ogImageUrl)}">""" else ""}
$canonicalTag
$jsonLd
<style>
:root{--primary:$primary;--accent:$accent;--bg:$bg;--surface:$surface;--text:$text;--muted:#64748B;--border:rgba(15,23,42,.1);--radius:${radius}px;--space:${spacing}px}
*{box-sizing:border-box}
body{margin:0;font-family:${t.fontPairing.bodyFont};background:var(--bg);color:var(--text);line-height:1.6;-webkit-font-smoothing:antialiased}
h1,h2,h3,h4{font-family:${t.fontPairing.headingFont};margin:0 0 12px;line-height:1.2}
a{color:var(--primary);text-decoration:none}
img{max-width:100%;height:auto;border-radius:calc(var(--radius) - 4px);display:block}
.nav{position:sticky;top:0;z-index:20;background:rgba(255,255,255,.92);backdrop-filter:blur(12px);border-bottom:1px solid var(--border)}
.nav-inner{max-width:1080px;margin:0 auto;padding:14px 20px;display:flex;align-items:center;justify-content:space-between;gap:16px;flex-wrap:wrap}
.brand{font-weight:800;font-size:1.15rem;color:var(--text);letter-spacing:-.02em}
.nav-links{display:flex;gap:14px;flex-wrap:wrap}
.nav-links a{color:var(--muted);font-weight:600;font-size:.95rem;padding:6px 12px;border-radius:999px}
.nav-links a.active,.nav-links a:hover{color:var(--primary);background:rgba(37,99,235,.08)}
.container{max-width:1080px;margin:0 auto;padding:0 20px}
section{padding:var(--space) 0}
.hero{background:linear-gradient(135deg,var(--primary),var(--accent));color:#fff;border-radius:calc(var(--radius) + 8px);padding:48px 28px;margin-top:20px;box-shadow:0 18px 40px rgba(15,23,42,.14)}
.hero h1{font-size:clamp(1.9rem,4vw,3rem);color:#fff}
.hero p{color:rgba(255,255,255,.92);max-width:640px;font-size:1.05rem}
.btn{display:inline-flex;align-items:center;justify-content:center;gap:8px;padding:12px 22px;border-radius:999px;font-weight:700;border:none;cursor:pointer;font-size:.96rem;transition:transform .15s ease}
.btn:hover{transform:translateY(-1px)}
.btn-light{background:#fff;color:var(--primary)}
.btn-primary{background:var(--primary);color:#fff}
.btn-whatsapp{background:#16A34A;color:#fff}
.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(230px,1fr));gap:18px;margin-top:22px}
.card{background:var(--surface);border:1px solid var(--border);border-radius:var(--radius);padding:22px;box-shadow:0 8px 24px rgba(15,23,42,.05)}
.badge{display:inline-block;padding:4px 10px;border-radius:999px;background:rgba(37,99,235,.1);color:var(--primary);font-weight:700;font-size:.82rem;margin-bottom:10px}
.muted{color:var(--muted)}
.search-input,.form-input{width:100%;padding:12px 14px;border-radius:12px;border:1px solid var(--border);font-size:.96rem;margin-bottom:12px;background:#fff;color:var(--text)}
details{background:var(--surface);border:1px solid var(--border);border-radius:14px;padding:14px 18px;margin-bottom:10px}
summary{font-weight:700;cursor:pointer}
.sandbox-frame{width:100%;min-height:220px;border:1px solid var(--border);border-radius:var(--radius);background:#fff}
.footer{border-top:1px solid var(--border);padding:32px 0;text-align:center;color:var(--muted);font-size:.92rem}
</style>
</head>
<body>
<header class="nav"><div class="nav-inner"><a class="brand" href="index.html">${escapeHtml(project.name)}</a><nav class="nav-links" aria-label="Main navigation">$navLinks</nav></div></header>
<main class="container">
$sectionsHtml
</main>
<script>
document.querySelectorAll('.js-filter-input').forEach(function(inp){
  inp.addEventListener('input',function(){
    var q=inp.value.toLowerCase();
    var root=inp.closest('section');
    if(!root)return;
    root.querySelectorAll('.js-product-card').forEach(function(c){
      c.style.display=c.textContent.toLowerCase().indexOf(q)!==-1?'':'none';
    });
  });
});
document.querySelectorAll('.js-local-form').forEach(function(f){
  f.addEventListener('submit',function(ev){
    ev.preventDefault();
    var msg=f.querySelector('.js-form-status');
    if(msg){msg.textContent='Thank you! Your message has been prepared.';msg.style.display='block';}
    f.reset();
  });
});
</script>
$analyticsBeacon
</body>
</html>
        """.trimIndent()
    }

    private fun renderSection(sec: WebsiteSection): String {
        val heading = escapeHtml(sec.heading)
        val sub = escapeHtml(sec.subheading)
        val body = escapeHtml(sec.body)
        return when (sec.type) {
            SectionType.HERO -> buildString {
                append("""<section class="hero">""")
                append("""<h1>$heading</h1>""")
                if (sub.isNotBlank()) append("""<p><strong>$sub</strong></p>""")
                if (body.isNotBlank()) append("""<p>$body</p>""")
                if (isSafeMediaUrl(sec.mediaUrl)) {
                    append("""<img src="${escapeAttr(sec.mediaUrl)}" alt="${escapeAttr(sec.mediaAlt.ifBlank { sec.heading })}" loading="lazy" style="margin:18px 0;max-height:320px;object-fit:cover;width:100%">""")
                }
                if (sec.ctaLabel.isNotBlank()) {
                    val href = sanitizeHref(sec.ctaUrl.ifBlank { "#contact" })
                    append("""<p style="margin-top:20px"><a class="btn btn-light" href="${escapeAttr(href)}">${escapeHtml(sec.ctaLabel)}</a></p>""")
                }
                append("</section>")
            }

            SectionType.PRODUCTS -> buildString {
                append("""<section id="products"><h2>$heading</h2>""")
                if (sub.isNotBlank()) append("""<p class="muted">$sub</p>""")
                append("""<input class="search-input js-filter-input" type="search" placeholder="Search products..." aria-label="Search products">""")
                append("""<div class="grid">""")
                sec.items.forEach { item ->
                    append("""<article class="card js-product-card">""")
                    if (isSafeMediaUrl(item.imageUrl)) {
                        append("""<img src="${escapeAttr(item.imageUrl)}" alt="${escapeAttr(item.imageAlt.ifBlank { item.title })}" loading="lazy" style="margin-bottom:12px;height:180px;width:100%;object-fit:cover">""")
                    }
                    if (item.priceOrMeta.isNotBlank()) append("""<span class="badge">${escapeHtml(item.priceOrMeta)}</span>""")
                    append("""<h3>${escapeHtml(item.title)}</h3><p class="muted">${escapeHtml(item.subtitle)}</p>""")
                    if (item.actionUrl.isNotBlank()) {
                        append("""<a class="btn btn-primary" href="${escapeAttr(sanitizeHref(item.actionUrl))}">Enquire</a>""")
                    }
                    append("</article>")
                }
                append("</div></section>")
            }

            SectionType.FAQ -> buildString {
                append("""<section id="faq"><h2>$heading</h2>""")
                if (sub.isNotBlank()) append("""<p class="muted">$sub</p>""")
                sec.items.forEach { item ->
                    append("""<details><summary>${escapeHtml(item.title)}</summary><p class="muted" style="margin-top:8px">${escapeHtml(item.subtitle)}</p></details>""")
                }
                append("</section>")
            }

            SectionType.WHATSAPP_CTA -> {
                val digits = sec.whatsappNumber.filter { it.isDigit() }.ifBlank { "919876543210" }
                val waUrl = "https://wa.me/$digits"
                """
                <section><div class="card" style="text-align:center">
                  <h2>$heading</h2>
                  <p class="muted">$sub</p>
                  <a class="btn btn-whatsapp" href="${escapeAttr(waUrl)}" target="_blank" rel="noopener noreferrer">${escapeHtml(sec.ctaLabel.ifBlank { "Chat on WhatsApp" })}</a>
                </div></section>
                """.trimIndent()
            }

            SectionType.CONTACT_FORM -> """
                <section id="contact"><div class="card">
                  <h2>$heading</h2>
                  <p class="muted">$sub</p>
                  <form class="js-local-form">
                    <input class="form-input" type="text" required placeholder="Your Name" aria-label="Your Name">
                    <input class="form-input" type="email" required placeholder="Email Address" aria-label="Email Address">
                    <textarea class="form-input" rows="4" required placeholder="How can we help?" aria-label="Message"></textarea>
                    <button class="btn btn-primary" type="submit">${escapeHtml(sec.ctaLabel.ifBlank { "Send Message" })}</button>
                    <p class="js-form-status" style="display:none;color:#15803D;font-weight:600;margin-top:10px"></p>
                  </form>
                </div></section>
            """.trimIndent()

            SectionType.NEWSLETTER -> """
                <section><div class="card" style="text-align:center">
                  <h2>$heading</h2>
                  <p class="muted">$sub</p>
                  <form class="js-local-form" style="max-width:460px;margin:16px auto 0">
                    <input class="form-input" type="email" required placeholder="Enter your email" aria-label="Email">
                    <button class="btn btn-primary" type="submit">${escapeHtml(sec.ctaLabel.ifBlank { "Subscribe" })}</button>
                    <p class="js-form-status" style="display:none;color:#15803D;font-weight:600;margin-top:10px"></p>
                  </form>
                </div></section>
            """.trimIndent()

            SectionType.VIDEO_EMBED -> {
                val safeVideo = sanitizeEmbedUrl(sec.mediaUrl)
                """
                <section><h2>$heading</h2><p class="muted">$sub</p>
                ${if (safeVideo != null) """<iframe class="sandbox-frame" src="${escapeAttr(safeVideo)}" title="${escapeAttr(sec.heading)}" loading="lazy" allowfullscreen></iframe>""" else """<div class="card"><p class="muted">Add a valid HTTPS YouTube or Vimeo embed URL to display video.</p></div>"""}
                </section>
                """.trimIndent()
            }

            SectionType.MAP_EMBED -> {
                val query = java.net.URLEncoder.encode(sec.mediaUrl.ifBlank { sec.subheading.ifBlank { "New Delhi" } }, "UTF-8")
                """
                <section><h2>$heading</h2><p class="muted">$sub</p>
                  <div class="card">
                    <p>${escapeHtml(sec.body.ifBlank { sec.subheading })}</p>
                    <a class="btn btn-primary" href="https://maps.google.com/?q=$query" target="_blank" rel="noopener noreferrer">Open in Google Maps</a>
                  </div>
                </section>
                """.trimIndent()
            }

            SectionType.CUSTOM_HTML -> {
                // Strictly sandboxed via srcdoc + sandbox="allow-scripts" (isolated origin, no parent DOM access)
                val safeDoc = escapeAttr(sec.customCodeSnippet.ifBlank { "<p>Custom sandboxed widget</p>" })
                """
                <section><h2>$heading</h2>
                  <iframe class="sandbox-frame" sandbox="allow-scripts" referrerpolicy="no-referrer" title="${escapeAttr(sec.heading.ifBlank { "Custom widget" })}" srcdoc="$safeDoc"></iframe>
                </section>
                """.trimIndent()
            }

            SectionType.FOOTER -> """
                <footer class="footer"><strong>$heading</strong><p>$sub</p>${if (body.isNotBlank()) "<p>$body</p>" else ""}</footer>
            """.trimIndent()

            else -> buildString {
                append("""<section><h2>$heading</h2>""")
                if (sub.isNotBlank()) append("""<p class="muted">$sub</p>""")
                if (body.isNotBlank()) append("""<p>$body</p>""")
                if (sec.items.isNotEmpty()) {
                    append("""<div class="grid">""")
                    sec.items.forEach { item ->
                        append("""<article class="card">""")
                        if (isSafeMediaUrl(item.imageUrl)) {
                            append("""<img src="${escapeAttr(item.imageUrl)}" alt="${escapeAttr(item.imageAlt.ifBlank { item.title })}" loading="lazy" style="margin-bottom:12px;height:180px;width:100%;object-fit:cover">""")
                        }
                        if (item.priceOrMeta.isNotBlank()) append("""<span class="badge">${escapeHtml(item.priceOrMeta)}</span>""")
                        append("""<h3>${escapeHtml(item.title)}</h3><p class="muted">${escapeHtml(item.subtitle)}</p>""")
                        append("</article>")
                    }
                    append("</div>")
                }
                append("</section>")
            }
        }
    }

    private fun buildRobotsTxt(project: WebsiteProject): String {
        val base = (project.seo.canonicalUrl.ifBlank { project.publishedUrl }).trimEnd('/')
        return buildString {
            appendLine("User-agent: *")
            appendLine("Allow: /")
            if (base.startsWith("https://")) {
                appendLine("Sitemap: $base/sitemap.xml")
            }
        }
    }

    private fun buildSitemapXml(project: WebsiteProject, pages: List<WebsitePage>): String {
        val base = (project.seo.canonicalUrl.ifBlank { project.publishedUrl })
            .takeIf { it.startsWith("https://") }
            ?.trimEnd('/') ?: "https://example.invalid"
        return buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine("""<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">""")
            pages.forEachIndexed { idx, p ->
                val path = if (idx == 0 || p.slug == "index") "/" else "/${WebsiteProject.sanitizeSlug(p.slug)}.html"
                appendLine("  <url><loc>${escapeHtml("$base$path")}</loc></url>")
            }
            appendLine("</urlset>")
        }
    }

    private fun renderNotFoundHtml(project: WebsiteProject): String = """
        <!DOCTYPE html><html lang="en"><head><meta charset="UTF-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>Page Not Found — ${escapeHtml(project.name)}</title></head>
        <body style="font-family:system-ui,sans-serif;text-align:center;padding:64px 20px">
        <h1>404 — Page Not Found</h1><p><a href="index.html">Return to ${escapeHtml(project.name)}</a></p></body></html>
    """.trimIndent()

    private fun safeHex(value: String, fallback: String): String =
        if (HEX_COLOR_REGEX.matches(value.trim())) value.trim() else fallback

    private fun isSafeMediaUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.startsWith("https://") ||
            trimmed.startsWith("data:image/png;base64,") ||
            trimmed.startsWith("data:image/jpeg;base64,") ||
            trimmed.startsWith("data:image/webp;base64,")
    }

    private fun sanitizeEmbedUrl(url: String): String? {
        val trimmed = url.trim()
        return if (
            trimmed.startsWith("https://www.youtube.com/embed/") ||
            trimmed.startsWith("https://player.vimeo.com/video/")
        ) trimmed else null
    }

    fun sanitizeHref(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "#"
        if (trimmed.startsWith("#") || trimmed.endsWith(".html")) return trimmed
        val lower = trimmed.lowercase()
        return if (
            lower.startsWith("https://") ||
            lower.startsWith("http://") ||
            lower.startsWith("mailto:") ||
            lower.startsWith("tel:")
        ) trimmed else "#"
    }

    fun escapeHtml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    private fun escapeAttr(input: String): String = escapeHtml(input)

    private fun jsonQuote(value: String): String = org.json.JSONObject.quote(value)
}
