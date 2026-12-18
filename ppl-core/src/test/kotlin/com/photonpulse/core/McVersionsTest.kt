package com.photonpulse.core

import com.photonpulse.core.version.McVersions
import com.photonpulse.core.version.McVersions.Entry
import com.photonpulse.core.version.McVersions.Kind
import org.junit.Assert.*
import org.junit.Test

class McVersionsTest {
    private val all = listOf(
        Entry("26.4", Kind.RELEASE, "2026-12-01T00:00:00+00:00"),
        Entry("26.5-snapshot-1", Kind.SNAPSHOT, "2026-12-10T00:00:00+00:00"),
        Entry("1.21.8", Kind.RELEASE, "2025-07-17T00:00:00+00:00"),
        Entry("1.20.1", Kind.RELEASE, "2023-06-12T00:00:00+00:00"),
        Entry("1.8.9", Kind.RELEASE, "2015-12-09T00:00:00+00:00"),
        Entry("b1.7.3", Kind.OLD, "2011-07-08T00:00:00+00:00"),
        Entry("rd-132211", Kind.OLD, "2009-05-13T00:00:00+00:00"),
        Entry("1.8.9", Kind.RELEASE, "2015-12-09T00:00:00+00:00"),
    )

    @Test fun mojangTypes() {
        assertEquals(Kind.RELEASE, McVersions.kindOf("release"))
        assertEquals(Kind.OLD, McVersions.kindOf("old_alpha"))
        assertEquals(Kind.OLD, McVersions.kindOf("old_beta"))
        assertEquals(Kind.OLD, McVersions.kindOf("OldBeta"))
        assertEquals(Kind.SNAPSHOT, McVersions.kindOf("snapshot"))
        assertEquals(Kind.SNAPSHOT, McVersions.kindOf("april_fools"))
    }

    @Test fun everyReleaseIsListedNewestFirstByDefault() {
        val r = McVersions.filter(all, setOf(Kind.RELEASE))
        assertEquals(listOf("26.4", "1.21.8", "1.20.1", "1.8.9"), r.map { it.id })
    }

    @Test fun oldestFirstIncludesAlphaAndBeta() {
        val r = McVersions.filter(all, setOf(Kind.RELEASE, Kind.OLD), oldestFirst = true)
        assertEquals(listOf("rd-132211", "b1.7.3", "1.8.9", "1.20.1", "1.21.8", "26.4"), r.map { it.id })
    }

    @Test fun searchAndSnapshots() {
        assertEquals(listOf("26.5-snapshot-1"), McVersions.filter(all, Kind.values().toSet(), "snap").map { it.id })
        assertEquals(listOf("1.8.9"), McVersions.filter(all, setOf(Kind.RELEASE), " 1.8.9 ").map { it.id })
        assertEquals(listOf("1.21.8", "1.8.9"), McVersions.filter(all, setOf(Kind.RELEASE), "1.8").map { it.id })
    }

    @Test fun engineOnFabricVersions() {
        assertTrue(all.first { it.id == "1.21.8" }.engine)
        assertTrue(all.first { it.id == "26.4" }.engine)
        assertTrue(all.first { it.id == "1.20.1" }.engine)  // motor 7.2: HybridEngine Lite
        assertFalse(all.first { it.id == "1.8.9" }.engine)  // Android'de Legacy Fabric yok
        assertFalse(all.first { it.id == "b1.7.3" }.engine)
    }

    @Test fun fabricGuess() {
        assertTrue(McVersions.fabricLikely("1.14", Kind.RELEASE))
        assertTrue(McVersions.fabricLikely("1.20.1", Kind.RELEASE))
        assertFalse(McVersions.fabricLikely("1.12.2", Kind.RELEASE))
        assertFalse(McVersions.fabricLikely("b1.7.3", Kind.OLD))
        assertTrue(McVersions.compare("26.4", "1.21.11") > 0)
        assertTrue(McVersions.compare("1.21.11", "1.21.8") > 0)
    }
}
