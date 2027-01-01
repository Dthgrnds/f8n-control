package app.liuku.core

/** What made a disturbance. */
enum class Source { PLANE, CAR, CLOTH, BANG, TALK, WIND }

/** [from] and [to] are seconds from the start of the take; equal for a point. */
data class Disturbance(val id: Int, val from: Double, val to: Double, val source: Source? = null, val channels: Set<Int> = emptySet(), val text: String = "") {
    val done get() = source != null && channels.isNotEmpty()
}

/** Meter levels through a take, ten a second. The app never gets the sound itself. */
class Wave(private var data: ByteArray = ByteArray(0)) {
    var size = data.size; private set
    fun put(index: Int, level: Int) {
        if (index < 0 || index >= LONGEST) return
        if (index >= data.size) data = data.copyOf(maxOf(index + 600, data.size * 2))
        data[index] = maxOf(data[index].toInt(), level.coerceIn(0, 127)).toByte()
        if (index >= size) size = index + 1
    }
    fun peak(from: Int, to: Int): Int { var m = 0; for (i in from.coerceAtLeast(0) until to.coerceAtMost(size)) m = maxOf(m, data[i].toInt()); return m }
    fun bytes() = data.copyOf(size)
    companion object { const val PER_SECOND = 10; private const val LONGEST = 24 * 3600 * PER_SECOND }
}

/** Everything the app knows about one take. The recorder's own note field is too short, and belongs to the next take. */
data class Take(
    /** When it began, in ms since 1970. Also its key. */
    val id: Long,
    val scene: String? = null,
    val number: Int? = null,
    /** The recorder's timecode at the start. */
    val timecode: String? = null,
    /** Seconds. */
    val length: Double = 0.0,
    val circled: Boolean = false,
    val falseTake: Boolean = false,
    val marks: Set<NoteMark> = emptySet(),
    val text: String = "",
    /** Channels that were recorded. */
    val armed: Set<Int> = emptySet(),
    val disturbances: List<Disturbance> = emptyList(),
    val claps: List<String> = emptyList(),
    val wave: Wave = Wave(),
    /** Who has it, when there were several recorders. */
    val parts: List<Part> = emptyList(),
) {
    val note get() = (marks.sorted().map { it.text } + text.trim()).filter { it.isNotEmpty() }.joinToString(NoteMark.SEPARATOR)
    val withoutSource get() = disturbances.count { it.source == null }
}

/** Where takes are kept. A crash must not lose them. */
interface TakeStore {
    fun load(): List<String>
    fun save(id: Long, text: String)
}

/**
 * The app's own list of takes. A take begins and ends when the recorder says so. Without contact it is taken to go on.
 * Use from one thread.
 */
class TakeLog(private val store: TakeStore? = null, private val clock: () -> Long = System::currentTimeMillis) {
    var takes: List<Take> = store?.load().orEmpty().mapNotNull(TakeText::read).sortedBy { it.id }; private set
    /** The take now being recorded, or else the latest one. Null until the recorder has named one. */
    var current: Long? = null; private set
    /** A take is running, as far as is known. */
    var open = false; private set
    private var lastAt: Long? = null
    private var seconds: Int? = null
    private var savedAt = 0L

    operator fun get(id: Long?) = takes.find { it.id == id }

    /** Called about 20 times a second. */
    fun update(now: Long, v: View) {
        val step = lastAt?.let { (now - it).coerceIn(0, 10_000) / 1000.0 } ?: 0.0
        lastAt = now
        val r = v.recorder
        if (v.lost) { if (open) grow(step, 0); return }
        when (r.rolling) {
            Rolling.RECORDING, Rolling.PAUSED -> {
                if (open && !continues(r)) close()
                if (!open) begin(r)
                // The name of the new take arrives a little after the start.
                val armed = r.channels.filter { it.armed == true }.map { it.number }.toSet()
                change(current) { it.copy(scene = r.scene, number = r.take, armed = it.armed + armed, circled = r.circled == true, timecode = it.timecode ?: r.timecode) }
                if (r.rolling == Rolling.RECORDING) grow(step, r.channels.filter { it.armed == true }.maxOfOrNull { it.meter ?: 0 } ?: 0)
                if (r.elapsedSeconds != seconds) { seconds = r.elapsedSeconds; adjust(r.elapsedSeconds) }
                if (now - savedAt > 10_000) { savedAt = now; save(current) }
            }
            Rolling.STOPPED, Rolling.PLAYING -> {
                if (open) close()
                val circled = r.circled
                if (current != null && r.rolling == Rolling.STOPPED && circled != null && get(current)?.let { it.number == r.take && it.scene == r.scene && it.circled != r.circled } == true) edit(current) { it.copy(circled = circled) }
            }
            null -> if (open) grow(step, 0)
        }
    }

