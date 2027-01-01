package app.liuku

import android.content.SharedPreferences
import androidx.compose.runtime.*
import app.liuku.core.*
import app.liuku.core.Role
import app.liuku.core.Target
import io.github.f8ncontrol.core.Midi
import io.github.f8ncontrol.core.Smc
import io.github.f8ncontrol.core.isSmcMixer
import io.github.f8ncontrol.core.smcEvent
import io.github.f8ncontrol.core.SurfaceEvent

enum class Layout { ROW, GRID, ARMED, OUTPUTS }
/** Before the slate, a picture shows that the cable can be pulled out. */
enum class Slating { NONE, UNPLUG, OPEN }
/** The recorder fills in the rest of the slate. */
enum class SlateField { PRODUCTION, ROLL, DIRECTOR, CAMERA }
enum class Panel { DISTURBANCES, NOTES, FOLDERS, SETTINGS, SLATE, SIMULATOR, PHANTOM, LEARN, RECORDERS, DIEHARD }

/** What the learning panel shows. */
data class Learning(val standard: Boolean, val map: MidiMap, val wanted: Target?, val say: Learner.Say, val learned: Target?, val before: Target?, val heard: Midi?,
    /** The ready-made layout in use, and whether the user has changed it. */
    val preset: Preset? = null, val own: Boolean = false)

/** Everything the screens read. [tick] drives it, so tests can run it on their own clock. */
class UiModel(first: RecorderDriver, private val prefs: SharedPreferences, store: TakeStore? = null, private val buzz: () -> Unit = {}) {
    var session by mutableStateOf(Session(first)); private set
    val driver get() = session.driver
    /** Not null until there is a recorder, real or simulated. */
    var setup by mutableStateOf<Setup?>(null)
    var links: Links? = null
    var updates: Updates? = null
    /** Listening to a recorder that the app does not know. Shown while [listening]. */
    var listen: Listen? = null
    var listening by mutableStateOf(false); private set
    /** The ordinary connection ends first, so a recording can never depend on it. */
    fun openListening() { if (recording || listen == null) return; closePanel(); links?.leave(); listening = true }
    fun closeListening() { listen?.close(); listening = false }
    /** When contact was lost, for the countdown. */
    var lostAt by mutableStateOf<Long?>(null)
    var now by mutableLongStateOf(0L); private set
    val simulator get() = driver as? SimulatedDriver

    var view by mutableStateOf(View()); private set

    // --- Several recorders (experimental). With one, nothing below is used ---
    private val crew = Crew(listOf(Member("F8n", session)))
    var crewView by mutableStateOf(CrewView()); private set
    val several get() = crewView.several && setup == null
    /** A take is open, on any recorder. Then settings stay locked. */
    val recording get() = if (several) crewView.running || crewView.starting.isNotEmpty() else view.recording
    /** The recorder shown in its own view, by its key; the main recorder's is empty. */
    var mate by mutableStateOf<String?>(null)
    val mateView get() = crewView.members.find { it.key == mate }
    private val mates get() = crew.members.drop(1)
    val mayAddMate get() = !recording && crewView.members.size in 1..Mate.LABELS.size
    /** Found nearby and not added: address and name. */
    var nearby by mutableStateOf(emptyList<Pair<String, String>>())
    var mateProblem by mutableStateOf<Int?>(null)
    private fun gather(next: List<Member>) { crew.gather(next); crewView = crew.view(); if (crewView.members.none { it.key == mate }) mate = null }
    fun addMate(key: String, name: String, next: RecorderDriver, label: String? = null, follow: Follow = Follow.REC) {
        val free = label ?: Mate.LABELS.firstOrNull { l -> mates.none { it.label == l } } ?: return
        if (mates.any { it.key == key || it.label == free }) return
        gather(listOf(crew.main) + (mates + Member(free, Session(next), follow, key, name)).sortedBy { it.label }); saveMates()
    }
    fun removeMate(key: String) { if (recording || key.isEmpty()) return; if (simulator == null) links?.forget(key); gather(crew.members.filter { it.key != key || it === crew.main }); saveMates() }
    fun clearMates() = gather(listOf(crew.main))
    private fun member(key: String) = crew.members.find { it.key == key }
    fun nameMate(key: String, name: String) { member(key)?.name = name.replace('\t', ' ').replace('\n', ' ').take(16); crewView = crew.view(); saveMates() }
    fun follow(key: String, f: Follow) { if (recording || key.isEmpty()) return; member(key)?.follow = f; crewView = crew.view(); saveMates() }
    /** The one that has the letter already gets the other's. */
    fun label(key: String, letter: String) {
        val m = mates.find { it.key == key } ?: return; if (recording) return
        mates.find { it.label == letter }?.label = m.label; m.label = letter
        gather(listOf(crew.main) + mates.sortedBy { it.label }); saveMates()
    }
    /** Nothing simulated is ever saved. */
    private fun saveMates() { if (!driver.simulated) prefs.edit().putString("mates", mates.joinToString("\n") { listOf(it.key, it.label, it.follow.name, it.name).joinToString("\t") }).apply() }
    data class SavedMate(val key: String, val label: String, val follow: Follow, val name: String)
    fun savedMates() = prefs.getString("mates", "").orEmpty().lines().map { it.split('\t') }.filter { it.size == 4 && it[1] in Mate.LABELS }.map { SavedMate(it[0], it[1], Follow.entries.find { f -> f.name == it[2] } ?: Follow.REC, it[3]) }
    val offered get() = if (simulator == null) nearby else (1..3).map { "simulated-$it" }.firstOrNull { k -> mates.none { it.key == k } }?.let { listOf(it to "Simulated F2-BT") }.orEmpty()
    fun offer(key: String, name: String) { mateProblem = null; if (!mayAddMate) return; if (simulator != null) addMate(key, "", SimulatedF2(seed = key.last().code)) else links?.add(key, name) }
    fun simulatedMate(key: String) = member(key)?.session?.driver as? SimulatedF2

