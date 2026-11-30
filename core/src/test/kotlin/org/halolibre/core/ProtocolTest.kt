package org.halolibre.core

import kotlinx.coroutines.runBlocking
import kotlin.test.*

class ProtocolTest {
    private fun rig(timeout: Long = 1000): Pair<HaloClient, FakeHalo> {
        val fake = FakeHalo()
        val client = HaloClient(fake, timeout)
        fake.client = client
        return client to fake
    }

    @Test fun handshakeAuthAndState() = runBlocking {
        val (c, _) = rig()
        c.handshake()
        assertTrue(c.authenticate(ByteArray(0)))
        assertEquals(Versions("1.7.6.0", "1.0.1.0", 1), c.versions())
        val s = c.state()
        assertEquals(77, s.battery)
        assertEquals(270, s.compass)
        assertEquals(21, s.temperature)
    }

    @Test fun commandsRefusedBeforeAuth() = runBlocking<Unit> {
        val (c, f) = rig()
        f.activePassword = ByteArray(32) { 1 }
        c.handshake()
        assertFailsWith<HaloException> { c.call(Commands.logo()) }
        assertFalse(c.authenticate(ByteArray(0)))
    }

    @Test fun setThenForgetThenResetPassword() = runBlocking {
        val (c, f) = rig()
        c.handshake()
        c.authenticate(ByteArray(0))
        val pw = HaloCrypto.passwordBytes("une phrase de passe")
        assertEquals(32, pw.size)
        c.setPassword(pw)
        f.reboot()
        c.reset(); c.handshake()
        assertFalse(c.authenticate(ByteArray(0)))
        c.resetPassword()
        assertEquals(0, f.storedPassword.size)
        f.reboot()
        c.reset(); c.handshake()
        assertTrue(c.authenticate(ByteArray(0)))
    }

    @Test fun hexKeyFromWebPageIsUsedAsIs() {
        val key = "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff"
        assertEquals(key, HaloCrypto.passwordBytes(key).toHex())
    }

    @Test fun longMessageSpansSeveralChunks() = runBlocking {
        val (c, f) = rig()
        c.handshake(); c.authenticate(ByteArray(0))
        val notes = List(16) { Note(440 + it, 100) }
        c.call(Commands.playSound(20, notes))
        assertContentEquals(Commands.playSound(20, notes), f.received.last())
    }

    @Test fun silenceTimesOut() = runBlocking<Unit> {
        val (c, f) = rig(150)
        f.silent = true
        assertFailsWith<HaloException> { c.handshake() }
    }

    @Test fun eventsAreDecoded() = runBlocking {
        val (c, f) = rig()
        val got = mutableListOf<HaloEvent>()
        c.onEvent = { got += it }
        c.handshake()
        f.emit(byteArrayOf(0, 5, 3))
        f.emit(byteArrayOf(4, 55, 20, 1))
        assertEquals(listOf(HaloEvent.Touch(listOf(true, false, true)), HaloEvent.Battery(55, 20, true)), got)
    }

    /** Longueurs attendues par le micrologiciel (ui.c, alarm.c, device.c). */
    @Test fun commandLengthsMatchFirmware() {
        assertEquals(2 + 5, Commands.navShow(Hsl.GREEN, Heading.FRONT).size)
        assertEquals(2 + 15, Commands.notification(Hsl.RED, Hsl.BLUE, 1, 2, 3, 4, 5).size)
        assertEquals(2 + 10, Commands.progress(Hsl.RED, Hsl.BLUE, 1000, 50).size)
        assertEquals(2 + 6, Commands.navAngle(Hsl.BLUE, -90, 10).size)
        assertEquals(2 + 9, Commands.navAngle(Hsl.BLUE, -90, 10, 90).size)
        assertEquals(2 + 5, Commands.compass(Hsl.BLUE, 300).size)
        assertEquals(2 + 8, Commands.alarmConfig(ByteArray(4), listOf(true, false, true, false, true), AlarmMode.MANUAL, false).size)
        assertEquals("04040506".length / 2, 4)
    }
}