    /** After a lost link: the same take, unless the recorder's counter is far from ours. */
    private fun continues(r: Recorder): Boolean { val t = r.elapsedSeconds ?: return true; return t + 5 > (get(current)?.length ?: 0.0) }

    private fun begin(r: Recorder) {
        val passed = r.elapsedSeconds?.takeIf { it > 3 } ?: 0 // the app came in the middle of a take
        var id = clock() - passed * 1000L
        while (get(id) != null) id++
        takes = takes + Take(id, r.scene, r.take, if (passed == 0) r.timecode else null, passed.toDouble(), armed = r.channels.filter { it.armed == true }.map { it.number }.toSet())
        current = id; open = true; seconds = r.elapsedSeconds; save(id)
    }
    private fun close() { open = false; seconds = null; save(current) }

    private fun grow(step: Double, level: Int) = change(current) { val t = it.length + step; it.wave.put((t * Wave.PER_SECOND).toInt(), level); it.copy(length = t) }
    /** The recorder counts whole seconds. Small differences are only delay. */
    private fun adjust(s: Int?) { if (s != null) change(current) { if (it.length < s - 1.5 || it.length > s + 2.5) it.copy(length = s.toDouble()) else it } }

    /** Who has the take that runs now. Their letters can then be chosen for a disturbance. */
    fun parts(p: List<Part>) { if (open && p.isNotEmpty()) change(current) { t -> t.copy(parts = p, armed = t.armed + p.filter { it.has != Part.Has.MISSING }.mapNotNull { Mate.channel(it.label) }) } }

    /**
     * The take that marks and notes belong to. Before the first recording of the day that is the one the recorder shows.
     */
    fun forNotes(v: View): Long? {
        get(current)?.let { return it.id }
        val r = v.recorder
        if (r.take == null && r.scene == null) return null
        val last = takes.lastOrNull()
        if (last != null && last.scene == r.scene && last.number == r.take) { current = last.id; return last.id }
        return null
    }
    fun ensure(v: View): Long? = forNotes(v) ?: v.recorder.takeIf { it.take != null || it.scene != null }?.let { r ->
        val id = clock(); takes = takes + Take(id, r.scene, r.take, armed = r.channels.filter { it.armed == true }.map { it.number }.toSet()); current = id; id
    }

    private fun change(id: Long?, f: (Take) -> Take) { takes = takes.map { if (it.id == id) f(it) else it } }
    /** A change made by the user: saved at once. */
    fun edit(id: Long?, f: (Take) -> Take) { change(id, f); save(id) }
    private fun save(id: Long?) { get(id)?.let { store?.save(it.id, TakeText.write(it)) } }

    fun toggle(id: Long?, m: NoteMark) = edit(id) { it.copy(marks = if (m in it.marks) it.marks - m else it.marks + m) }
    /** Returns the key of the new disturbance. */
    fun disturb(id: Long?, from: Double, to: Double = from): Int? {
        val t = get(id) ?: return null
        val n = (t.disturbances.maxOfOrNull { it.id } ?: 0) + 1
        fun fit(x: Double) = x.coerceIn(0.0, t.length)
        edit(id) { it.copy(disturbances = it.disturbances + Disturbance(n, fit(minOf(from, to)), fit(maxOf(from, to)))) }
        return n
    }
    fun change(id: Long?, disturbance: Int, f: (Disturbance) -> Disturbance) = edit(id) { t -> t.copy(disturbances = t.disturbances.map { if (it.id == disturbance) f(it) else it }) }
    fun remove(id: Long?, disturbance: Int) = edit(id) { t -> t.copy(disturbances = t.disturbances.filter { it.id != disturbance }) }
}

/** A take as text, one value on each line, so that a damaged file loses as little as possible. */
object TakeText {
    private fun String.safe() = replace("\\", "\\\\").replace("\n", "\\n").replace("\t", "\\t").replace("\r", "")
    private fun String.back(): String {
        val b = StringBuilder(); var i = 0
        while (i < length) { val c = this[i]; if (c == '\\' && i + 1 < length) { i++; b.append(when (this[i]) { 'n' -> '\n'; 't' -> '\t'; else -> this[i] }) } else b.append(c); i++ }
        return b.toString()
    }

    fun write(t: Take) = buildString {
        fun put(name: String, vararg v: Any?) { append(name); v.forEach { append('\t').append(it?.toString().orEmpty().safe()) }; append('\n') }
        put("take", t.id); put("scene", t.scene); put("number", t.number); put("timecode", t.timecode); put("length", t.length)
        put("circled", t.circled); put("false", t.falseTake); put("marks", t.marks.joinToString(",") { it.name }); put("text", t.text); put("armed", t.armed.sorted().joinToString(","))
        t.claps.forEach { put("clap", it) }
        t.disturbances.forEach { put("disturbance", it.id, it.from, it.to, it.source?.name, it.channels.sorted().joinToString(","), it.text) }
        t.parts.forEach { put("part", it.label, it.has.name, it.from) }
        put("wave", java.util.Base64.getEncoder().encodeToString(t.wave.bytes()))
    }

