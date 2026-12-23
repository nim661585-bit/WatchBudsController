package com.huawei.budscontroller.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateRulesTest {
    @Test
    fun versionComparisonUsesIntegerCode() {
        assertTrue(UpdateRules.isNewer(7, 6))
        assertFalse(UpdateRules.isNewer(6, 6))
        assertFalse(UpdateRules.isNewer(5, 6))
    }

    @Test
    fun sha256RequiresExactly64HexCharacters() {
        assertTrue(UpdateRules.isValidSha256("a".repeat(64)))
        assertTrue(UpdateRules.isValidSha256("A1".repeat(32)))
        assertFalse(UpdateRules.isValidSha256("a".repeat(63)))
        assertFalse(UpdateRules.isValidSha256("g".repeat(64)))
    }

    @Test
    fun downloadUrlMustUseHttpsAndExpectedHost() {
        assertTrue(UpdateRules.isTrustedDownloadUrl("https://${UpdateRules.DOWNLOAD_HOST}/app.apk"))
        assertFalse(UpdateRules.isTrustedDownloadUrl("http://${UpdateRules.DOWNLOAD_HOST}/app.apk"))
        assertFalse(UpdateRules.isTrustedDownloadUrl("https://example.com/app.apk"))
        assertFalse(UpdateRules.isTrustedDownloadUrl("not a url"))
    }

    @Test
    fun lanzouUrlMustUseHttpsAndOfficialDomain() {
        assertTrue(UpdateRules.isTrustedLanzouUrl("https://www.lanzou.com/i1234567"))
        assertTrue(UpdateRules.isTrustedLanzouUrl("https://wws.lanzoux.com/i1234567"))
        assertTrue(UpdateRules.isTrustedLanzouUrl("http://wwbka.iyiy7.com/i1234567"))
        assertFalse(UpdateRules.isTrustedLanzouUrl("http://www.lanzou.com/i1234567"))
        assertFalse(UpdateRules.isTrustedLanzouUrl("http://iyiy7.com.example.com/i1234567"))
        assertFalse(UpdateRules.isTrustedLanzouUrl("https://lanzou.com.example.com/i1234567"))
        assertFalse(UpdateRules.isTrustedLanzouUrl("https://example.com/i1234567"))
    }

    @Test
    fun manifestUrlPointsToGitHubPagesSite() {
        assertEquals(
            "https://${UpdateRules.DOWNLOAD_HOST}${UpdateRules.DOWNLOAD_BASE_PATH}/update.json",
            UpdateRules.MANIFEST_URL
        )
        assertTrue(
            UpdateRules.isTrustedDownloadUrl(
                "https://${UpdateRules.DOWNLOAD_HOST}${UpdateRules.DOWNLOAD_BASE_PATH}/huawei-buds-controller-v5.2.0.apk"
            )
        )
    }

    @Test
    fun officialSiteUrlPointsToGitHubPagesSite() {
        assertEquals(
            "https://${UpdateRules.DOWNLOAD_HOST}${UpdateRules.DOWNLOAD_BASE_PATH}/",
            UpdateRules.OFFICIAL_SITE_URL
        )
    }

    @Test
    fun progressIsBoundedAndHandlesUnknownSize() {
        assertEquals(0, UpdateRules.progressPercent(0, 100))
        assertEquals(45, UpdateRules.progressPercent(45, 100))
        assertEquals(100, UpdateRules.progressPercent(120, 100))
        assertEquals(0, UpdateRules.progressPercent(45, 0))
    }
}
