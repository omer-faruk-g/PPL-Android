package com.photonpulse.core

import com.photonpulse.core.version.Loaders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LoadersTest {
    @Test fun choicesPerVersion() {
        assertEquals(listOf("fabric", "forge", "neoforge"), Loaders.choices("1.21.8"))
        assertEquals(listOf("fabric", "forge", "neoforge"), Loaders.choices("26.4"))
        assertEquals(listOf("fabric", "forge"), Loaders.choices("1.16.5"))
        assertEquals(listOf("fabric", "forge"), Loaders.choices("1.12.2"))
        assertEquals(listOf("fabric"), Loaders.choices("1.8.9"))
        assertEquals(listOf("fabric"), Loaders.choices("25w14a"))
        assertEquals(listOf("fabric"), Loaders.choices("1.21-pre1"))
        assertTrue(Loaders.neoforgePossible("1.20.1"))
        assertFalse(Loaders.neoforgePossible("1.19.4"))
    }

    @Test fun normalize() {
        assertEquals("forge", Loaders.normalize("1.20.1", "forge"))
        assertEquals("fabric", Loaders.normalize("1.8.9", "forge"))
        assertEquals("fabric", Loaders.normalize("1.16.5", "neoforge"))
        assertEquals("fabric", Loaders.normalize("1.21.8", "quilt"))
    }
}