    // --- On a break: Våg, a small groovebox. It must never be able to disturb a recording ---
    /** Våg is open. Until it closes, nothing connects and nothing is sent, to a recorder or to a controller. */
    var resting by mutableStateOf(false); private set
    var openBreak: () -> Unit = {}
    var closeBreak: () -> Unit = {}
    /** Only beside the simulator, chosen by the user and standing still, with no real recorder connected, looked for or waited for. Whatever is unknown means no. */
    val mayRest get() = setup == null && simulator?.connected == true && links?.idle == true && !listening && slating == Slating.NONE && learner == null &&
        !view.lost && view.recorder.rolling == Rolling.STOPPED && !session.view.rec.pending && !session.view.stop.pending && !recording && crewView.members.all { it.roll == Roll.STOPPED }
    fun rest() { if (resting || !mayRest) return; resting = true; openBreak() }
    private fun rested() { resting = false; hello(); surface.plug(plugged); ghosts = surface.ghosts }
    /** BREAK OVER? EXIT HERE! leads to the start, where a recorder can be connected at once. */
    fun breakOver() { if (!resting) return; rested(); closePanel(); links?.leave() }

    fun rec() { if (resting) return; if (several) { crew.rec(); crewView = crew.view() } else session.rec() }
    fun stop() { if (several) { crew.stop(); crewView = crew.view() } else session.stop() }
    fun startOnly(key: String) { if (resting) return; member(key)?.let(crew::start); crewView = crew.view() }
    fun stopOnly(key: String) { member(key)?.let(crew::end); crewView = crew.view() }
    val canRec get() = if (several) crewView.canRec else view.canRec
    val canStop get() = if (several) crewView.canStop else view.canStop
    /** The time that runs in the bar: the main recorder's, or else that of the one that has recorded longest. */
    val elapsed get() = view.recorder.elapsedSeconds.takeIf { !several || !crewView.running || view.recording || crewView.members[0].roll == Roll.MAY_BE_RECORDING }
        ?: if (!several || crewView.members[0].roll == Roll.MAY_BE_RECORDING) null else crewView.members.filter { it.follow == Follow.REC && it.roll.recording }.maxOfOrNull { it.view.recorder.elapsedSeconds ?: 0 }
    private var secondBuzz = 0L

