package com.huawei.budscontroller.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsCounterTest {
    @Test
    fun counterUrlsPointToPublicCounterNamespace() {
        assertEquals(
            "https://abacus.jasoncameron.dev/hit/nim661585-bit-watchbuds/app_updates",
            StatsCounter.hitUrl(StatsCounter.KEY_APP_UPDATES)
        )
        assertEquals(
            "https://abacus.jasoncameron.dev/get/nim661585-bit-watchbuds/site_visits",
            StatsCounter.getUrl(StatsCounter.KEY_SITE_VISITS)
        )
        assertEquals(
            "https://abacus.jasoncameron.dev/get/nim661585-bit-watchbuds/site_downloads",
            StatsCounter.getUrl(StatsCounter.KEY_SITE_DOWNLOADS)
        )
        assertTrue(StatsCounter.BASE_URL.startsWith("https://"))
    }

    @Test
    fun githubRepoUrlMatchesAboutDialog() {
        assertEquals(
            "https://github.com/nim661585-bit/WatchBudsController",
            UpdateRules.GITHUB_REPO_URL
        )
    }
}
