package com.droiddeck.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NothingPhone1Test {
    @Test fun onlyThePhoneOneMatches() {
        assertTrue(NothingPhone1.matches("Spacewar", "A063"))
        assertTrue(NothingPhone1.matches("Spacewar", "Phone (1)"))
        assertTrue(NothingPhone1.matches("other", "A063"))
        assertFalse(NothingPhone1.matches("Pong", "A065"))
        assertFalse(NothingPhone1.matches(null, null))
    }

    @Test fun gamesGoToTheA78Cores() {
        val speeds = mapOf(0 to 1.8, 1 to 1.8, 2 to 1.8, 3 to 1.8, 4 to 2.4, 5 to 2.4, 6 to 2.4, 7 to 2.52)
        assertEquals(setOf(4, 5, 6, 7), NothingPhone1.fastCores(speeds))
        assertEquals(emptySet<Int>(), NothingPhone1.fastCores(speeds.mapValues { null }))
        assertEquals(emptySet<Int>(), NothingPhone1.fastCores(speeds.mapValues { 2.4 }))
    }

    @Test fun thePlayersOwnFrameLimitWins() {
        val none = GameEnvironment.Config()
        assertEquals("30", NothingPhone1.withGameDefaults(none, true).games["482400"]?.get("DXVK_FRAME_RATE"))
        assertEquals(none, NothingPhone1.withGameDefaults(none, false))
        val own = GameEnvironment.Config(games = mapOf("482400" to mapOf("DXVK_FRAME_RATE" to "60")))
        assertEquals("60", NothingPhone1.withGameDefaults(own, true).games["482400"]?.get("DXVK_FRAME_RATE"))
    }
}
