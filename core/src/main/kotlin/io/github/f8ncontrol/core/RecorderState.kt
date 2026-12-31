package io.github.f8ncontrol.core

data class Track(
    val name: String = "",
    val fader: Int? = null,
    val pan: Int? = null,
    val trim: Int? = null,
    /** 0..127. */
    val meter: Int = 0,
    /** null: not known. */
    val armed: Boolean? = null,
    /** Contained in the take being played. */
    val playing: Boolean = false,
    val solo: Boolean? = null,
)

enum class Transport { STOP, REC, REC_PAUSE, PLAY, PLAY_PAUSE, REW, FF, PREV, NEXT }

data class RecorderState(
    val tracks: List<Track> = List(8) { Track(name = "${it + 1}") },
    /** L/R, MAIN, SUB. */
    val outputs: List<Int?> = listOf(null, null, null),
    val outputMeters: List<Int> = List(6) { 0 },
    val product: String? = null,
    val firmware: String? = null,
    val transport: Transport? = null,
    /** Supply voltage in tenths of a volt. */
    val decivolts: Int? = null,
    /** True on the DC adapter input; null when the source is not recognised. */
    val onDc: Boolean? = null,
    val timecode: String? = null,
    /** SD1, SD2: 0 none, 1 ok, 2 not usable, 3 playing. */
    val cards: List<Int?> = listOf(null, null),
    val counter: String? = null,
    /** SD1, SD2. */
    val remaining: List<String?> = listOf(null, null),
    val take: String? = null,
    /** Message on the recorder's own screen. */
    val popup: String? = null,
) {
    fun value(param: Param, channel: Int): Int? = when (param) {
        Param.TRIM -> tracks[channel].trim
        Param.PAN -> tracks[channel].pan
        Param.FADER -> tracks[channel].fader
        Param.OUTPUT -> outputs[channel]
    }

    fun with(param: Param, channel: Int, value: Int): RecorderState = when (param) {
        Param.TRIM -> track(channel) { it.copy(trim = value) }
        Param.PAN -> track(channel) { it.copy(pan = value) }
        Param.FADER -> track(channel) { it.copy(fader = value) }
        Param.OUTPUT -> copy(outputs = outputs.mapIndexed { i, v -> if (i == channel) value else v })
    }

    fun track(index: Int, change: (Track) -> Track) =
        copy(tracks = tracks.mapIndexed { i, t -> if (i == index) change(t) else t })

    /** Mixer values known, so controls can be used safely. */
    val synced get() = tracks.all { it.fader != null && it.pan != null && it.trim != null }
}

/**
 * Applies a packet from the recorder. Unknown or malformed packets leave the state unchanged.
 * Most layouts were observed on an F8n Pro. The 83 meter order is inferred; see docs/PROTOCOL.md.
 */
fun RecorderState.reduce(f: Frame): RecorderState {
    val p = f.payload
    return when (f.command) {
        0xA1 -> reduceParameter(p)
        0x83 -> if (p.size < 14) this else copy(
            tracks = tracks.mapIndexed { i, t -> t.copy(meter = p[i].coerceAtMost(127)) },
            outputMeters = p.slice(8..13).map { it.coerceAtMost(127) },
        )
        0x92 -> Transport.entries.getOrNull(p.getOrElse(0) { -1 })?.let { copy(transport = it) } ?: this
        // Seen on DC power: 75 00 5C 00 00 with 11.8 V on the display. Other sources are not mapped yet.
        0x88 -> if (p.size < 5) this else copy(
            decivolts = p[0] + (p[1] shl 7),
            onDc = if (p[3] == 0 && p[4] == 0) true else null,
        )
        0x87 -> if (p.size < 4 || p[0] > 59 || p[1] > 59 || p[2] > 59 || p[3] > 23) this
            else copy(timecode = "%02d:%02d:%02d:%02d".format(java.util.Locale.ROOT, p[3], p[2], p[1], p[0]))
        0x96 -> if (p.size < 2 || p[0] !in 0..1) this
            else copy(cards = cards.mapIndexed { i, c -> if (i == p[0]) p[1] else c })
        0x86 -> clock(p, 2)?.let { copy(counter = it) } ?: this
        0x89 -> if (p.isEmpty() || p[0] !in 0..1) this else clock(p, 1)?.let { time ->
            copy(remaining = remaining.mapIndexed { i, r -> if (i == p[0]) time else r })
        } ?: this
        // Two bits per track, 0 off, 1 record, 2 play, sent as 7-bit groups. L and R follow track 8.
        0x9C -> if (p.size < 3) this else {
            val bits = p[0] or (p[1] shl 7) or (p[2] shl 14)
            copy(tracks = tracks.mapIndexed { i, t ->
                val mode = bits shr (i * 2) and 3
                t.copy(armed = mode == 1, playing = mode == 2)
            })
        }
        0xBF, 0xC0 -> when {
            p.size >= 4 && p[0] == 0 -> copy(take = text(p, 4))
            p.size >= 2 && p[0] > 0 -> copy(take = take.orEmpty() + text(p, 1))
            else -> this
        }
        0xD4 -> if (p.size < 2) this else copy(popup = text(p, 2).ifEmpty { null })
        0xDE -> copy(popup = null)
        0xBB -> text(p, 0).takeIf { "F8" in it || "F6" in it }?.let { copy(product = it) } ?: this
        0xD3 -> copy(firmware = text(p, 0))
        else -> this
    }
}

private fun RecorderState.reduceParameter(p: IntArray): RecorderState {
    fun wide(at: Int) = p[at] + (p[at + 1] shl 7)
    return when {
        p.isEmpty() -> this
        p[0] == 0x00 && p.size >= 17 -> copy(tracks = tracks.mapIndexed { i, t -> t.copy(trim = wide(1 + i * 2)) })
        p[0] == 0x01 && p.size >= 17 -> copy(tracks = tracks.mapIndexed { i, t -> t.copy(pan = wide(1 + i * 2)) })
        p[0] == 0x02 && p.size >= 15 -> copy(
            tracks = tracks.mapIndexed { i, t -> t.copy(fader = p[1 + i]) },
            outputs = List(3) { wide(9 + it * 2) },
        )
        p[0] == 0x03 && p.size >= 4 && p[1] in 0..7 -> with(Param.TRIM, p[1], wide(2))
        p[0] == 0x04 && p.size >= 4 && p[1] in 0..7 -> with(Param.PAN, p[1], wide(2))
        p[0] == 0x05 && p.size >= 3 && p[1] in 0..7 -> with(Param.FADER, p[1], p[2])
        // Home Screen names. A5 only carries short fixed labels, four to a packet.
        p[0] == 0x32 && p.size >= 3 && p[1] in 0..7 ->
            track(p[1]) { it.copy(name = text(p, 2).ifEmpty { "${p[1] + 1}" }) }
        p[0] == 0x05 && p.size >= 3 && p[1] in listOf(8, 10, 12) -> with(Param.OUTPUT, (p[1] - 8) / 2, p[2])
        else -> this
    }
}

/** `ss mm hL hH` starting at [at]; null when out of range, so a wrong layout shows nothing. */
private fun clock(p: IntArray, at: Int): String? {
    if (p.size < at + 4 || p[at] > 59 || p[at + 1] > 59) return null
    return "%02d:%02d:%02d".format(java.util.Locale.ROOT, p[at + 2] + (p[at + 3] shl 7), p[at + 1], p[at])
}

private fun text(p: IntArray, from: Int) =
    p.drop(from).takeWhile { it in 0x20..0x7E }.joinToString("") { it.toChar().toString() }.trim()