    fun read(s: String): Take? {
        fun numbers(x: String) = x.split(',').mapNotNull { it.toIntOrNull() }.toSet()
        var t: Take? = null
        for (line in s.lines()) {
            val p = line.split('\t').map { it.back() }
            val v = p.getOrElse(1) { "" }
            if (p[0] == "take") { t = Take(v.toLongOrNull() ?: return null); continue }
            val k = t ?: continue
            t = runCatching { when (p[0]) {
                "scene" -> k.copy(scene = v.ifEmpty { null }); "number" -> k.copy(number = v.toIntOrNull()); "timecode" -> k.copy(timecode = v.ifEmpty { null })
                "length" -> k.copy(length = v.toDouble()); "circled" -> k.copy(circled = v == "true"); "false" -> k.copy(falseTake = v == "true")
                "marks" -> k.copy(marks = NoteMark.entries.filter { it.name in v.split(',') }.toSet()); "text" -> k.copy(text = v); "armed" -> k.copy(armed = numbers(v))
                "clap" -> k.copy(claps = k.claps + v)
                "disturbance" -> k.copy(disturbances = k.disturbances + Disturbance(v.toInt(), p[2].toDouble(), p[3].toDouble(), Source.entries.find { it.name == p[4] }, numbers(p[5]), p[6]))
                "part" -> k.copy(parts = k.parts + Part(v, Part.Has.valueOf(p[2]), p[3].toIntOrNull()))
                "wave" -> k.copy(wave = Wave(java.util.Base64.getDecoder().decode(v)))
                else -> k
            } }.getOrDefault(k)
        }
        return t
    }
}

private fun Part.english() = label + when (has) { Part.Has.RECORDED -> if (from != null) " from ${Report.clockOf(from.toDouble())}" else " recorded"; Part.Has.MISSING -> " missing"; Part.Has.LOST -> (if (from != null) " from ${Report.clockOf(from.toDouble())}," else "") + " contact lost" }

/** The small recorders count as channels 11, 12 and 13 in a disturbance, and are called A, B and C. */
object Mate {
    const val FIRST = 11
    val LABELS = listOf("A", "B", "C")
    fun channel(label: String) = LABELS.indexOf(label).takeIf { it >= 0 }?.let { FIRST + it }
    fun name(channel: Int) = LABELS.getOrNull(channel - FIRST) ?: "$channel"
}

/** The sound report: one line for each take and disturbance, for a spreadsheet. */
object Report {
    fun clockOf(seconds: Double) = seconds.toInt().let { if (it >= 3600) "%d:%02d:%02d".format(java.util.Locale.ROOT, it / 3600, it / 60 % 60, it % 60) else "%02d:%02d".format(java.util.Locale.ROOT, it / 60, it % 60) }
    // A cell that begins like a formula would be run by the spreadsheet.
    private fun cell(s: Any?) = s?.toString().orEmpty().let { if (it.firstOrNull() in listOf('=', '+', '-', '@')) "'$it" else it }.let { if (it.any { c -> c in ",\"\n" }) "\"" + it.replace("\"", "\"\"") + "\"" else it }

    fun csv(takes: List<Take>, day: (Long) -> String, source: (Source) -> String): String = buildString {
        fun row(vararg v: Any?) { append(v.joinToString(",", transform = ::cell)); append("\r\n") }
        // One more column, last, only for those who have several recorders.
        val several = takes.any { it.parts.isNotEmpty() }
        row("Date", "Scene", "Take", "Start timecode", "Length", "Circle", "False take", "Note", "Claps", "Disturbance from", "to", "Source", "Channels", "Description", *if (several) arrayOf("Recorders") else emptyArray())
        for (t in takes) {
            val head = arrayOf<Any?>(day(t.id), t.scene, t.number, t.timecode, clockOf(t.length), if (t.circled) "yes" else "", if (t.falseTake) "yes" else "")
            row(*head, t.note, t.claps.joinToString(" "), "", "", "", "", "", *if (several) arrayOf(t.parts.joinToString(", ") { it.english() }) else emptyArray())
            t.disturbances.sortedBy { it.from }.forEach { row(*head, "", "", clockOf(it.from), clockOf(it.to), it.source?.let(source), it.channels.sorted().joinToString(" ", transform = Mate::name), it.text) }
        }
    }
}
