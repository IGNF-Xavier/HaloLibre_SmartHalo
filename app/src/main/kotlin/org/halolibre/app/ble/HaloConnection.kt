package org.halolibre.app.ble

import org.halolibre.core.tr
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import org.halolibre.app.data.SecretStore
import org.halolibre.app.data.SettingsStore
import org.halolibre.core.DeviceState
import org.halolibre.core.Gatt
import org.halolibre.core.HaloClient
import org.halolibre.core.HaloCrypto
import org.halolibre.core.HaloEvent
import org.halolibre.core.HaloException
import org.halolibre.core.HaloLink
import java.util.UUID

data class Found(val address: String, val name: String, val rssi: Int)
data class DeviceInfo(val serial: String, val firmware: String)

sealed interface LinkState {
    data class Off(val problem: String? = null) : LinkState
    data class Searching(val found: List<Found> = emptyList()) : LinkState
    data class Connecting(val step: String) : LinkState
    data class NeedPassword(val rejected: Boolean) : LinkState
    data class Ready(val info: DeviceInfo) : LinkState
}

/** Les autorisations Bluetooth sont demandées par l'interface avant tout appel. */
@SuppressLint("MissingPermission")
class HaloConnection(
    private val context: Context,
    private val settings: SettingsStore,
    private val secrets: SecretStore,
    private val scope: CoroutineScope,
) : HaloLink {
    private val adapter get() = (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter

    private val _state = MutableStateFlow<LinkState>(LinkState.Off())
    val state: StateFlow<LinkState> = _state
    private val _device = MutableStateFlow<DeviceState?>(null)
    val device: StateFlow<DeviceState?> = _device
    private val _events = MutableSharedFlow<HaloEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<HaloEvent> = _events

    val client = HaloClient(this).also { it.onEvent = { e -> _events.tryEmit(e) } }
    val ready get() = _state.value is LinkState.Ready

    private var gatt: BluetoothGatt? = null
    private var characteristics = emptyMap<String, BluetoothGattCharacteristic>()
    private val operationLock = Mutex()
    @Volatile private var operation: CompletableDeferred<Int>? = null
    private var setupJob: Job? = null
    private var retryJob: Job? = null
    private var wanted = false
    private var attempts = 0

    // ---- Recherche ----

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val name = result.scanRecord?.deviceName ?: result.device.name
            val advertised = result.scanRecord?.serviceUuids?.any { it.uuid.toString() == Gatt.ADVERTISED } == true
            if (!advertised && name?.startsWith("smarthalo", ignoreCase = true) != true) return
            val found = Found(result.device.address, name ?: "smarthalo", result.rssi)
            _state.update { s ->
                if (s !is LinkState.Searching) s
                else LinkState.Searching((s.found.filter { it.address != found.address } + found).sortedByDescending { it.rssi })
            }
        }

        override fun onScanFailed(errorCode: Int) {
            _state.value = LinkState.Off(tr("La recherche Bluetooth a échoué (code $errorCode). Coupez puis réactivez le Bluetooth.", "Bluetooth scan failed (code $errorCode). Turn Bluetooth off and on again."))
        }
    }

    fun search() {
        val scanner = adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner
        if (scanner == null) { _state.value = LinkState.Off(tr("Activez le Bluetooth du téléphone.", "Turn on Bluetooth on your phone.")); return }
        disconnect()
        _state.value = LinkState.Searching()
        scanner.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), scanCallback)
        setupJob = scope.launch {
            delay(25_000)
            stopSearch()
            val s = _state.value
            if (s is LinkState.Searching && s.found.isEmpty()) _state.value = LinkState.Off(
                tr("Aucun SmartHalo trouvé. Touchez l'appareil pour le réveiller et fermez les autres applications qui s'y connectent.", "No SmartHalo found. Tap the device to wake it up and close other apps connected to it."),
            )
        }
    }

    private fun stopSearch() = runCatching { adapter?.bluetoothLeScanner?.stopScan(scanCallback) }

    // ---- Connexion ----

    fun connect(address: String) {
        stopSearch()
        setupJob?.cancel()
        retryJob?.cancel()
        wanted = true
        attempts = 0
        settings.update { it.copy(deviceAddress = address) }
        open(address, automatic = false)
    }

    /** Reconnexion au dernier appareil connu, sans nouvelle recherche. */
    fun reconnect() {
        if (_state.value !is LinkState.Off) return
        val address = settings.value.deviceAddress ?: return
        if (adapter?.isEnabled != true) return
        connect(address)
    }

    private fun open(address: String, automatic: Boolean) {
        closeGatt()
        val target = adapter?.getRemoteDevice(address) ?: return
        _state.value = LinkState.Connecting(if (automatic) tr("En attente du SmartHalo", "Waiting for the SmartHalo") else tr("Connexion", "Connecting"))
        gatt = target.connectGatt(context, automatic, callback, BluetoothDevice.TRANSPORT_LE)
        if (!automatic) setupJob = scope.launch {
            delay(25_000)
            if (_state.value is LinkState.Connecting) fail(tr("Connexion impossible. Rapprochez le téléphone et touchez le SmartHalo.", "Could not connect. Bring the phone closer and tap the SmartHalo."))
        }
    }

    fun disconnect() {
        wanted = false
        stopSearch()
        setupJob?.cancel()
        retryJob?.cancel()
        closeGatt()
        _state.value = LinkState.Off()
    }

    private fun closeGatt() {
        client.reset()
        operation?.completeExceptionally(HaloException(tr("déconnecté", "disconnected")))
        gatt?.run { disconnect(); close() }
        gatt = null
        characteristics = emptyMap()
        _device.value = null
    }

    private fun fail(problem: String) {
        wanted = false
        closeGatt()
        _state.value = LinkState.Off(problem)
    }

    private fun lost() {
        val address = settings.value.deviceAddress
        val wasWaitingForPassword = _state.value is LinkState.NeedPassword
        setupJob?.cancel()
        closeGatt()
        // L'appareil coupe la liaison après 60 s sans identification.
        if (wasWaitingForPassword) { wanted = false; _state.value = LinkState.Off(tr("Délai dépassé avant la saisie du mot de passe. Reconnectez-vous.", "Timed out before the password was entered. Reconnect.")); return }
        if (!wanted || address == null || attempts >= 3) {
            _state.value = LinkState.Off(if (wanted) tr("Liaison perdue avec le SmartHalo.", "Connection to the SmartHalo lost.") else null)
            wanted = false
            return
        }
        attempts++
        _state.value = LinkState.Connecting(tr("Reconnexion", "Reconnecting"))
        retryJob = scope.launch {
            delay(1500L * attempts)
            // Après deux essais directs, Android attend lui-même le retour de l'appareil.
            open(address, automatic = attempts >= 3)
        }
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            scope.launch {
                if (g !== gatt) return@launch
                if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                    setupJob?.cancel()
                    delay(300)
                    if (!g.discoverServices()) fail(tr("Lecture des services impossible.", "Could not read the services."))
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) lost()
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            scope.launch { if (g === gatt) setUp(g) }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            operation?.complete(status)
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            operation?.complete(status)
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            client.onNotification(characteristic.uuid.toString(), value)
        }

        @Deprecated("Android 12 et antérieurs")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < 33) client.onNotification(characteristic.uuid.toString(), characteristic.value.copyOf())
        }
    }

    private suspend fun gattOperation(start: () -> Boolean) = operationLock.withLock {
        val done = CompletableDeferred<Int>()
        operation = done
        try {
            if (!start()) throw HaloException(tr("opération Bluetooth refusée", "Bluetooth operation refused"))
            if (withTimeout(5000) { done.await() } != BluetoothGatt.GATT_SUCCESS) throw HaloException(tr("erreur Bluetooth", "Bluetooth error"))
        } finally {
            operation = null
        }
    }

    @Suppress("DEPRECATION")
    override suspend fun write(characteristic: String, value: ByteArray) {
        val g = gatt ?: throw HaloException(tr("non connecté", "not connected"))
        val c = characteristics[characteristic] ?: throw HaloException(tr("caractéristique absente", "missing characteristic"))
        gattOperation {
            if (Build.VERSION.SDK_INT >= 33) {
                g.writeCharacteristic(c, value, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothStatusCodes.SUCCESS
            } else {
                c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                c.value = value
                g.writeCharacteristic(c)
            }
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun subscribe(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
        g.setCharacteristicNotification(c, true)
        val d = c.getDescriptor(CLIENT_CONFIG) ?: return
        gattOperation {
            if (Build.VERSION.SDK_INT >= 33) {
                g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothStatusCodes.SUCCESS
            } else {
                d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                g.writeDescriptor(d)
            }
        }
    }

    private suspend fun setUp(g: BluetoothGatt) {
        try {
            val service = g.getService(UUID.fromString(Gatt.SERVICE))
                ?: return fail(tr("Cet appareil n'est pas un SmartHalo 1.", "This device is not a SmartHalo 1."))
            characteristics = service.characteristics.associateBy { it.uuid.toString() }
            val replies = Gatt.PAYLOAD + Gatt.CTRL
            if (!characteristics.keys.containsAll(replies)) return fail(tr("Cet appareil n'est pas un SmartHalo 1.", "This device is not a SmartHalo 1."))
            _state.value = LinkState.Connecting(tr("Préparation", "Preparing"))
            for (id in replies) subscribe(g, characteristics.getValue(id))
            // Les messages spontanés (appuis, batterie) sont utiles mais pas indispensables.
            for (id in Gatt.UP_PAYLOAD + Gatt.UP_CTRL) characteristics[id]?.let { runCatching { subscribe(g, it) } }
            _state.value = LinkState.Connecting(tr("Chiffrement", "Securing the link"))
            client.handshake()
            val saved = secrets.get(SecretStore.PASSWORD)
            if ((saved != null && client.authenticate(saved)) || client.authenticate(ByteArray(0))) becomeReady()
            else _state.value = LinkState.NeedPassword(rejected = saved != null)
        } catch (e: Exception) {
            if (g === gatt) fail(tr("Connexion interrompue : ${e.message}", "Connection interrupted: ${e.message}"))
        }
    }

    private suspend fun becomeReady() {
        val versions = client.versions()
        val serial = runCatching { client.serial() }.getOrDefault(tr("inconnu", "unknown"))
        _device.value = runCatching { client.state() }.getOrNull()
        attempts = 0
        _state.value = LinkState.Ready(DeviceInfo(serial, versions.firmware))
    }

    /** [text] : phrase de passe, ou clé de 64 caractères créée par la page web. */
    fun submitPassword(text: String) {
        scope.launch {
            try {
                val bytes = HaloCrypto.passwordBytes(text)
                if (client.authenticate(bytes)) {
                    secrets.put(SecretStore.PASSWORD, bytes)
                    becomeReady()
                } else _state.value = LinkState.NeedPassword(rejected = true)
            } catch (e: Exception) {
                fail(tr("Identification impossible : ${e.message}", "Authentication failed: ${e.message}"))
            }
        }
    }

    /** Réinitialisation d'un mot de passe oublié, possible sans le connaître. */
    suspend fun resetForgottenPassword() {
        client.resetPassword()
        secrets.put(SecretStore.PASSWORD, null)
    }

    suspend fun refreshState() {
        if (ready) runCatching { client.state() }.onSuccess { _device.value = it }
    }

    /** Envoi d'affichage : une erreur est sans gravité, le message suivant la remplacera. */
    suspend fun show(message: ByteArray): Boolean = ready && runCatching { client.call(message) }.isSuccess

    private companion object {
        val CLIENT_CONFIG: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
