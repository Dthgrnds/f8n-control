package app.liuku

import android.app.Application
import android.content.*
import android.os.*
import androidx.core.content.FileProvider
import app.liuku.core.*
import java.io.File

/** Chooses between the simulated and the real recorder, and keeps the real connection alive. */
class Connection(private val app: Application, private val ui: UiModel) : BleWire.Events, Links {
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val wire = BleWire(app, this)
    private val driver = F8nDriver(wire, ::note)
    /** The recorder to stay connected to. */
    private var wanted: String? = null
    private var retryAt = 0L
    private var openedAt = 0L
    private var wasLive = false
    private val log = ArrayDeque<String>()
    private var streams = 0

    val known get() = prefs.getString("recorder", null)
    private fun now() = SystemClock.elapsedRealtime()

    /** Searches; joins the recorder used last as soon as it is seen. */
    override fun find() {
        if (!wire.on) { ui.setup = Setup.Problem(R.string.bluetooth_off); return }
        // Before Android 12 a search finds nothing, and says nothing, while location is off.
        if (Build.VERSION.SDK_INT in 28..30 && app.getSystemService(android.location.LocationManager::class.java)?.isLocationEnabled == false) { ui.setup = Setup.Problem(R.string.location_off); return }
        ui.use(driver)
        ui.setup = Setup.Finding(emptyList(), known != null)
        wanted = known
        wire.find()
    }

    override fun connect(address: String) {
        if ((ui.setup as? Setup.Finding)?.found?.find { it.first == address }?.let { !F8nDriver.supports(it.second) } == true) { end(); ui.setup = Setup.Problem(R.string.not_supported); return }
        wanted = address
        if (address != known) ui.otherRecorder()
        prefs.edit().putString("recorder", address).apply()
        ui.setup = Setup.Connecting
        openedAt = now(); wasLive = false
        LinkService.set(app, true)
        wire.open(address)
    }

    override fun simulate() { end(); ui.use(SimulatedDriver()); ui.setup = null }
    /** Nothing simulated may be seen here, or it could be taken for the recorder. */
    override fun leave() { end(); ui.use(driver); ui.setup = Setup.Start }
    /** The recorder's own menu is closed while an app is connected. This opens it for a while. */
    override fun letGo() { val simulated = ui.simulator != null; end(); ui.use(driver); ui.setup = Setup.Released(simulated) }
    fun denied() { ui.setup = Setup.Problem(R.string.no_permission) }

    fun end() {
        wanted = null; wasLive = false; ui.lostAt = null
        wire.stopFinding(); wire.drop(); driver.closed()
        LinkService.set(app, false)
    }

    /** Called about 20 times a second, before the screens are updated. */
    fun tick() {
        val t = now()
        wire.tick(t)
        if (ui.driver !== driver) return
        if (driver.connected && !wasLive) { wasLive = true; ui.setup = null; ui.lostAt = null; note("INFO", "live") }
        if (driver.refused) { note("INFO", "not a recorder we know"); end(); prefs.edit().remove("recorder").apply(); ui.setup = Setup.Problem(R.string.not_supported); return }
        val last = driver.lastFrameAt
        if (wire.linked && wasLive && last != null && t - last > 8000) { wire.drop(); onClosed("silent") }
        // The recorder may be found but never finish its greeting.
        if (wire.linked && !wasLive && t - openedAt > 40_000) { wire.drop(); onClosed("greeting not finished") }
        if (wanted != null && !wire.linked && !wire.scanning && retryAt != 0L && t >= retryAt && wire.on) { retryAt = 0; wire.find() }
    }

    // --- Radio ---
    override fun onFound(address: String, name: String) {
        if (address == wanted) { openedAt = now(); wasLive = false; if (ui.setup != null) { connect(address) } else wire.open(address); return }
        val s = ui.setup as? Setup.Finding ?: return
        if (s.found.none { it.first == address }) ui.setup = s.copy(found = s.found + (address to name))
    }
    override fun onScanFailed() { if (ui.setup != null) ui.setup = Setup.Problem(if (wire.on) R.string.scan_failed else R.string.bluetooth_off) else retryAt = now() + 5000 }
    override fun onOpen() { note("INFO", "open"); driver.opened(now(), wire.throughAdapter) }
    override fun onBytes(bytes: ByteArray) = driver.received(bytes, now())
    override fun onReady() = driver.pump(now())
    override fun onNote(text: String) = note("INFO", text)
    override fun onClosed(reason: String) {
        note("INFO", "closed: $reason")
        driver.closed()
        if (wasLive && ui.lostAt == null) ui.lostAt = now()
        if (ui.setup is Setup.Connecting) { wanted = null; LinkService.set(app, false); ui.setup = Setup.Problem(R.string.connect_failed) }
        else if (wanted != null) retryAt = now() + 3000 // Android allows only a few searches a minute
    }

    // --- Log: only shared when the user asks ---
    fun note(direction: String, text: String) {
        // Meters and timecode never stop; keep a sample so they do not push everything else out.
        if ((text.startsWith("83") || text.startsWith("87")) && streams++ % 25 != 0 || text == "80 01 00") return
        if (log.size >= 20_000) log.removeFirst()
        log += "%.3f %s %s rssi=%s".format(java.util.Locale.ROOT, now() / 1000.0, direction, text, wire.rssi)
    }

    override fun shareLog(): Intent = share("liuku-log.txt", "text/plain",
        "Liuku ${app.packageManager.getPackageInfo(app.packageName, 0).versionName}, Android ${Build.VERSION.RELEASE}, ${Build.MODEL}\n" + log.joinToString("\n"))
    /** The mark at the start tells a spreadsheet that the text is UTF-8. */
    override fun shareReport(csv: String): Intent = share("liuku-sound-report.csv", "text/csv", "\uFEFF" + csv)

    override fun shareText(text: String): Intent = Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)

    private fun share(name: String, type: String, text: String): Intent {
        val file = File(app.cacheDir, "logs").apply { mkdirs() }.resolve(name)
        file.writeText(text)
        val uri = FileProvider.getUriForFile(app, "app.liuku.files", file)
        val send = Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)
        return Intent.createChooser(send, null)
    }
}
