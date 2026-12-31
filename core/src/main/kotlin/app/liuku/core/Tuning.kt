package app.liuku.core

/** Every threshold that is a starting value, in one place. Calibrate the link values with a walk test. */
object Tuning {
    const val RSSI_WINDOW_MS = 3000L
    const val RSSI_WEAK = -70
    const val RSSI_CRITICAL = -80
    const val GAP_WEAK_MS = 500L
    const val GAP_CRITICAL_MS = 1000L
    /** The F8n Pro was never silent for more than 1 s during the first test. */
    const val GAP_LOST_MS = 3000L
    /** To improve, the signal must be this much above the limit for this long. */
    const val IMPROVE_DB = 5
    const val IMPROVE_MS = 3000L

    /** After this long without an answer, the screen says that REC or STOP is waiting. */
    const val WAIT_MS = 100L
    const val REC_CONFIRM_MS = 1500L
    /** Longer than for REC: a stop may only show as a counter that stands still. */
    const val STOP_CONFIRM_MS = 3000L
    /** 0 stops at the touch. */
    val STOP_HOLD_MS = listOf(0, 500, 1000, 2000)
    const val STOP_HOLD_DEFAULT = 500
    const val FALSE_TAKE_HOLD_MS = 3000

    /** Meter level that counts as signal, and how long a channel then stays "with signal". */
    const val SIGNAL_LEVEL = 25
    const val SIGNAL_HOLD_MS = 3000L
    /** "Mark now" goes this far back, in seconds, as it takes a moment to react. */
    const val REACTION_S = 2.0
}
