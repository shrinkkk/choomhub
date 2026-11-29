package com.choomhub.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NameRulesTest {

    @Test
    fun `names are trimmed and inner spaces collapsed`() {
        assertEquals(NameRules.Result.Valid("Little Crow"), NameRules.validate("   Little    Crow  "))
    }

    @Test
    fun `blank and overly long names are rejected`() {
        assertEquals(NameRules.Result.Empty, NameRules.validate("   "))
        assertEquals(NameRules.Result.TooLong, NameRules.validate("x".repeat(NameRules.MAX_LENGTH + 1)))
        assertEquals(NameRules.Result.Valid("x".repeat(NameRules.MAX_LENGTH)), NameRules.validate("x".repeat(NameRules.MAX_LENGTH)))
    }

    @Test
    fun `only invalid results carry a message`() {
        assertNull(NameRules.messageFor(NameRules.Result.Valid("Wren")))
        assertEquals("Give them a name first.", NameRules.messageFor(NameRules.Result.Empty))
    }

    @Test
    fun `onboarding is needed until the partner has a name and you have a role`() {
        assert(CoupleNames(partnerName = null, myName = "Rook", myRole = PointsRole.GoodBoy).needsOnboarding)
        assert(CoupleNames(partnerName = "Wren", myName = null).needsOnboarding)
        assert(!CoupleNames(partnerName = "Wren", myName = null, myRole = PointsRole.GoodBoy).needsOnboarding)
    }

    @Test
    fun ourSpaceIsChoomHubUntilItsNamed() {
        assertEquals("ChoomHub", SpaceNameRules.shown(null))
        assertEquals("ChoomHub", SpaceNameRules.shown("   "))
        assertEquals("The Den", SpaceNameRules.shown(" The   Den "))
        assertEquals("The Den", SpaceNameRules.clean("  The   Den "))
        // Empty, or the default itself, isn't kept: it's just the default again.
        assertEquals(null, SpaceNameRules.clean("   "))
        assertEquals(null, SpaceNameRules.clean("ChoomHub"))
        assertEquals(20, SpaceNameRules.clean("x".repeat(30))!!.length)
    }
}
