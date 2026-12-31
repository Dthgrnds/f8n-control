package io.github.f8ncontrol

import android.app.Application
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.f8ncontrol.core.*
import kotlinx.coroutines.*
import java.io.File

class Controller(app: Application) : AndroidViewModel(app), BleLink.Listener, SurfaceMapper.Host {
    enum class Link { IDLE, CONNECTING, CONNECTED, DEMO }
    class Found(val device: BluetoothDevice, val name: String)

    var link by mutableStateOf(Link.IDLE); private set
    override var state by mutableStateOf(RecorderState()); private set
    var capabilities by mutableStateOf(Capabilities()); private set
    val found = mutableStateListOf<Found>()
    var scanning by mutableStateOf(false); private set
    var message by mutableStateOf<String?>(null)
    var mixerName by mutableStateOf<String?>(null); private set
    var bank by mutableStateOf(SurfaceMapper.Bank.TRACKS); private set
    var knobs by mutableStateOf(SurfaceMapper.Knobs.PAN); private set

    private val settings = app.getSharedPreferences("settings", Application.MODE_PRIVATE)
    var night by mutableStateOf(settings.getBoolean("night", false)); private set

    fun switchNight() {
        night = !night
        settings.edit().putBoolean("night", night).apply()
    }

    private val ble = BleLink(app, this)
    private val surface = SurfaceMapper(this)
    private val mixer = UsbMixer(app, { onLog("MIDI", it) }, { mixerName = it; if (it != null) surface.reset() }) {
        surface.onEvent(it)
        bank = surface.bank; knobs = surface.knobs
    }
    private var simulator: Simulator? = null
    private var job: Job? = null

    private data class LocalEdit(val value: Int, val until: Long)
    private val edits = HashMap<Pair<Param, Int>, LocalEdit>()

    private val log = ArrayDeque<String>()
    private var meterPackets = 0

    init { mixer.start() }

    // --- Connection ---

    fun scan() {
        found.clear()
        message = null
        if (!ble.bluetoothOn) { message = "Turn on Bluetooth to find the recorder."; return }
        scanning = true
        ble.startScan()
        job?.cancel()
        job = viewModelScope.launch { delay(20_000); stopScan() }
    }

    private fun stopScan() { scanning = false; ble.stopScan() }

    fun connect(f: Found) {
        job?.cancel()
        scanning = false
        message = null
        state = RecorderState()
        capabilities = Capabilities()
        edits.clear()
        link = Link.CONNECTING
        onLog("INFO", "Connecting to ${f.name}")
        ble.connect(f.device)
    }

    fun startDemo() {
        job?.cancel()
        stopScan()
        val sim = Simulator().also { simulator = it }
        state = sim.state
        capabilities = Capabilities(arm = true, solo = true, transport = true)
        link = Link.DEMO
        message = null
        surface.reset()
        job = viewModelScope.launch { while (true) { delay(100); sim.step(); publish(sim.state) } }
    }

    fun disconnect() {
        job?.cancel()
        if (link == Link.DEMO) { simulator = null; onClosed(null) } else ble.disconnect()
    }

    override fun onFound(device: BluetoothDevice, name: String) {
        if (found.none { it.device.address == device.address }) found += Found(device, name)
    }

    override fun onScanFailed(message: String) { scanning = false; this.message = message }

    override fun onHandshakeSent() {
        job?.cancel()
        job = viewModelScope.launch {
            withTimeoutOrNull(15_000) { while (!state.synced) delay(50) }
            if (state.synced) { link = Link.CONNECTED; capabilities = Capabilities(arm = true); surface.reset() }
            else {
                message = "Connected, but the recorder did not send its mixer settings. Try again, and export the log if it keeps happening."
                ble.disconnect()
            }
        }
    }

    override fun onClosed(error: String?) {
        job?.cancel()
        onLog("INFO", "Closed: ${error ?: "by user"}")
        link = Link.IDLE
        if (error != null) message = error
        state = RecorderState()
        capabilities = Capabilities()
        surface.reset()
    }

    override fun onFrame(frame: Frame) { noteTestReply(frame); publish(state.reduce(frame)) }