    /** What the take list gets: a take runs as long as anybody records it, also without the main recorder. */
    private fun together(v: View): View {
        val has = crewView.members[0].roll.let { it.recording || it == Roll.PAUSED || it == Roll.MAY_BE_RECORDING }
        val r = v.recorder; val t = crew.take
        return v.copy(recorder = r.copy(channels = if (has) r.channels else r.channels.map { it.copy(armed = null) }, device = r.device.copy(link = Link.GOOD,
            rolling = if (!crewView.running) Rolling.STOPPED else if (r.rolling == Rolling.PAUSED) Rolling.PAUSED else Rolling.RECORDING,
            elapsedSeconds = if (t == null) r.elapsedSeconds else null, take = if (has || !crewView.running) r.take else null, timecode = r.timecode.takeIf { t == null || clock - t.at < 2000 })))
    }

    /** Alternates twice a second: one full blink per second, never faster. */
    var blink by mutableStateOf(false); private set
    var theme by mutableStateOf(Theme.entries[prefs.getInt("theme", 0)]); private set
    /** Held sideways. Each direction remembers its own view of the channels. */
    var sideways by mutableStateOf(false)
    private var uprightLayout by mutableStateOf(Layout.entries[prefs.getInt("layoutUpright", Layout.GRID.ordinal)])
    private var sidewaysLayout by mutableStateOf(Layout.entries[prefs.getInt("layoutSideways", Layout.ROW.ordinal)])
    private val channelLayout get() = if (sideways) sidewaysLayout else uprightLayout
    private var outputs by mutableStateOf(false)
    val layout get() = if (outputs) Layout.OUTPUTS else channelLayout
    var stopHold by mutableIntStateOf(prefs.getInt("stopHold", Tuning.STOP_HOLD_DEFAULT)); private set
    var tone by mutableStateOf(Tone.of(prefs.getString("slateSound", null), prefs.getInt("slateToneMs", 0), prefs.getInt("slateToneVolume", 0))); private set
    /** Plays the slate's sound. */
    var play: (Tone) -> Unit = {}
    var panel by mutableStateOf<Panel?>(null); private set
    /** Channel shown in the large view. */
    var open by mutableStateOf<Int?>(null)
    /** Channel whose name is being changed. */
    var renaming by mutableStateOf<Int?>(null)
    var mixer by mutableStateOf(first.simulated)
    /** The mixer was there and is gone, which is worth a warning; never having had one is not. */
    var mixerGone by mutableStateOf(false); private set
    private var plugged = false
    /** Sends lights to the mixer. */
    var midi: (ByteArray) -> Unit = {}
    private val surface = Surface { m -> light(m) }
    /** The controller that is plugged in. Each has a layout of its own, kept under its name. */
    var controller by mutableStateOf<String?>(null); private set
    /** What its controls do; null is the standard layout, Mackie Control. */
    private var map: MidiMap? = null
    /** The ready-made layout, found by the controller's name or chosen. */
    private var preset: Preset? = null
    private var own = false
    /** Not null while the user teaches the app what the controls do. Then nothing from the controller reaches the recorder. */
    private var learner: Learner? = null
    var learning by mutableStateOf<Learning?>(null); private set
    /** Lights sent lately. A controller that sends them back must not seem to be played. */
    private val sent = HashMap<Midi, Long>()
    var ghosts by mutableStateOf(surface.ghosts); private set
    private var clock = 0L

