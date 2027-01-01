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

    // --- More recorders (experimental). Each has its own radio link and its own driver, so nothing that happens to one can reach another ---
    private inner class MateLink(val address: String) : BleWire.Events {
        val wire = BleWire(app, this)
        val driver = F8nDriver(wire) { d, t -> note(d, "$tag $t") }
        private val tag get() = ui.crewView.members.find { it.key == address }?.label ?: "+"
        private var openedAt = 0L; private var live = false
        fun open() { openedAt = now(); live = false; wire.open(address) }
        fun close() { wire.drop(); driver.closed(); live = false }
        fun tick(t: Long) {
            wire.tick(t)
            if (driver.connected && !live) { live = true; note("INFO", "$tag live") }
            val last = driver.lastFrameAt
            if (wire.linked && (live && last != null && t - last > 8000 || !live && t - openedAt > 40_000)) { note("INFO", "$tag silent"); close() }
        }
        override fun onFound(address: String, name: String) = Unit
        override fun onScanFailed() = Unit
        override fun onOpen() { note("INFO", "$tag open"); driver.opened(now(), wire.throughAdapter) }
        override fun onBytes(bytes: ByteArray) = driver.received(bytes, now())
        override fun onReady() = driver.pump(now())
        override fun onNote(text: String) = note("INFO", "$tag $text")
        override fun onClosed(reason: String) { note("INFO", "$tag closed: $reason"); driver.closed(); live = false }
    }
    private val mates = LinkedHashMap<String, MateLink>()
    /** Only searches. Shared, as Android allows few searches a minute. */
    private val seeker = BleWire(app, object : BleWire.Events {
        override fun onFound(address: String, name: String) = heard(address, name)
        override fun onScanFailed() { seekAt = now() + 30_000 }
        override fun onOpen() = Unit
        override fun onBytes(bytes: ByteArray) = Unit
        override fun onReady() = Unit
        override fun onClosed(reason: String) = Unit
        override fun onNote(text: String) = Unit
    })
    private var seeking = false
    private var seekAt = 0L
    private var seekUntil = 0L
    private val opening get() = mates.values.any { it.wire.linked && !it.driver.connected }

    override val idle get() = wanted == null && !wire.linked && !wire.scanning && mates.isEmpty() && !seeking && !seeker.scanning

    override fun seek(on: Boolean) { if (ui.resting && on) return; seeking = on; if (on) ui.nearby = emptyList() else seeker.stopFinding(); seekAt = 0 }
    override fun add(address: String, name: String) {
        if (ui.resting) return
        if (!F8nDriver.supports(name)) { ui.mateProblem = R.string.not_supported; return }
        val link = MateLink(address); mates[address] = link
        ui.nearby = ui.nearby.filter { it.first != address }; ui.addMate(address, "", link.driver); seekAt = 0
    }
    override fun forget(address: String) { mates.remove(address)?.close() }
    private fun heard(address: String, name: String) {
        val m = mates[address]
        if (m != null) { if (!m.wire.linked && !opening) { seeker.stopFinding(); m.open() } }
        else if (seeking && address != known && ui.nearby.none { it.first == address }) ui.nearby += address to name
    }
    /** The ones used last come back by themselves, once the main recorder is there. */
    private fun gather() { if (ui.simulator == null) ui.savedMates().forEach { s -> if (s.key !in mates) { val l = MateLink(s.key); mates[s.key] = l; ui.addMate(s.key, s.name, l.driver, s.label, s.follow) } } }
    private fun tend(t: Long) {
        mates.values.toList().forEach { m ->
            m.tick(t)
            if (m.driver.refused) { note("INFO", "one more is not a recorder we know"); m.close(); ui.removeMate(m.address); ui.mateProblem = R.string.not_supported }
        }
        // The main recorder's own search comes first, and hears the others too.
        val want = ui.setup == null && wire.on && !wire.scanning && !opening && (seeking || mates.values.any { !it.wire.linked })
        if (!want) { if (seeker.scanning) seeker.stopFinding(); return }
        if (!seeker.scanning && t >= seekAt) { seekUntil = t + 12_000; seekAt = t + 42_000; seeker.find() }
        else if (seeker.scanning && t >= seekUntil && !seeking) seeker.stopFinding()
    }
    private var streams = 0

    val known get() = prefs.getString("recorder", null)
    private fun now() = SystemClock.elapsedRealtime()

    /** Searches; joins the recorder used last as soon as it is seen. */
    override fun find() {
        if (ui.resting) return
        if (!wire.on) { ui.setup = Setup.Problem(R.string.bluetooth_off); return }
        // Before Android 12 a search finds nothing, and says nothing, while location is off.
        if (Build.VERSION.SDK_INT in 28..30 && app.getSystemService(android.location.LocationManager::class.java)?.isLocationEnabled == false) { ui.setup = Setup.Problem(R.string.location_off); return }
        ui.use(driver)
        ui.setup = Setup.Finding(emptyList(), known != null)
        wanted = known
        wire.find()
    }

    override fun connect(address: String) {
        if (ui.resting) return
        if ((ui.setup as? Setup.Finding)?.found?.find { it.first == address }?.let { !F8nDriver.supports(it.second) } == true) { end(); ui.setup = Setup.Problem(R.string.not_supported); return }
        wanted = address
        if (address in mates) ui.removeMate(address) // it is the main recorder now
        if (address != known) ui.otherRecorder()
        prefs.edit().putString("recorder", address).apply()
        ui.setup = Setup.Connecting
        openedAt = now(); wasLive = false
        LinkService.set(app, true)
        wire.open(address)
    }

    override fun simulate() { end(); mates.clear(); ui.use(SimulatedDriver()); ui.setup = null }
    /** Nothing simulated may be seen here, or it could be taken for the recorder. */
    override fun leave() { end(); ui.use(driver); ui.setup = Setup.Start }
    /** The recorder's own menu is closed while an app is connected. This opens it for a while. */
    override fun letGo() { val simulated = ui.simulator != null; end(); ui.use(driver); ui.setup = Setup.Released(simulated) }
    fun denied() { ui.setup = Setup.Problem(R.string.no_permission) }

    private fun endMates() { seeking = false; seeker.stopFinding(); mates.values.forEach { it.close() } }
    fun end() {
        endMates()
        wanted = null; wasLive = false; ui.lostAt = null
        wire.stopFinding(); wire.drop(); driver.closed()
        LinkService.set(app, false)
    }

    /** Called about 20 times a second, before the screens are updated. */
    fun tick() {
        val t = now()
        wire.tick(t)
        if (ui.driver !== driver) return
        tend(t)
        if (driver.connected && !wasLive) { gather(); wasLive = true; ui.setup = null; ui.lostAt = null; note("INFO", "live") }
        if (driver.refused) { note("INFO", "not a recorder we know"); end(); prefs.edit().remove("recorder").apply(); ui.setup = Setup.Problem(R.string.not_supported); return }
        val last = driver.lastFrameAt
        if (wire.linked && wasLive && last != null && t - last > 8000) { wire.drop(); onClosed("silent") }
        // The recorder may be found but never finish its greeting.
        if (wire.linked && !wasLive && t - openedAt > 40_000) { wire.drop(); onClosed("greeting not finished") }
        if (wanted != null && !wire.linked && !wire.scanning && retryAt != 0L && t >= retryAt && wire.on) { retryAt = 0; wire.find() }
    }

    // --- Radio ---
    override fun onFound(address: String, name: String) {
        if (ui.setup == null && address != wanted) heard(address, name)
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
    /** How the app ended last time, as Android tells it, such as a crash. */
    private val lastExit get() = if (Build.VERSION.SDK_INT < 30) "" else runCatching {
        app.getSystemService(android.app.ActivityManager::class.java).getHistoricalProcessExitReasons(app.packageName, 0, 1).joinToString("") { "last exit: reason ${it.reason} ${it.description.orEmpty()}\n" } }.getOrDefault("")
    fun note(direction: String, text: String) {
        // Meters and timecode never stop; keep a sample so they do not push everything else out.
        if ((text.startsWith("83") || text.startsWith("87")) && streams++ % 25 != 0 || text == "80 01 00") return
        if (log.size >= 20_000) log.removeFirst()
        log += "%.3f %s %s rssi=%s".format(java.util.Locale.ROOT, now() / 1000.0, direction, text, wire.rssi)
    }

    override fun shareLog(): Intent = share("liuku-log.txt", "text/plain",
        "Liuku ${app.packageManager.getPackageInfo(app.packageName, 0).versionName}, Android ${Build.VERSION.RELEASE}, ${Build.MODEL}\n$lastExit" + log.joinToString("\n"))
    /** The mark at the start tells a spreadsheet that the text is UTF-8. */
    override fun shareReport(csv: String): Intent = share("liuku-sound-report.csv", "text/csv", "\uFEFF" + csv)

    override fun shareText(text: String): Intent = Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)

    /** Opens only email apps, with the report attached. The user sends it, or does not. */
    fun mailReport(subject: String, report: String): Intent = sending("liuku-listening.txt", "text/plain", report).putExtra(Intent.EXTRA_EMAIL, arrayOf(LISTENING_MAIL)).putExtra(Intent.EXTRA_SUBJECT, subject)
        .apply { selector = Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:")) }
    fun shareListening(report: String): Intent = share("liuku-listening.txt", "text/plain", report)

    private fun share(name: String, type: String, text: String): Intent = Intent.createChooser(sending(name, type, text), null)
    private fun sending(name: String, type: String, text: String): Intent {
        val file = File(app.cacheDir, "logs").apply { mkdirs() }.resolve(name)
        file.writeText(text)
        val uri = FileProvider.getUriForFile(app, "app.liuku.files", file)
        val send = Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)
        return send
    }
}