    /** Shows new recorder state, but lets a control being moved here win over late echoes. */
    private fun publish(next: RecorderState) {
        val now = SystemClock.uptimeMillis()
        edits.values.removeAll { it.until < now }
        state = edits.entries.fold(next) { s, (key, edit) -> s.with(key.first, key.second, edit.value) }
        surface.refresh()
    }

    // --- Controls, used by both the screen and the mixer ---

    override fun set(param: Param, channel: Int, value: Int) {
        // Never write before the recorder's own value is known.
        if (link != Link.CONNECTED && link != Link.DEMO) return
        val v = value.coerceIn(0, param.max)
        if (state.value(param, channel).let { it == null || it == v }) return
        simulator?.set(param, channel, v) ?: ble.set(param, channel, v)
        edits[param to channel] = LocalEdit(v, SystemClock.uptimeMillis() + 300)
        state = state.with(param, channel, v)
        surface.refresh()
    }

    private fun simulate(supported: Boolean, action: Simulator.() -> Unit) {
        val sim = simulator
        if (supported && sim != null) { sim.action(); publish(sim.state) }
        else if (link == Link.CONNECTED) message = "Solo and transport are not available over Bluetooth yet."
    }

    override fun toggleArm(track: Int) {
        if (link != Link.CONNECTED) return simulate(capabilities.arm) { toggleArm(track) }
        // Until every key code is confirmed, never press one during a take.
        if (state.transport != Transport.STOP) message = "Stop the recorder before arming or disarming tracks."
        else ble.key(ZoomProtocol.armKey(track)) // the light follows the recorder's reply
    }

    // --- Button test: finds key codes. Only sends what the user taps. ---

    var testResult by mutableStateOf(""); private set
    private var testUntil = 0L

    fun testKey(code: Int) {
        if (link != Link.CONNECTED) return
        testResult = "Sent %02X. F8n answered:".format(code)
        testUntil = SystemClock.uptimeMillis() + 1500
        onLog("TEST", "key %02X".format(code))
        ble.key(code)
    }

    private fun noteTestReply(f: Frame) {
        // Skip what arrives all the time: ACK, meters, counter, timecode, power, remaining time.
        if (SystemClock.uptimeMillis() > testUntil || f.command in intArrayOf(0x80, 0x83, 0x86, 0x87, 0x88, 0x89)) return
        testResult += "\n$f"
    }

    override fun toggleSolo(track: Int) = simulate(capabilities.solo) { toggleSolo(track) }
    override fun press(key: Key) = simulate(capabilities.transport) { press(key) }
    override fun sendMidi(message: ByteArray) = mixer.send(message)

    fun toggleBank() {
        surface.selectBank(if (bank == SurfaceMapper.Bank.TRACKS) SurfaceMapper.Bank.OUTPUTS else SurfaceMapper.Bank.TRACKS)
        bank = surface.bank
    }

    fun toggleKnobs() {
        surface.selectKnobs(if (knobs == SurfaceMapper.Knobs.PAN) SurfaceMapper.Knobs.TRIM else SurfaceMapper.Knobs.PAN)
        knobs = surface.knobs
    }

    fun findMixer() { message = mixer.search() }

    // --- Log ---

    override fun onLog(direction: String, text: String) {
        // Meters arrive constantly; keep a sample so they do not push everything else out.
        if (direction == "RX" && text.startsWith("83") && meterPackets++ % 20 != 0) return
        if (log.size >= 20_000) log.removeFirst()
        log += "%.3f %s %s".format(java.util.Locale.ROOT, SystemClock.elapsedRealtime() / 1000.0, direction, text)
    }

    fun shareLog(): Intent {
        val app = getApplication<Application>()
        val file = File(app.cacheDir, "logs").apply { mkdirs() }.resolve("f8n-bluetooth-log.txt")
        file.writeText("FieldFader 0.2.1, Android ${android.os.Build.VERSION.RELEASE}, ${android.os.Build.MODEL}\n" + log.joinToString("\n"))
        val uri = FileProvider.getUriForFile(app, "io.github.f8ncontrol.files", file)
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = android.content.ClipData.newRawUri(null, uri)
        return Intent.createChooser(send, "Share Bluetooth log")
    }

    override fun onCleared() { ble.stopScan(); ble.disconnect(); mixer.stop() }
}