    // --- Takes: disturbances, notes and marks ---
    private val realTakes = TakeLog(store)
    /** Nothing simulated is ever saved among the real takes. */
    private var simulatedTakes = TakeLog()
    private val log get() = if (driver.simulated) simulatedTakes else realTakes
    var takes by mutableStateOf(emptyList<Take>()); private set
    /** An earlier take chosen for its notes and disturbances; null follows the recorder. */
    private var chosen by mutableStateOf<Long?>(null)
    private var latest by mutableStateOf<Long?>(null)
    val takeId get() = chosen ?: latest
    val take get() = takes.find { it.id == takeId }
    /** The take the marks beside REC belong to. */
    val latestTake get() = takes.find { it.id == latest }
    /** The shown take is being recorded now. */
    val rolling get() = taking && takeId == latest && takeId != null
    private var taking by mutableStateOf(false)
    /** Which disturbance is unfolded, and for which one channels are being chosen. */
    var unfolded by mutableStateOf<Int?>(null)
    var picking by mutableStateOf<Int?>(null)
    var wholeTake by mutableStateOf(false)
    private fun fresh() { takes = log.takes; latest = log.forNotes(view); taking = log.open }
    /** There may be no take yet, only the name the recorder shows. */
    private fun ensure(): Long? = chosen ?: log.ensure(view).also { fresh() }
    val canNote get() = takeId != null || view.recorder.take != null || view.recorder.scene != null
    fun browse(step: Int) {
        val i = takes.indexOfFirst { it.id == takeId } + step
        chosen = takes.getOrNull(i)?.id?.takeIf { it != latest } ?: if (step > 0) null else chosen
        unfolded = null; picking = null
    }
    fun choose(take: Long) { chosen = take.takeIf { it != latest }; unfolded = null; picking = null }
    fun mark(k: NoteMark) {
        log.toggle(log.ensure(view), k); fresh()
        if (Feature.NOTE in view.features) session.mark(k)
    }
    fun write(text: String) { log.edit(ensure()) { it.copy(text = text.take(2000)) }; fresh() }
    fun disturb(from: Double, to: Double = from) { log.disturb(ensure(), from, to)?.let { unfolded = it }; fresh() }
    /** A little back in time, as it takes a moment to react. */
    fun disturbNow() { take?.let { if (rolling) disturb((it.length - Tuning.REACTION_S).coerceAtLeast(0.0)) } }
    fun change(disturbance: Int, f: (Disturbance) -> Disturbance) {
        log.change(takeId, disturbance, f); fresh()
        if (picking == null && take?.disturbances?.find { it.id == disturbance }?.done == true && unfolded == disturbance) unfolded = null
    }
    /** Typing must not fold the line away under the finger. */
    fun describe(disturbance: Int, text: String) { log.change(takeId, disturbance) { it.copy(text = text.take(300)) }; fresh() }
    fun remove(disturbance: Int) { log.remove(takeId, disturbance); unfolded = null; picking = null; fresh() }
    fun closePicker() { val d = picking; picking = null; if (take?.disturbances?.find { it.id == d }?.done == true) unfolded = null }
    fun falseTake() { if (!view.canFalseTake) return; log.edit(log.ensure(view)) { it.copy(falseTake = true) }; session.falseTake(); fresh() }
    fun report(source: (Source) -> String) = Report.csv(log.takes, { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString() }, source)

    // --- Slate ---
    val slate = Slate()
    /** The phone's steady clock in ms, finer than [tick]. */
    var time: () -> Double = { clock.toDouble() }
    /** How long after a press the sound leaves the speaker, in ms. */
    var soundDelay: () -> Double = { 0.0 }
    var slating by mutableStateOf(Slating.NONE); private set
    var slateText by mutableStateOf(false)
    /** The timecode stands still after a clap. */
    var frozen by mutableStateOf(false); private set
    var slateDark by mutableStateOf(prefs.getBoolean("slateDark", true)); private set
    var slateCalibration by mutableIntStateOf(prefs.getInt("slateCalibration", 0)); private set
    val slateFields = mutableStateMapOf<SlateField, String>().apply { SlateField.entries.forEach { put(it, prefs.getString("slate${it.name}", "").orEmpty()) } }
    val claps = mutableStateListOf<Clap>().apply { prefs.getString("claps", "").orEmpty().lines().mapNotNullTo(this) { Clap.of(it) } }
    private var askedAt = 0L
    /** The slate's frame rate when set by hand; null follows the recorder. */
    var slateRate by mutableStateOf(Rate.entries.getOrNull(prefs.getInt("slateRate", -1))); private set
    fun chooseSlateRate(r: Rate?) { slateRate = r; slate.manual = r; prefs.edit().putInt("slateRate", r?.ordinal ?: -1).apply() }
    /** How far the phone's clock drifted each time the recorder was away. Newest first. */
    val drifts = mutableStateListOf<DriftReport>().apply { prefs.getString("drifts", "").orEmpty().lines().mapNotNullTo(this) { DriftReport.of(it) } }
    /** Counts the phone's starts. Its steady clock begins again at each. */
    var boot = 0
    private var savedAt = 0L
    init {
        slate.calibrationMs = slateCalibration; slate.manual = slateRate; first.timing = slate
        slate.onDrift = { d, estimate ->
            val (from, to) = slate.absence
            val r = DriftReport(java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")), d, estimate,
                if (dieHard && !driver.simulated) Conditions.during(heat?.readings().orEmpty(), from, to, slate.correctedMs, recorderKey()) else null)
            drifts.add(0, r); while (drifts.size > 50) drifts.removeAt(drifts.lastIndex)
            // Nothing simulated is ever saved.
            if (!driver.simulated) keepDrifts()
        }
    }
    private fun keepDrifts() = prefs.edit().putString("drifts", drifts.joinToString("\n") { it.line() }).apply()

