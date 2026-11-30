package org.halolibre.app

import org.halolibre.core.tr
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import org.halolibre.core.Lang
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.halolibre.app.health.HealthExport
import org.halolibre.app.health.HealthStatus
import org.halolibre.app.ride.GuideMode
import org.halolibre.app.ui.AppScreen
import org.halolibre.app.ui.FileKind
import org.halolibre.app.ui.HaloTheme
import java.io.File

/** L'activité ne s'occupe que de ce qu'Android lui réserve : autorisations, fichiers et liens. */
class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels()

    private var afterPermissions: (() -> Unit)? = null
    private var needed = emptyList<String>()
    private var refusal = ""
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val action = afterPermissions
        afterPermissions = null
        if (needed.all(::granted)) action?.invoke() else model.messages.tryEmit(refusal)
        model.refreshAccess()
    }

    private var afterHealth: (() -> Unit)? = null
    private val health = registerForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        val action = afterHealth
        afterHealth = null
        model.refreshAccess()
        lifecycleScope.launch {
            if (runCatching { model.graph.health.canWrite() }.getOrDefault(false)) action?.invoke()
            else model.messages.tryEmit(tr("Autorisation non accordée. Vous pouvez la donner dans les réglages de Santé Connect.", "Permission not granted. You can grant it in Health Connect settings."))
        }
    }

    private var pendingFile: ExportFile? = null
    private var afterSave: (() -> Unit)? = null
    private val saveFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val file = pendingFile
        val action = afterSave
        pendingFile = null
        afterSave = null
        if (uri != null && file != null) lifecycleScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { contentResolver.openOutputStream(uri)!!.use { it.write(file.content.toByteArray()) } }
            }.onSuccess { model.messages.tryEmit(tr("Fichier enregistré : ${file.name}", "File saved: ${file.name}")); action?.invoke() }
                .onFailure { model.messages.tryEmit(tr("Enregistrement impossible. Choisissez un autre dossier.", "Could not save. Choose another folder.")) }
        }
    }

    private val openGpx = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.importGpx(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // La langue peut avoir changé (téléphone ou réglage de l'application) : l'écran est alors recréé.
        Lang.use(resources.configuration.locales[0].language)
        // Le service GPS ne peut être lancé que lorsque l'application est à l'écran.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) { model.readyGuide.collect { it?.let(model::begin) } }
        }
        enableEdgeToEdge()
        setContent {
            HaloTheme {
                AppScreen(
                    model,
                    Platform(
                        search = { withBluetooth { model.graph.halo.search() } },
                        reconnect = { withBluetooth { model.graph.halo.reconnect() } },
                        start = { withRide { model.graph.ride.start() } },
                        guide = ::guide,
                        locate = { withLocation { model.locate() } },
                        allowLocation = { withLocation { model.retryRoute() } },
                        importGpx = { openGpx.launch(arrayOf("*/*")) },
                        exportRoute = { model.routeFile()?.let { save(it) } },
                        shareRide = ::shareRide,
                        strava = ::strava,
                        sendHealth = { id -> withHealth { model.sendHealth(id) } },
                        health = ::manageHealth,
                        phoneAlerts = ::phoneAlerts,
                        privacy = { startActivity(Intent(this, PrivacyActivity::class.java)) },
                        fixMap = { browse("https://www.openstreetmap.org/fixthemap") },
                    ),
                )
            }
        }
        // Reconnexion silencieuse au dernier appareil, si l'autorisation est déjà donnée.
        if (savedInstanceState == null && bluetoothPermissions().all(::granted)) model.graph.halo.reconnect()
    }

    override fun onResume() {
        super.onResume()
        model.refreshAccess()
    }

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun ask(required: List<String>, optional: List<String>, ifRefused: String, action: () -> Unit) {
        val missing = (required + optional).filterNot(::granted)
        if (missing.isEmpty()) { action(); return }
        needed = required
        refusal = ifRefused
        afterPermissions = action
        permissions.launch(missing.toTypedArray())
    }

    private fun bluetoothPermissions() =
        if (Build.VERSION.SDK_INT >= 31) listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else listOf(Manifest.permission.ACCESS_FINE_LOCATION)

    private fun withBluetooth(action: () -> Unit) = ask(
        bluetoothPermissions(), emptyList(),
        tr("Sans l'autorisation « Appareils à proximité », le SmartHalo reste introuvable. Accordez-la dans les réglages Android.", "Without the “Nearby devices” permission, the SmartHalo cannot be found. Grant it in Android settings."),
        action,
    )

    private val locationPermissions = listOf(Manifest.permission.ACCESS_FINE_LOCATION)

    private fun withLocation(action: () -> Unit) = ask(
        locationPermissions, listOf(Manifest.permission.ACCESS_COARSE_LOCATION),
        tr("La position précise est nécessaire. Accordez-la dans les réglages Android.", "Precise location is required. Grant it in Android settings."), action,
    )

    /** La notification de sortie est souhaitable mais n'empêche pas de rouler. */
    private fun withRide(action: () -> Unit) = ask(
        locationPermissions,
        listOf(Manifest.permission.ACCESS_COARSE_LOCATION) +
            if (Build.VERSION.SDK_INT >= 33) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList(),
        tr("Une sortie a besoin de la position précise. Accordez-la dans les réglages Android.", "A ride needs precise location. Grant it in Android settings."), action,
    )

    private fun guide(mode: GuideMode) = withRide { model.startGuidance(mode) }

    // ---- Fichiers ----

    private fun save(file: ExportFile, then: (() -> Unit)? = null) {
        pendingFile = file
        afterSave = then
        saveFile.launch(file.name)
    }

    private fun shareRide(id: Long, kind: FileKind) {
        lifecycleScope.launch {
            val file = model.rideFile(id, kind)
            val target = withContext(Dispatchers.IO) {
                File(cacheDir, "exports").apply { mkdirs() }.resolve(file.name).apply { writeText(file.content) }
            }
            val uri = FileProvider.getUriForFile(this@MainActivity, "$packageName.fichiers", target)
            val send = Intent(Intent.ACTION_SEND).setType(file.type).putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = android.content.ClipData.newRawUri(file.name, uri)
            startActivity(Intent.createChooser(send, tr("Partager la sortie", "Share ride")))
        }
    }

    private fun strava(id: Long) {
        lifecycleScope.launch { save(model.rideFile(id, FileKind.GPX)) { browse("https://www.strava.com/upload/select") } }
    }

    // ---- Santé Connect, notifications, liens ----

    private fun browse(address: String) = launchSafely(Intent(Intent.ACTION_VIEW, Uri.parse(address)))

    private fun launchSafely(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            model.messages.tryEmit(tr("Aucune application ne peut ouvrir cette page.", "No app can open this page."))
        }
    }

    private fun installHealth() = launchSafely(
        Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.apps.healthdata")),
    )

    private fun withHealth(action: () -> Unit) {
        if (model.graph.health.status() == HealthStatus.NEEDS_INSTALL) { installHealth(); return }
        lifecycleScope.launch {
            val allowed = runCatching { model.graph.health.granted() }.getOrDefault(emptySet())
            // Si la séance est autorisée, on envoie ce qui est permis sans redemander le reste à chaque fois.
            if (runCatching { model.graph.health.canWrite() }.getOrDefault(false) && allowed.isNotEmpty()) action()
            else { afterHealth = action; health.launch(HealthExport.PERMISSIONS) }
        }
    }

    private fun manageHealth() {
        when {
            model.graph.health.status() == HealthStatus.NEEDS_INSTALL -> installHealth()
            model.healthAllowed -> launchSafely(HealthConnectClient.getHealthConnectManageDataIntent(this))
            else -> { afterHealth = {}; health.launch(HealthExport.PERMISSIONS) }
        }
    }

    private fun phoneAlerts(on: Boolean) {
        model.graph.settings.update { it.copy(phoneAlerts = on) }
        if (on && !model.alertsAllowed) launchSafely(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }
}
