package org.halolibre.core

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GesturesTest {
    @Test fun rythmeLuDepuisUnEvenement() {
        // Message du SmartHalo : [0, code, nombre], le bit i vaut 1 si l'appui i est long.
        val event = HaloEvent.parse(byteArrayOf(0, 0b101, 3)) as HaloEvent.Touch
        assertEquals("LSL", Gestures.key(event.taps))
        assertEquals(event.taps, Gestures.taps("LSL"))
    }

    @Test fun leDoubleAppuiResteAuSmartHaloTantQuIlCommandeLeFeu() {
        assertFalse(Gestures.takesOverLight(Gestures.DEFAULT))
        assertEquals(TapAction.NONE, Gestures.resolve(Gestures.DEFAULT, "SS"))
        val changed = Gestures.assign(Gestures.DEFAULT, "SS", TapAction.CLOCK)
        assertTrue(Gestures.takesOverLight(changed))
        assertEquals(TapAction.CLOCK, Gestures.resolve(changed, "SS"))
        // Désactivé : l'application garde la main et ne fait rien.
        assertTrue(Gestures.takesOverLight(Gestures.assign(Gestures.DEFAULT, "SS", TapAction.NONE)))
        // Un autre rythme réglé sur le feu est exécuté par l'application.
        assertEquals(TapAction.LIGHT, Gestures.resolve(Gestures.assign(Gestures.DEFAULT, "LL", TapAction.LIGHT), "LL"))
    }

    @Test fun rythmesReserves() {
        val code = listOf(false, true, false, false, true)
        assertNotNull(Gestures.reserved("SLSSL", code))
        assertNull(Gestures.reserved("SLSSL", null))
        assertNotNull(Gestures.reserved("LLLSSSS", null))
        assertNotNull(Gestures.reserved("", null))
        assertNotNull(Gestures.reserved("SSSSSSSSS", null))
        assertNull(Gestures.reserved("LS", code))
    }

    @Test fun enregistrement() {
        val map = Gestures.assign(Gestures.assign(Gestures.DEFAULT, "LS", TapAction.END_RIDE), "SS", TapAction.NONE)
        assertEquals(map, Gestures.decode(Gestures.encode(map)))
        assertEquals(Gestures.DEFAULT, Gestures.decode(null))
        assertEquals(mapOf("L" to TapAction.BATTERY), Gestures.decode("L=BATTERY,X=CLOCK,S=INCONNU,LLLSSSS=CLOCK"))
        assertFalse("LS" in Gestures.assign(map, "LS", TapAction.NONE))
    }

    @Test fun commandeDeRepriseDuDoubleAppui() {
        assertContentEquals(byteArrayOf(1, 30, 1), Commands.tapLightTakeover(true))
        assertContentEquals(byteArrayOf(1, 30, 0), Commands.tapLightTakeover(false))
    }
}