    // --- Die hard mode: temperatures, a curve, and a correction of the slate. ---

    /** Reads the phone's temperature. Null in tests. */
    var heat: Heat? = null
    var dieHard by mutableStateOf(prefs.getBoolean("dieHard", false)); private set
    var correcting by mutableStateOf(prefs.getBoolean("correcting", false)); private set
    /** The phone's temperature now. */
    var celsius by mutableStateOf<Double?>(null)
    /** Tells recorders apart without keeping their address in a report. */
    private fun recorderKey() = Integer.toHexString(prefs.getString("recorder", "none").hashCode())
    private var key by mutableStateOf(recorderKey())
    /** Belongs to this phone and the recorder used last. */
    val curve by derivedStateOf { DriftCurve(drifts.filter(::onCurve).mapNotNull { CurvePoint.of(it.drift, it.conditions) }) }
    fun onCurve(r: DriftReport) = r.conditions?.recorder == key
    fun chooseDieHard(v: Boolean) { if (recording) return; dieHard = v; prefs.edit().putBoolean("dieHard", v).apply(); if (!v) heat?.stop(); warm() }
    fun chooseCorrecting(v: Boolean) { if (recording) return; correcting = v; prefs.edit().putBoolean("correcting", v).apply(); warm() }
    fun leaveOut(r: DriftReport) { val i = drifts.indexOf(r); val c = r.conditions ?: return; if (i < 0 || recording) return; drifts[i] = r.copy(conditions = c.copy(leftOut = !c.leftOut)); keepDrifts(); warm() }
    /** Reads the temperature now and then, and lets the slate use it. Nothing simulated is measured. */
    private fun warm() {
        key = recorderKey()
        val h = heat?.takeIf { dieHard }
        if (h != null) { celsius = h.celsius(); if (!driver.simulated && slate.anchor() != null) h.keep(!view.lost && !slate.measuring) }
        slate.correct(time(), if (h != null && correcting && !driver.simulated) { since -> Correction(curve, h.readings(), since) } else null)
    }
    private var warmedAt = 0L
    /** Keeps the slate's clock, so that it goes on, and its drift can be measured, if Android closes the app. */
    private fun saveClock() {
        val a = slate.anchor() ?: return
        prefs.edit().putString("slateClock", listOf(boot, prefs.getString("recorder", "none"), a.rate.name, a.at, a.target, a.spread, a.delay, a.delayMeasured).joinToString(" ")).apply()
    }
    private fun restoreClock() {
        val p = prefs.getString("slateClock", null)?.split(' ')?.takeIf { it.size == 8 } ?: return
        val a = runCatching { Anchor(Rate.valueOf(p[2]), p[3].toDouble(), p[4].toDouble(), p[5].toDouble(), p[6].toDouble(), p[7].toBoolean()) }.getOrNull() ?: return
        if (p[0] == boot.toString() && p[1] == prefs.getString("recorder", "none") && time() - a.at in 0.0..7 * 86_400_000.0) slate.resume(a)
    }
    /** Another recorder has another clock, so there is nothing to compare with. */
    fun otherRecorder() { slate.reset(); frozen = false; prefs.edit().remove("slateClock").apply() }

