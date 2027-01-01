package app.liuku.core

/** What REC and STOP mean for one recorder. */
enum class Follow {
    /** Starts and stops with the others. */
    REC,
    /** Is started once and left running. REC and STOP then only mark the take in it. */
    ROLLS,
}

/** What is known about one recorder just now. Only ROLLING is a proof that sound is saved. */
enum class Roll {
    STOPPED,
    /** REC is pressed, or waits for its turn. */
    STARTING,
    ROLLING,
    /** REC was sent once and nothing happened. It is never sent again by itself. */
    NOT_CONFIRMED,
    /** No contact, or the state has not been told yet. */
    UNKNOWN,
    /** The same, but it was recording when it was last heard, and most likely still is. */
    MAY_BE_RECORDING,
}

class Member(val label: String, val session: Session, var follow: Follow = Follow.REC) {
    var roll = Roll.UNKNOWN; internal set
    internal var heardRecording = false
}

/** A take across all recorders. [marks]: where it begins in the recorders that roll all the time, in seconds of their own counter. */
data class SharedTake(val number: Int, val started: Set<String>, val marks: Map<String, Int>)

/**
 * Several recorders with one REC button. Each has its own [Session], so nothing that happens to one can reach another.
 * The first is the main recorder, whose channels the mixer's faders belong to.
 *
 * REC goes to the main recorder first and to the others when it has answered, or has not answered in time: a main recorder
 * without a card must not keep the actors' recorders from starting. What is missing is shown, as in "3 of 4 rolling".
 */
class Crew(val members: List<Member>) {
    val main get() = members.first()
    private var now = 0L
    private val waiting = ArrayList<Member>()
    var take: SharedTake? = null; private set
    private var number = 0

    val rolling get() = members.count { it.roll == Roll.ROLLING }
    /** The slate may say so only when every recorder has confirmed. */
    val allRolling get() = rolling == members.size

    fun poll(now: Long) {
        this.now = now
        members.forEach { it.session.poll(now) }
        if (waiting.isNotEmpty() && main.session.view.let { it.recording || it.lost || it.rec == Answer.MISSING }) {
            val next = waiting.toList(); waiting.clear()
            next.forEach { it.session.rec() }
        }
        members.forEach(::judge)
        // Nobody started, or all were stopped by hand: the take is over, and REC is ready again. Nothing is sent.
        val following = members.filter { it.follow == Follow.REC }
        if (following.isNotEmpty() && following.none { it.roll == Roll.STARTING || it.roll == Roll.ROLLING || it.roll == Roll.MAY_BE_RECORDING || it.session.view.paused }) take = null
        take = take?.let { t -> t.copy(started = t.started + members.filter { it.follow == Follow.REC && it.roll == Roll.ROLLING }.map { it.label }) }
    }

    private fun judge(m: Member) {
        val v = m.session.view; val r = v.recorder.device.rolling
        if (r != null) m.heardRecording = r == Rolling.RECORDING
        m.roll = when {
            r == null -> if (m.heardRecording) Roll.MAY_BE_RECORDING else Roll.UNKNOWN
            r == Rolling.RECORDING -> Roll.ROLLING
            m in waiting || v.rec.pending -> Roll.STARTING
            v.rec == Answer.MISSING -> Roll.NOT_CONFIRMED
            else -> Roll.STOPPED
        }
    }

    /** Starts a take. [Session.rec] sends nothing to a recorder that is not known to stand still, which matters if its REC is a toggle. */
    fun rec() {
        if (take != null) return
        val rolls = members.filter { it.follow == Follow.ROLLS && it.roll == Roll.ROLLING }
        take = SharedTake(++number, emptySet(), rolls.mapNotNull { m -> m.session.view.recorder.elapsedSeconds?.let { m.label to it } }.toMap())
        val (first, others) = members.filter { it.follow == Follow.REC }.partition { it === main }
        first.forEach { it.session.rec() }
        if (first.isEmpty()) others.forEach { it.session.rec() } else waiting += others
        members.forEach(::judge)
    }

    /** Ends the take, and the recordings that belong to it. Recorders still waiting for their turn never start. */
    fun stop() {
        waiting.clear(); take = null
        members.filter { it.follow == Follow.REC }.forEach { it.session.stop() }
        members.forEach(::judge)
    }

    /** For a recorder that rolls all the time, or one that did not start with the others. Never done automatically. */
    fun start(m: Member) { m.session.rec(); judge(m) }
    fun end(m: Member) { m.session.stop(); judge(m) }
}
