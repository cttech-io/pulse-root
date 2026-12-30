package com.kei.pulse.data

import com.kei.pulse.model.PerformanceProfile
import com.kei.pulse.model.ProfileSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** One saved setup this build can't read must cost only itself, and must survive every later write. */
class ProfileStorageToleranceTest {
    private val good = """{"id":"a","name":"Good","maxFrequencies":{"0":1000000}}"""
    private val nameless = """{"id":"b","maxFrequencies":{"0":1000000}}"""
    private val added = PerformanceProfile("c", "New", mapOf(0 to 2_000_000), ProfileSource.USER, order = 1)

    @Test fun `one unreadable setup does not lose the others`() {
        assertEquals(listOf("a"), ProfileStorageCodec.parseProfiles("[$good,$nameless]").map { it.id })
    }

    @Test fun `saving another setup keeps the unreadable one`() {
        val read = ProfileStorageCodec.decodeProfiles("[$good,$nameless]")
        val written = ProfileStorageCodec.encodeProfiles(read.profiles + added, read.kept)
        assertTrue(written, written.contains(nameless))
        assertEquals(listOf("a", "c"), ProfileStorageCodec.parseProfiles(written).map { it.id })
    }

    @Test fun `a replaced or deleted setup does not come back`() {
        val kept = ProfileStorageCodec.decodeProfiles("[$nameless]").kept
        assertFalse(ProfileStorageCodec.encodeProfiles(listOf(added.copy(id = "b")), kept).contains(nameless))
        assertEquals("[]", ProfileStorageCodec.encodeProfiles(emptyList(), kept, replacedIds = setOf("b")))
    }

    @Test fun `text that is not a list at all is reported, not read as empty`() {
        assertEquals("{oops", ProfileStorageCodec.decodeProfiles("{oops").unreadable)
        assertEquals(null, ProfileStorageCodec.decodeProfiles("[]").unreadable)
        assertEquals(null, ProfileStorageCodec.decodeProfiles(null).unreadable)
    }
}