    fun today() = java.time.LocalDate.now().toString()
    /** A cable is in the phone: the mixer's, or a charger's. */
    private val cable get() = plugged || wired
    fun openSlate() { panel = null; renaming = null; slateText = false; slating = if (cable || simulator != null && mixer) Slating.UNPLUG else Slating.OPEN }
    fun skipUnplug() { slating = Slating.OPEN }
    fun closeSlate() { slating = Slating.NONE; slateText = false; slate.release(); frozen = false }
    fun clap() {
        if (slating != Slating.OPEN || slateText) return
        if (slate.press(time(), soundDelay())) {
            play(tone)
            val s = slate.shown(time()); val r = view.recorder
            if (recording && log.open) { log.edit(log.current) { it.copy(claps = it.claps + s.timecode) }; fresh() }
            claps += Clap(today(), s.timecode, r.scene.orEmpty(), r.take?.toString().orEmpty(), s.error ?: "–")
            while (claps.size > 200) claps.removeAt(0)
            prefs.edit().putString("claps", claps.joinToString("\n") { it.line() }).apply()
        }
        frozen = slate.frozen != null
    }
    fun setSlateField(f: SlateField, text: String) { slateFields[f] = text; prefs.edit().putString("slate${f.name}", text).apply() }
    fun chooseSlateDark(dark: Boolean) { slateDark = dark; prefs.edit().putBoolean("slateDark", dark).apply() }
    fun calibrateSlate(step: Int) { slateCalibration = (slateCalibration + step).coerceIn(-500, 500); slate.calibrationMs = slateCalibration; prefs.edit().putInt("slateCalibration", slateCalibration).apply() }

    private fun light(m: ByteArray) {
        val own = map ?: return midi(m)
        if (m[0].toInt() and 0xF0 == 0xE0) return midi(m) // a motor
        if (preset?.lights == false) return
        own.light(m[1].toInt(), m[2] != 0.toByte()).forEach {
            preset?.let { p -> it[2] = (if (it[2] != 0.toByte()) p.on else p.off).toByte() }
            val kind = if (it[0].toInt() and 0xF0 == 0x90) Midi.Kind.NOTE else Midi.Kind.CC
            sent[Midi(kind, it[0].toInt() and 0x0F, it[1].toInt(), it[2].toInt())] = clock; midi(it)
        }
    }
    /** Something was moved or pressed on the controller. */
    fun receive(m: Midi) {
        if (resting) return
        if (sent[m]?.let { clock - it < 100 } == true) return
        val l = learner; val own = map
        if (l == null && surface.motors && m.kind == Midi.Kind.NOTE && m.channel == 0 && m.number in 104..111) { surface.touch(m.number - 104, m.value != 0); return }
        if (l != null) { if (l.feed(m, clock)) keep(l.map); show(l) }
        else if (own == null) smcEvent(m)?.let(::surface)
        else own.act(m)?.let { a -> if (setup == null) { if (a.target.role == Role.OPEN) show(a.target.strip + 1) else surface.act(a, session, clock) } }
    }
    private fun keep(next: MidiMap?) {
        // The lights that belong to the old layout go out.
        dark(); map = next; own = next != null; val key = "midi:${controller ?: return}"
        motors(); prefs.edit().apply { if (next == null) remove(key) else putString(key, next.save()) }.apply()
    }
    /** Puts out the lights that belong to the layout in use. */
    private fun dark() { val p = preset; if (map == null || p?.lights != false) (map ?: MidiMap.standard).let { old -> for (n in 0..127) old.light(n, false).forEach { it[2] = (if (map == null) 0 else p?.off ?: 0).toByte(); midi(it) } } }
    private fun hello() { preset?.hello?.takeIf { it.isNotEmpty() && controller != null }?.let { h -> midi(ByteArray(h.size) { h[it].toByte() }) } }
    private fun motors() { surface.motors = Preset.motors(controller.orEmpty(), preset, map) }
    private fun show(l: Learner) { learning = Learning(map == null, l.map, l.wanted, l.say, l.learned, l.before, l.heard, preset, own) }
    /** Takes a ready-made layout, or with null the standard one. What was taught is forgotten. */
    fun take(p: Preset?) {
        val l = learner ?: return; val name = controller ?: return
        l.ask(null); dark(); preset = p; map = p?.map; own = false; l.map = map ?: MidiMap.standard; motors(); hello()
        prefs.edit().remove("midi:$name").putString("preset:$name", p?.name ?: "STANDARD").apply(); show(l)
    }
    fun openLearn() {
        if (recording || controller == null) return
        // The first control learned on an unknown controller begins an empty layout: what the others would do is only a guess.
        val l = Learner(map ?: if (isSmcMixer(controller!!)) MidiMap.standard else MidiMap())
        learner = l; show(l); panel = Panel.LEARN; surface.plug(false); ghosts = surface.ghosts
    }
    private fun endLearn() { if (learner == null) return; learner = null; learning = null; surface.plug(plugged) }
    fun learn(t: Target?) { learner?.let { it.ask(if (it.wanted == t) null else t); show(it) } }
    fun unlearn(t: Target) { learner?.let { it.map = it.map.without(t); it.ask(null); keep(it.map); show(it) } }
    fun layout(standard: Boolean) { if (standard) take(null) else learner?.let { it.ask(null); it.map = MidiMap(); keep(it.map); show(it) } }

