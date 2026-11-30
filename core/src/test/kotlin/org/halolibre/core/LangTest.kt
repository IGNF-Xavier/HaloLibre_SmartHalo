package org.halolibre.core

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class LangTest {
    @AfterTest fun francais() = Lang.use("fr")

    @Test fun `le francais seulement pour un telephone en francais`() {
        Lang.use("fr")
        assertEquals("Tournez à droite", Route.turnLabel(90))
        assertEquals("Montrer la batterie", TapAction.BATTERY.title)
        assertEquals("Aérien et routes", MapStyle.IGN_ORTHO.title)
        Lang.use("de")
        assertEquals("Turn right", Route.turnLabel(90))
        assertEquals("Show the battery", TapAction.BATTERY.title)
        assertEquals("Aerial and roads", MapStyle.IGN_ORTHO.title)
    }

    @Test fun `la recherche mondiale demande les resultats dans la langue`() {
        Lang.use("fr")
        val french = Online.searchUrl("Bruxelles")
        Lang.use("en")
        val english = Online.searchUrl("Bruxelles")
        assertNotEquals(french, english)
        assertEquals(french.replace("accept-language=fr", "accept-language=en"), english)
    }
}
