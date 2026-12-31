package io.github.f8ncontrol.core

/** Mixer parameters whose wire format is documented for the F8n Pro. */
enum class Param(val max: Int) {
    TRIM(65),
    PAN(200),
    FADER(121),
    /** Channel: 0 = L/R, 1 = MAIN, 2 = SUB. */
    OUTPUT(121),
}

enum class Key(val code: Int) { REC(0), PLAY(1), STOP(2) }

object ZoomProtocol {
    const val SERVICE = "70bcfdf1-3600-185b-d562-b64c851dc87d"
    const val NOTIFY = "69abc935-4eb8-982e-6e55-b812ef754bbf"
    const val WRITE = "22eb6fbe-75e4-c334-f1ce-73b59c6847e0"
    const val FLOW = "064131ea-592c-3ad9-4f8f-71db1b192828"

    /** The manual gives L100 - Center - R100, which is 0..200 in two 7-bit bytes. */
    const val PAN_CENTRE = 100
    const val HANDSHAKE_GAP_MS = 30L

    /** Must answer every notification, otherwise the recorder stops sending. */
    val ACK = Frame.of(0x80, 0x00)

    private val VERSION = Frame(0xD1, IntArray(18).also { p -> "2.3.1".forEachIndexed { i, c -> p[i] = c.code } })

    /** Session start as observed between Zoom's app and an F8n Pro. */
    val HANDSHAKE: List<Frame> = listOf(
        VERSION,
        Frame.of(0xB6), Frame.of(0xBA), VERSION, Frame.of(0xD2),
        Frame.of(0xA7), // request dump of all parameters
        Frame.of(0x91), Frame.of(0x93),
        Frame.of(0x95, 0), Frame.of(0x95, 1),
        Frame.of(0x97, 0), Frame.of(0x97, 1),
        Frame.of(0x99, 0), Frame.of(0x99, 1),
        Frame.of(0x9B), Frame.of(0x9D), Frame.of(0xC5), Frame.of(0xCE), Frame.of(0xC8),
        Frame.of(0xAB), Frame.of(0xAE),
        Frame.of(0x8A, 1), Frame.of(0x8B, 1), Frame.of(0x8C, 1), Frame.of(0x8D, 1),
        Frame.of(0x8E, 1), Frame.of(0x8F, 1), Frame.of(0x90, 1),
        Frame.of(0xE0, 0x00, 0), Frame.of(0xE0, 0x01, 0), Frame.of(0xE0, 0x02, 0),
        Frame.of(0xE0, 0x41, 0), Frame.of(0xE0, 0x69, 0), Frame.of(0xE0, 0x78, 0),
        Frame.of(0xE0, 0x14, 1), Frame.of(0xE8, 0x15, 1), Frame.of(0xE0, 0x17, 1),
        Frame.of(0xE0, 0x18, 1),
        Frame.of(0xCA),
    )

    fun set(param: Param, channel: Int, value: Int): Frame {
        require(channel in 0 until if (param == Param.OUTPUT) 3 else 8) { "channel $channel" }
        val v = value.coerceIn(0, param.max)
        return when (param) {
            Param.TRIM -> Frame.of(0xA1, 0x03, channel, v and 0x7F, v shr 7)
            Param.PAN -> Frame.of(0xA1, 0x04, channel, v and 0x7F, v shr 7)
            Param.FADER -> Frame.of(0xA1, 0x05, channel, v)
            Param.OUTPUT -> Frame.of(0xA1, 0x05, 8 + channel * 2, v)
        }
    }

    /** Key code that toggles arming. Track 6 (0x11) was captured from Zoom's app, the others follow from it. */
    fun armKey(track: Int): Int { require(track in 0..7); return 0x0C + track }

    /** A button press as Zoom's app sends it: down, then up about 35 ms later. */
    fun keyPress(code: Int) = listOf(Frame.of(0xA2, code), Frame.of(0xA3, code))

    fun panLabel(v: Int) = when {
        v < PAN_CENTRE -> "L${PAN_CENTRE - v}"
        v > PAN_CENTRE -> "R${v - PAN_CENTRE}"
        else -> "C"
    }

    /** Microphone input scale; line inputs use a different offset. */
    fun trimLabel(v: Int) = "+${v + 10}"

    fun outputLabel(v: Int) = if (v == 0) "Mute" else "%+.1f".format(java.util.Locale.ROOT, -48.0 + (v - 1) * 0.5)
}