    fun plug(name: String?) {
        endLearn(); if (panel == Panel.LEARN) panel = null
        controller = name; sent.clear(); 
        val chosen = name?.let { prefs.getString("preset:$it", null) }
        preset = if (chosen != null) Preset.entries.find { it.name == chosen } else name?.let(Preset::of)
        val taught = name?.let { prefs.getString("midi:$it", null) }?.let(MidiMap::of)
        own = taught != null; map = taught ?: preset?.map; motors(); hello()
        plug(name != null)
    }
    fun plug(on: Boolean) { val gone = plugged && !on; mixerGone = gone && slating == Slating.NONE; plugged = on; mixer = on || simulator != null && !gone; surface.plug(on); ghosts = surface.ghosts }
    fun surface(e: SurfaceEvent) {
        if (setup != null || resting) return
        // The square button shows its channel in the large view, where phantom power is.
        if (e is SurfaceEvent.Button && e.note in Smc.SELECT until Smc.SELECT + 8) show(e.note - Smc.SELECT + 1) else surface.event(e, session, clock)
    }
    private fun show(channel: Int) {
        if (slating != Slating.NONE) return
        if (channel > view.recorder.channels.size) return
        val same = open == channel && !outputs && mate == null
        panel = null; mate = null; renaming = null; outputs = false; open = if (same) null else channel
    }
    /** Channels in the Armed view. Kept during a take and while the link is down, so nothing moves. */
    var armed by mutableStateOf(emptyList<Int>()); private set

    var phonePercent by mutableStateOf<Int?>(null); private set
    var charging by mutableStateOf(false); private set
    private var wired = false
    private var bestWhileCharging = 0
    /** Plugged in, but still losing charge. */
    val drainingOnCharger get() = charging && (phonePercent ?: 0) < bestWhileCharging

    fun use(next: RecorderDriver) {
        if (next === driver) return
        chosen = null; unfolded = null; picking = null; if (next.simulated) simulatedTakes = TakeLog()
        driver.timing = null; if (!driver.simulated) saveClock(); slate.reset(); frozen = false; next.timing = slate
        endLearn(); val kind = driver.simulated != next.simulated; session = Session(next); nearby = emptyList(); mateProblem = null; mate = null
        gather(listOf(Member("F8n", session)) + if (kind) emptyList() else mates); if (!next.simulated) restoreClock(); view = View(); open = null; renaming = null; panel = null; armed = emptyList(); mixer = plugged || next.simulated; surface.plug(plugged)
    }

