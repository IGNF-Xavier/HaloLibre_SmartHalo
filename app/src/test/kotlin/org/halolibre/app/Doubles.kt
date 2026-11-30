package org.halolibre.app

import kotlinx.coroutines.flow.MutableStateFlow
import org.halolibre.app.ride.CueOutput
import org.halolibre.core.Buzz

/** Voix et vibreur remplacés : on note ce qui aurait été dit et senti. */
class SilentCues : CueOutput {
    override val voiceMissing = MutableStateFlow(false)
    val spoken = mutableListOf<String>()
    val buzzed = mutableListOf<Buzz>()
    var silenced = 0
    override fun prepare() = Unit
    override fun speak(text: String) { spoken += text }
    override fun vibrate(buzz: Buzz) { buzzed += buzz }
    override fun silence() { silenced++ }
}
