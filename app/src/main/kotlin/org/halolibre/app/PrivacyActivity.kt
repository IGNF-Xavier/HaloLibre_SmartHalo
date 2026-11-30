package org.halolibre.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import org.halolibre.app.ui.HaloTheme
import org.halolibre.app.ui.PrivacyScreen
import org.halolibre.core.Lang

/** Affichée aussi par Santé Connect quand on demande à quoi servent les autorisations. */
class PrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Lang.use(resources.configuration.locales[0].language)
        enableEdgeToEdge()
        setContent { HaloTheme { PrivacyScreen(onClose = ::finish) } }
    }
}