    fun tick(now: Long) {
        this.now = now / 1000 * 1000; clock = now
        val before = view; val crewBefore = crewView
        crew.main.label = if ("F6" in driver.name) "F6" else "F8n"
        crew.poll(now)
        val next = session.view
        view = next; crewView = crew.view()
        val many = several
        surface.recording = if (many) recording else null; surface.rec = if (many) ::rec else null; surface.stop = if (many) ::stop else null
        val l = learner
        if (resting) Unit else if (l == null) { surface.poll(session, now); ghosts = surface.ghosts } else if (l.poll(now)) { keep(l.map); show(l) }
        if (setup == null) {
            val open = log.open
            log.update(now, if (many) together(next) else next); if (many) log.parts(crew.parts()); fresh()
            // A new take begins: what is marked from now on belongs to it.
            if (log.open && !open) { chosen = null; unfolded = null; picking = null }
        }
        blink = now / 500 % 2 == 0L
        if (slating == Slating.UNPLUG && !cable && !(simulator != null && mixer)) slating = Slating.OPEN
        // The answers show how long the radio takes. Now and then is enough while nobody looks.
        if (now - askedAt >= if (slating != Slating.NONE || slate.measuring) 1000 else 8000) { askedAt = now; driver.askTiming() }
        if (!driver.simulated && !next.lost && now - savedAt >= 10_000) { savedAt = now; saveClock() }
        if (now - warmedAt >= 10_000) { warmedAt = now; warm() }
        if (!next.lost && (!next.recording || armed.isEmpty())) armed = next.recorder.channels.filter { it.armed == true }.map { it.number }
        if (!next.canRename) renaming = null
        // A panel closes when a take begins. Settings can be opened again during it, with only the appearance in them.
        if (recording && (panel == Panel.SETTINGS && !rolled || panel == Panel.LEARN || panel == Panel.RECORDERS || panel == Panel.FOLDERS || panel == Panel.DIEHARD)) panel = null
        rolled = recording
        if (panel != Panel.LEARN) endLearn()
        if (resting && !mayRest) { closeBreak(); rested() }
        if (secondBuzz != 0L && now >= secondBuzz) { secondBuzz = 0; buzz() }
        val transport = if (many) {
            // Once when all record or the take has ended, twice when somebody is missing.
            val failed = crewView.failed.size > crewBefore.failed.size; if (failed) secondBuzz = now + 350
            failed || crewView.all && !crewBefore.all || crewBefore.running && !crewView.running || crewView.members.any { m -> m.roll == Roll.MAY_BE_RECORDING && crewBefore.members.find { it.key == m.key }?.roll?.recording == true }
        } else !before.lost && !next.lost && before.recording != next.recording
        if (transport || (before.link != Link.LOST && next.link > before.link && next.link >= Link.CRITICAL)) buzz()
    }

    /** [wired]: charging through a cable, not on a wireless pad. */
    fun phone(percent: Int?, plugged: Boolean, wired: Boolean = plugged) {
        this.wired = wired
        bestWhileCharging = if (!plugged || !charging) percent ?: 0 else maxOf(bestWhileCharging, percent ?: 0)
        phonePercent = percent; charging = plugged
    }

    private var rolled = false
    fun toggle(p: Panel) {
        if ((p == Panel.FOLDERS || p == Panel.RECORDERS || p == Panel.DIEHARD) && recording) return
        mate = null
        if (panel == p) closePanel() else { panel = p; picking = null }
    }
    fun closePanel() { panel = null; picking = null; chosen = null }

    fun choose(t: Theme) { theme = t; prefs.edit().putInt("theme", t.ordinal).apply() }
    /** Channels never move during a take; looking at the outputs and back is fine. */
    fun mayChoose(l: Layout) = !recording || l == Layout.OUTPUTS || l == channelLayout
    fun toggleOutputs() { closePanel(); mate = null; choose(if (layout == Layout.OUTPUTS) channelLayout else Layout.OUTPUTS) }
    fun choose(l: Layout) {
        if (!mayChoose(l)) return
        outputs = l == Layout.OUTPUTS; open = null; renaming = null
        if (outputs) return
        if (sideways) sidewaysLayout = l else uprightLayout = l
        prefs.edit().putInt(if (sideways) "layoutSideways" else "layoutUpright", l.ordinal).apply()
    }
    var language by mutableStateOf(prefs.getString("language", null) ?: ENGLISH); private set
    fun chooseLanguage(code: String) { language = code; prefs.edit().putString("language", code).apply(); updates?.reread() }
    fun chooseStopHold(ms: Int) { stopHold = ms; prefs.edit().putInt("stopHold", ms).apply() }
    /** The choice is heard at once. Never during a take: it would end up in the recording. */
    fun choose(t: Tone) { if (recording) return; tone = t; prefs.edit().putString("slateSound", t.sound.name).putInt("slateToneMs", t.ms).putInt("slateToneVolume", t.percent).apply(); if (crewView.members.none { it.roll.recording }) play(t) }
    fun toggleMate(key: String) { val same = mate == key; closePanel(); renaming = null; mate = if (same) null else key }
    fun held() = buzz()
}
