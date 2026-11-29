package com.choomhub.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

/** Ticking which collections a snap is kept in. */
class KeepRulesTest {

    private val snap = SnapInfo("s", false, null, Instant.EPOCH, 4, 3, null, listOf("mine", "theirs"), addedByMe = setOf("mine"))

    @Test
    fun tickingCollectionsOnlyTakesItOutOfYourOwn() {
        // Unticking both: only yours goes; ticking a new one adds it.
        assertEquals(listOf("new") to listOf("mine"), SnapRules.keptChange(snap, setOf("new")))
        assertEquals(listOf("theirs", "new"), SnapRules.keptAfter(snap, setOf("new")))
        // Nothing ticked, but theirs stays: never deleted for good from your side.
        assertEquals(listOf("theirs"), SnapRules.keptAfter(snap, emptySet()))
        assertEquals(false, SnapRules.deletesForGood(snap, emptySet<String>(), recent = emptyList()))
    }

    @Test
    fun unTickingTheLastOneDeletesItUnlessItsTheNewest() {
        val alone = snap.copy(collections = listOf("mine"))
        val newer = SnapInfo("n", false, null, Instant.EPOCH.plusSeconds(60), 4, 3, null, emptyList())
        assertEquals(true, SnapRules.deletesForGood(alone, emptySet<String>(), recent = listOf(newer, alone)))
        assertEquals(false, SnapRules.deletesForGood(alone, emptySet<String>(), recent = listOf(alone)))
        assertEquals(false, SnapRules.deletesForGood(alone, setOf("mine"), recent = listOf(newer, alone)))
    }
}
