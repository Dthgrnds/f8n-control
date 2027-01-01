package app.liuku.core

import io.github.f8ncontrol.core.hex
import java.util.Locale

/** What the tester does on the recorder itself while the app listens. */
enum class ListenStep(val english: String) {
    QUIET("left alone for 10 seconds"), REC("REC pressed on the recorder"), SOUND("three claps near the recorder"),
    STOP("STOP pressed on the recorder"), KNOB("something changed on the recorder"),
}

/**
 * What a recorder that the app does not know says by itself. It becomes a report that the tester reads and sends.
 * Nothing in here can send anything to a recorder. Bluetooth addresses are left out, and so is every other device.
 * [about] tells the app, the Android version and the phone model. The report is always in English.
 */
class Listening(private val about: String) {
    private val facts = ArrayList<String>()
    private val lines = ArrayList<String>()
    private val perSource = LinkedHashMap<String, Int>()
    private val perFirst = java.util.TreeMap<Int, Int>()
    private var from = 0L
    private var shaped = 0
    var name = ""; private set
    var messages = 0; private set

    fun begin(now: Long, name: String) { from = now; this.name = clean(name); facts.clear(); lines.clear(); perSource.clear(); perFirst.clear(); shaped = 0; messages = 0 }
    /** Something that is true the whole time, such as a service. */
    fun fact(text: String) { clean(text).let { if (it !in facts) facts += it } }
    fun event(now: Long, text: String) { lines += "${at(now)} -- ${clean(text)}" }
    fun heard(now: Long, source: String, bytes: ByteArray) {
        messages++; perSource.merge(source, 1, Int::plus); bytes.firstOrNull()?.let { perFirst.merge(it.toInt() and 0xFF, 1, Int::plus) }
        if (zoomShaped(bytes)) shaped++
        if (messages <= MAX) lines += "${at(now)} ${source.take(8)} ${bytes.hex()}" else if (messages == MAX + 1) lines += "${at(now)} -- more messages came, and are only counted"
    }

    private fun at(now: Long) = "%8.3f".format(Locale.ROOT, (now - from) / 1000.0)
    private fun clean(s: String) = ADDRESS.replace(s.replace('\n', ' '), "(address left out)")

    /** [words]: what the tester wrote. */
    fun report(words: String = ""): String = buildString {
        appendLine("LIUKU LISTENING REPORT"); appendLine(about)
        appendLine("The app only listened. It sent no commands to the recorder."); appendLine()
        appendLine("Name over Bluetooth: $name")
        appendLine("The tester's own words: ${words.trim().ifEmpty { "-" }}"); appendLine()
        appendLine("WHAT THE RECORDER IS"); facts.forEach { appendLine(it) }; appendLine()
        appendLine("WHAT IT SAID"); appendLine("Messages: $messages" + if (messages > 0) ", of which $shaped have the form [command][length][data]" else "")
        perSource.forEach { (s, n) -> appendLine("  $s: $n") }
        if (perFirst.isNotEmpty()) appendLine("By first byte: " + perFirst.entries.joinToString(", ") { "%02X x %d".format(it.key, it.value) })
        appendLine(); appendLine("SECONDS, SOURCE, BYTES"); lines.forEach { appendLine(it) }
    }

    companion object {
        const val MAX = 20_000
        private val ADDRESS = Regex("(?i)\\b([0-9a-f]{2}[:-]){5}[0-9a-f]{2}\\b")
        /** Names that look like a recorder or its adapter come first in the list. */
        private val RECORDER = Regex("(?i).*(zoom|bta-?1|recorder|tascam|mixpre|livetrak).*|(F|H|R|Q|M)\\d.*")
        fun likely(name: String) = RECORDER.matches(name.trim())

        /** The form all known Zoom recorders use: a command from 80, a length, and data below 80. Several may follow each other. */
        fun zoomShaped(b: ByteArray): Boolean {
            var i = 0
            while (i < b.size) {
                if (b[i] >= 0 || i + 1 >= b.size) return false
                val end = i + 2 + (b[i + 1].toInt() and 0xFF); if (end > b.size) return false
                for (k in i + 2 until end) if (b[k] < 0) return false
                i = end
            }
            return b.isNotEmpty()
        }
    }
}
