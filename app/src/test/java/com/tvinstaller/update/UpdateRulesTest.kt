package com.tvinstaller.update

import com.tvinstaller.update.model.UpdateInfo
import com.tvinstaller.update.model.pickLatestUpdate
import com.tvinstaller.update.model.parseVersionCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 版本判据是整件事最容易写反的地方，用单测钉死公式、后缀剥离、脏数据与跨端优先级。 */
class UpdateRulesTest {

    @Test
    fun formulaMatchesGradle() {
        assertEquals(104, parseVersionCode("0.1.4"))
        assertEquals(10203, parseVersionCode("v1.2.3"))
        assertEquals(10000, parseVersionCode("1.0.0"))
        // 两段版本号：minor/patch 缺省为 0
        assertEquals(10200, parseVersionCode("1.2"))
    }

    @Test
    fun stripsPreReleaseAndBuildSuffix() {
        assertEquals(104, parseVersionCode("v0.1.4-beta"))
        assertEquals(104, parseVersionCode("0.1.4+build.7"))
        assertEquals(104, parseVersionCode("V0.1.4"))
    }

    @Test
    fun rejectsDirtyTags() {
        assertNull(parseVersionCode(""))
        assertNull(parseVersionCode("   "))
        assertNull(parseVersionCode("abc"))
        assertNull(parseVersionCode("v"))
        assertNull(parseVersionCode("1.2.3.4"))
        assertNull(parseVersionCode("10000.0.0"))
        assertNull(parseVersionCode("1.99999.0"))
        assertNull(parseVersionCode("1.x.0"))
    }

    @Test
    fun picksHighestVersionAboveCurrent() {
        val candidates = listOf(
            UpdateInfo("0.1.3", 103, "u1", "gitee"),
            UpdateInfo("0.1.5", 105, "u2", "github"),
        )
        val picked = pickLatestUpdate(candidates, currentCode = 104)
        assertEquals(105, picked?.versionCode)
        assertEquals("github", picked?.source)
    }

    @Test
    fun returnsNullWhenNoNewerVersion() {
        val candidates = listOf(
            UpdateInfo("0.1.4", 104, "u", "gitee"),
            UpdateInfo("0.1.3", 103, "u2", "gitee"),
        )
        assertNull(pickLatestUpdate(candidates, currentCode = 104))
    }

    @Test
    fun giteeWinsOnSameVersion() {
        val candidates = listOf(
            UpdateInfo("0.1.5", 105, "github-url", "github"),
            UpdateInfo("0.1.5", 105, "gitee-url", "gitee"),
        )
        val picked = pickLatestUpdate(candidates, currentCode = 104)
        assertEquals("gitee", picked?.source)
        assertEquals("gitee-url", picked?.downloadUrl)
    }

    @Test
    fun emptyCandidatesReturnsNull() {
        assertNull(pickLatestUpdate(emptyList(), currentCode = 104))
    }
}
