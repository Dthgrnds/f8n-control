package app.liuku

import android.app.Application
import android.content.*
import android.os.*
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewModelScope
import android.Manifest
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import androidx.core.view.*
import androidx.activity.result.contract.ActivityResultContracts
import app.liuku.core.SimulatedDriver
import io.github.f8ncontrol.core.Midi
import io.github.f8ncontrol.core.smcEvent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import se.atelje.vag.BreakPass

class LiukuViewModel(app: Application) : AndroidViewModel(app) {
    val ui = UiModel(SimulatedDriver(), app.getSharedPreferences("settings", Context.MODE_PRIVATE), TakeFiles(app)) {
        @Suppress("DEPRECATION") // the replacement needs Android 12
        (app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)
            ?.vibrate(VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE))
    }
    val connection = Connection(app, ui)
    private val mixer = UsbMixer(app, { connection.note("MIDI", it) }, ui::plug) { e ->
        // Faders would fill the log.
        if (e.kind == Midi.Kind.NOTE || e.kind == Midi.Kind.PROGRAM || e.kind == Midi.Kind.CC && (e.value == 0 || e.value == 127 || smcEvent(e) != null)) connection.note("MIDI", e.toString())
        ui.receive(e)
    }
    init {
        ui.updates = Updates(app.getSharedPreferences("settings", Context.MODE_PRIVATE), BuildConfig.VERSION_CODE, "Liuku", "liuku.app")
        ui.boot = android.provider.Settings.Global.getInt(app.contentResolver, android.provider.Settings.Global.BOOT_COUNT, 0)
        ui.time = { SystemClock.elapsedRealtimeNanos() / 1e6 }
        ui.heat = Heat(app)
        connection.leave()
        val ear = EarRadio(app)
        ui.listen = Listen(ear, "Liuku ${BuildConfig.VERSION_NAME}, Android ${Build.VERSION.RELEASE}, ${Build.MODEL}", SystemClock::elapsedRealtime).also { ear.events = it }
        ui.midi = { if (!ui.resting) mixer.send(it) }
        ui.closeBreak = { connection.note("INFO", "break ended by Liuku: setup=${ui.setup} idle=${connection.idle} link=${ui.view.link} ${ui.view.recorder.rolling}"); BreakPass.revoke() }
        val speaker = Speaker(app) { connection.note("INFO", it) }
        ui.play = speaker::play; ui.soundDelay = { speaker.delayMs }
        mixer.start()
        viewModelScope.launch { while (true) { connection.tick(); if (ui.listening) ui.listen?.tick(); ui.tick(SystemClock.elapsedRealtime()); delay(50) } }
    }
    override fun onCleared() { BreakPass.revoke(); mixer.stop(); connection.end(); ui.listen?.close() }
}

class MainActivity : ComponentActivity() {
    private val model: LiukuViewModel by viewModels()

    private val battery = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val source = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
            model.ui.phone(if (level < 0 || scale <= 0) null else level * 100 / scale, source != 0, source != 0 && source != BatteryManager.BATTERY_PLUGGED_WIRELESS)
        }
    }

    /** Before Android 12, searching for Bluetooth devices counts as location. */
    private val needed = if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT) else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    private val allowed get() = needed.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    private val ask = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { val then = permitted; permitted = null
        if (then != null) { if (allowed) then() else model.ui.listen?.denied() } else if (allowed) model.connection.find() else model.connection.denied() }
    /** What waits for the permission, if it is not the ordinary search. */
    private var permitted: (() -> Unit)? = null

    override fun attachBaseContext(base: Context) { super.attachBaseContext(base); applyOverrideConfiguration(base.chosenLanguage()) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val connection = model.connection
        model.ui.links = object : Links by connection {
            override fun find() { endBreak("search"); if (allowed) connection.find() else ask.launch(needed) }
            override fun shareLog() = connection.shareLog().also(::startActivity)
            override fun shareReport(csv: String) = connection.shareReport(csv).also(::startActivity)
            override fun shareText(text: String) = connection.shareText(text).also(::startActivity)
        }
        model.ui.openBreak = { model.connection.note("INFO", "break"); BreakPass.open(this, model.ui.language != "sv") { model.connection.note("INFO", "break over"); model.ui.breakOver() } }
        model.ui.listen?.let { l ->
            l.permit = { then -> if (allowed) then() else { permitted = then; ask.launch(needed) } }
            l.mail = { subject, report -> connection.mailReport(subject, report).let { try { startActivity(it) } catch (_: ActivityNotFoundException) { startActivity(connection.shareListening(report)) } } }
            l.share = { startActivity(connection.shareListening(it)) }
        }
        // The recorder used last is looked for at once.
        if (savedInstanceState == null && model.ui.setup == Setup.Start && connection.known != null && allowed) connection.find()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val language = model.ui.language
        setContent {
            // The connection and the recording are in the model and go on.
            LaunchedEffect(model.ui.language) { if (model.ui.language != language) recreate() }
            LaunchedEffect(model.ui.theme) {
                val clear = android.graphics.Color.TRANSPARENT
                val top = if (model.ui.theme == Theme.WHITE) SystemBarStyle.light(clear, clear) else SystemBarStyle.dark(clear)
                enableEdgeToEdge(top, SystemBarStyle.dark(clear)) // the bottom row is always dark
            }
            val slate = model.ui.slating == Slating.OPEN && !model.ui.slateText
            LaunchedEffect(slate) {
                val bars = WindowInsetsControllerCompat(window, window.decorView)
                bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (slate) bars.hide(WindowInsetsCompat.Type.systemBars()) else bars.show(WindowInsetsCompat.Type.systemBars())
                window.attributes = window.attributes.apply { screenBrightness = if (slate) 1f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
            }
            // A frozen slate must not turn while the camera films it.
            LaunchedEffect(model.ui.frozen) { requestedOrientation = if (model.ui.frozen) ActivityInfo.SCREEN_ORIENTATION_LOCKED else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
            LiukuApp(model.ui)
        }
    }

    /** On the slate the volume keys clap, so it also works without looking. */
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val volume = e.keyCode == KeyEvent.KEYCODE_VOLUME_UP || e.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
        if (!volume || model.ui.slating != Slating.OPEN || model.ui.slateText) return super.dispatchKeyEvent(e)
        if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) model.ui.clap()
        return true
    }

    override fun onStart() { super.onStart(); if (!model.ui.recording && model.ui.slating == Slating.NONE) model.ui.updates?.daily(); registerReceiver(battery, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }
    /**
     * When Liuku is in front again the break is over, however it ended, so it can never be left blocked. Some phones pass through here
     * while Våg opens on top, so it must still be in front, and have the focus, a moment later.
     */
    override fun onResume() { super.onResume(); inFront() }
    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (hasFocus) inFront() }
    private fun inFront() {
        if (model.ui.resting) window.decorView.postDelayed({ if (lifecycle.currentState == Lifecycle.State.RESUMED && hasWindowFocus()) endBreak("Liuku is in front") }, 1500)
    }
    private fun endBreak(why: String) { if (model.ui.resting) { model.connection.note("INFO", "break over: $why"); BreakPass.revoke(); model.ui.breakOver() } }
    override fun onStop() { unregisterReceiver(battery); super.onStop() }
}
