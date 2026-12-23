package com.switz.admin

import com.switz.admin.domain.ApiErrors
import com.switz.admin.domain.PushKind
import com.switz.admin.domain.ReleaseParser
import com.switz.admin.domain.ReleaseStatus
import com.switz.admin.domain.RequestBodies
import com.switz.admin.domain.ValidPush
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiJsonTest {
    @Test
    fun pushBodyWithUrl() {
        val o = JSONObject(RequestBodies.push(ValidPush("T", "B", PushKind.TIP, "https://github.com/magicface-sys/x")))
        assertEquals("T", o.getString("title"))
        assertEquals("B", o.getString("body"))
        assertEquals("TIP", o.getString("kind"))
        assertEquals("https://github.com/magicface-sys/x", o.getString("url"))
    }

    @Test
    fun pushBodyOmitsNullUrl() {
        val o = JSONObject(RequestBodies.push(ValidPush("T", "B", PushKind.UPDATE, null)))
        assertFalse(o.has("url"))
    }

    @Test
    fun publishBody() {
        assertEquals(123456789012L, JSONObject(RequestBodies.publish(123456789012L)).getLong("releaseId"))
    }

    @Test
    fun parseReleases() {
        val json = """
            {"ok":true,"releases":[
              {"id":1,"tag":"v2.5.0","name":"Big","draft":true,"prerelease":false,"htmlUrl":"https://x","publishedAt":null,"assetCount":2},
              {"id":2,"tag":"v2.4.2","name":null,"draft":false,"prerelease":true,"htmlUrl":"https://y","publishedAt":"2026-01-01T00:00:00Z","assetCount":0},
              {"id":3,"tag":"v2.4.1","name":"Old","draft":false,"prerelease":false,"htmlUrl":"https://z","publishedAt":"2025-01-01T00:00:00Z","assetCount":1},
              {"tag":"no-id"}
            ]}
        """.trimIndent()
        val list = ReleaseParser.parseReleases(json)!!
        assertEquals(3, list.size)
        assertEquals(ReleaseStatus.DRAFT, list[0].status)
        assertTrue(list[0].canPublish)
        assertNull(list[0].publishedAt)
        assertEquals(2, list[0].assetCount)
        assertEquals(ReleaseStatus.PRERELEASE, list[1].status)
        assertEquals("", list[1].name)
        assertFalse(list[1].canPublish)
        assertEquals(ReleaseStatus.LIVE, list[2].status)
        assertEquals("2025-01-01T00:00:00Z", list[2].publishedAt)
    }

    @Test
    fun parseReleasesMalformed() {
        assertNull(ReleaseParser.parseReleases("not json"))
        assertNull(ReleaseParser.parseReleases("{\"ok\":true}"))
        assertEquals(0, ReleaseParser.parseReleases("{\"releases\":[]}")!!.size)
    }

    @Test
    fun parseMessageId() {
        assertEquals("abc", ReleaseParser.parseMessageId("{\"ok\":true,\"messageId\":\"abc\"}"))
        assertNull(ReleaseParser.parseMessageId("{\"ok\":true}"))
        assertNull(ReleaseParser.parseMessageId("garbage"))
    }

    @Test
    fun errorMapping() {
        assertEquals("Session expired, sign in again", ApiErrors.message(401, "{\"ok\":false,\"error\":\"unauthorized\"}"))
        assertEquals("Not allowed", ApiErrors.message(403, "{\"ok\":false,\"error\":\"forbidden\"}"))
        assertEquals("This release is already published", ApiErrors.message(400, "{\"ok\":false,\"error\":\"already_published\"}"))
        assertEquals("Invalid title", ApiErrors.message(400, "{\"ok\":false,\"error\":\"invalid_title\"}"))
        assertEquals("Request too large", ApiErrors.message(413, ""))
        assertEquals("Request rejected (HTTP 400)", ApiErrors.message(400, "<html>"))
        assertTrue(ApiErrors.message(502, "{}").contains("Upstream"))
        assertEquals("Server error (HTTP 500)", ApiErrors.message(500, ""))
    }

    @Test
    fun failureBodyDetection() {
        assertTrue(ApiErrors.reportsFailure("{\"ok\":false}"))
        assertFalse(ApiErrors.reportsFailure("{\"ok\":true}"))
        assertFalse(ApiErrors.reportsFailure("not json"))
        assertNotNull(ApiErrors.errorCode("{\"error\":\"x\"}"))
        assertNull(ApiErrors.errorCode("{}"))
    }
}
