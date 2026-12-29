package com.example

import com.example.ui.settings.AboutLegalText
import org.junit.Assert.assertTrue
import org.junit.Test

class AboutLegalTest {
    @Test
    fun policyAndDisclaimerCoverTheKeyPoints() {
        val policy = AboutLegalText.privacyPolicy.joinToString(" ") { it.title + " " + it.paragraphs.joinToString(" ") }
        assertTrue(policy.contains("never uploaded"))
        assertTrue(policy.contains("off by default"))
        assertTrue(policy.contains("Google"))
        val disclaimer = AboutLegalText.disclaimer.joinToString(" ")
        assertTrue(disclaimer.contains("not affiliated"))
        assertTrue(disclaimer.contains("not legal advice"))
    }
}
