package app.liuku.core

/** PAUSED is a paused recording: the take is still open. */
enum class Rolling { STOPPED, RECORDING, PAUSED, PLAYING }

/** What a recorder supports, so the screens can hide the rest. */
enum class Feature { ARM, PFL, TRIM, OUTPUTS, CIRCLE, NOTE, FALSE_TAKE, NAMES }

/** In every type here null means unknown, and is shown as unknown. */
data class Channel(
    val number: Int,
    val name: String = "",
    /** 0..121. */
    val fader: Int? = null,
    /** 0..200, 100 is centre. */
    val pan: Int? = null,
    /** 0..65. */
    val trim: Int? = null,
    val armed: Boolean? = null,
    val pfl: Boolean? = null,
    /** 0..127. */
    val meter: Int? = null,
    /** Phantom power. The recorder tells, but only lets its own menu change it. */
    val phantom: Boolean? = null,
)

data class Power(val percent: Int?, val decivolts: Int?, val external: Boolean)

data class Recorder(
    val channels: List<Channel> = List(8) { Channel(it + 1) },
    /** Fader values are whole dB from -60 to +60, as with 32-bit float on an F6. */
    val wideFaders: Boolean = false,
    /** L/R, MAIN, SUB, 0..121. The F6 has only the first. */
    val outputs: List<Int?> = listOf(null, null, null),
    val rolling: Rolling? = null,
    val elapsedSeconds: Int? = null,
    val scene: String? = null,
    val take: Int? = null,
    val timecode: String? = null,
    val power: Power? = null,
    /** The card that runs out first. */
    val minutesLeft: Int? = null,
    /** 48, or 24 if so chosen in the recorder. */
    val phantomVolts: Int? = null,
    /** Which card that is, 1 or 2. */
    val card: Int? = null,
    val circled: Boolean? = null,
    val note: String? = null,
    /** Text the recorder shows on its own screen, such as "No Card !". */
    val message: String? = null,
)

sealed interface Command {
    data object Rec : Command
    data object Stop : Command
    /** Also pauses. */
    data object Play : Command
    data object Rewind : Command
    data object Forward : Command
    data class Arm(val channel: Int) : Command
    data class Pfl(val channel: Int) : Command
    data class Fader(val channel: Int, val value: Int) : Command
    data class Pan(val channel: Int, val value: Int) : Command
    data class Trim(val channel: Int, val value: Int) : Command
    data class Output(val index: Int, val value: Int) : Command
    data class Circle(val on: Boolean) : Command
    data class Note(val text: String) : Command
    /** Only text that has been through [TrackName.clean]. */
    data class Name(val channel: Int, val text: String) : Command
    /** Moves the last take to the recorder's FALSE TAKE folder. */
    data object FalseTake : Command
}

/**
 * One recorder model. A driver never reports a change because a command was sent, only because the
 * recorder said so. Use from one thread.
 */
interface RecorderDriver {
    val name: String
    val simulated: Boolean
    val features: Set<Feature>
    val state: Recorder
    val connected: Boolean
    /** When the last level meter frame arrived, on the clock given to [poll]. */
    val lastFrameAt: Long?
    /** Latest signal strength in dBm. */
    val rssi: Int?
    /** Microphone gain in dB. A trim value counts from the first. */
    val trims: IntRange get() = 10..75
    /** Gets the recorder's clock, for the slate. */
    var timing: Timing?
    /** Measures the radio's delay, once. */
    fun askTiming()
    fun send(command: Command)
    /** Called about 20 times a second. */
    fun poll(now: Long)
}

/** The recorder silently ignores names with other characters, so they are replaced or left out. */
object TrackName {
    const val MAX = 16
    private const val SIGNS = " !#$()+,-;=[]^_{}~"
    fun clean(s: String) = java.text.Normalizer.normalize(s.replace("æ", "ae").replace("Æ", "AE").replace('ø', 'o').replace('Ø', 'O'), java.text.Normalizer.Form.NFD)
        .filter { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it in SIGNS }.trimStart().take(MAX)
}

/** 1 is -60 dB, 61 is 0, 121 is +60. Source: LifoSuello/F6-Remote. */
fun wideFaderDb(v: Int): String = if (v <= 0) "Mute" else if (v == 61) "0.0" else "%+d.0".format(java.util.Locale.ROOT, v - 61)

/** 1..97 is -48..0 dB in half steps, 98..121 is +1..+24 dB. Source: Ashtry197/zoom-f8-ble-protocol. */
fun faderDb(v: Int): String = when {
    v <= 0 -> "Mute"
    v <= 97 -> "%+.1f".format(java.util.Locale.ROOT, -48 + (v - 1) * .5).let { if (v == 97) "0.0" else it }
    else -> "+${v - 97}.0"
}

fun panLabel(v: Int) = if (v < 100) "L${100 - v}" else if (v > 100) "R${v - 100}" else "C"
