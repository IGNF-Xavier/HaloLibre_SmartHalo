package org.halolibre.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import org.halolibre.app.ui.HaloTheme
import org.halolibre.app.ui.PrivacyScreen

/** Affichée aussi par Santé Connect quand on demande à quoi servent les autorisations. */
class PrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { HaloTheme { PrivacyScreen(onClose = ::finish) } }
    }
}
