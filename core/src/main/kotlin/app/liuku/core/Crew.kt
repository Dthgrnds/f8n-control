package app.liuku.core

/** What REC and STOP mean for one recorder. */
enum class Follow {
    /** Starts and stops with the others. */
    REC,
    /** Is started once and left running. REC and STOP then only mark the take in it. */
    ROLLS,
}

/** What is known about one recorder just now. */
enum class Roll {
    STOPPED,
    /** REC is pressed, or waits for its turn. */
    STARTING,
    ROLLING,
    /** The recording is open, but no sound is saved. */
    PAUSED,
    /** STOP is pressed. It still records. */
    STOPPING,
    /** STOP was sent once, and it still records. */
    NOT_STOPPED,
    /** REC was sent once and nothing happened. It is never sent again by itself. */
    NOT_CONFIRMED,
    /** No contact, or the state has not been told yet. */
    UNKNOWN,
    /** The same, but it was recording when it was last heard, and most likely still is. */
    MAY_BE_RECORDING;
    /** The recorder itself says that it saves sound. */
    val recording get() = this == ROLLING || this == STOPPING || this == NOT_STOPPED
}

/** [key] is what the app knows it by, such as its address. [label] is the letter that the user sees, or the model for the main recorder. */
class Member(var label: String, val session: Session, var follow: Follow = Follow.REC, val key: String = "", var name: String = "") {
    var roll = Roll.UNKNOWN; internal set
    internal var heardRecording = false
    /** STOP was pressed since it was last known to stand still, so what it does without contact is not part of a take. */
    internal var released = false
}

/** A take across all recorders. [marks]: where it begins in the recorders that roll all the time, in seconds of their own counter. */
data class SharedTake(val number: Int, val at: Long, val started: Set<String>, val marks: Map<String, Int>)

/** What one recorder has of a take. */
data class Part(val label: String, val has: Has, val from: Int? = null) {
    enum class Has { RECORDED, MISSING,
        /** It recorded, and contact was gone when the take ended. */
        LOST }
}

/** One recorder as the screens see it. */
data class MemberView(val key: String, val label: String, val name: String, val model: String, val follow: Follow, val roll: Roll, val view: View) {
    val lost get() = roll == Roll.UNKNOWN || roll == Roll.MAY_BE_RECORDING
    /** The strongest of its channels; of the armed ones, if it can arm. */
    val meter get() = view.recorder.channels.filter { it.armed != false }.mapNotNull { it.meter }.maxOrNull()
}

/** All recorders as the screens see them. */
data class CrewView(val members: List<MemberView> = emptyList(), val running: Boolean = false, val canRec: Boolean = false, val canStop: Boolean = false) {
    val several get() = members.size > 1
    val rolling get() = members.count { it.roll.recording }
    val all get() = several && rolling == members.size
    val starting get() = members.filter { it.roll == Roll.STARTING }
    val failed get() = members.filter { it.roll == Roll.NOT_CONFIRMED }
    val missing get() = members.filter { !it.roll.recording }
}

/**
 * Several recorders with one REC button. Each has its own [Session], so nothing that happens to one can reach another.
 * The first is the main recorder, whose channels the mixer's faders belong to.
 *
 * REC goes to the main recorder first and to the others when it has answered, or has not answered in time: a main recorder
 * without a card must not keep the actors' recorders from starting. What is missing is shown, as in "3 of 4 rolling".
 */
class Crew(members: List<Member>) {
    var members = members; private set
    val main get() = members.first()
    private var now = 0L
    private val waiting = ArrayList<Member>()
    /** STOP was pressed while these had got REC but not answered. They are stopped once, as soon as they say that they record. */
    private val late = HashMap<Member, Long>()
    var take: SharedTake? = null; private set
    private var number = 0

    private val following get() = members.filter { it.follow == Follow.REC }
    val rolling get() = members.count { it.roll.recording }
    /** The slate may say so only when every recorder has confirmed. */
    val allRolling get() = rolling == members.size
    /** Somebody records, as far as is known. One that has lost contact counts only until STOP: after that nobody can know. */
    val running get() = following.any { it.roll.recording || it.roll == Roll.PAUSED || it.roll == Roll.MAY_BE_RECORDING && !it.released }

    /** Recorders may come and go between takes. */
    fun gather(next: List<Member>) { members = next; waiting.retainAll(next); late.keys.retainAll(next); members.forEach(::judge) }

    fun poll(now: Long) {
        this.now = now
        members.forEach { it.session.poll(now) }
        if (waiting.isNotEmpty() && main.session.view.let { it.recording || it.lost || it.rec == Answer.MISSING }) {
            val next = waiting.toList(); waiting.clear()
            next.forEach { it.session.rec() }
        }
        late.entries.removeAll { (m, at) -> val on = m.session.view.recording; if (on) m.session.stop(); on || now - at > LATE_MS }
        members.forEach(::judge)
        // Nobody started, or all were stopped by hand: the take is over, and REC is ready again. Nothing is sent.
        if (take != null && !running && following.none { it.roll == Roll.STARTING }) take = null
        take = take?.let { t -> t.copy(started = t.started + following.filter { it.roll.recording }.map { it.label }) }
    }

    private fun judge(m: Member) {
        val v = m.session.view; val r = v.recorder.device.rolling
        if (r != null) m.heardRecording = r == Rolling.RECORDING || r == Rolling.PAUSED
        if (r == Rolling.STOPPED) m.released = false
        m.roll = when {
            r == null -> if (m.heardRecording) Roll.MAY_BE_RECORDING else Roll.UNKNOWN
            r == Rolling.PAUSED -> Roll.PAUSED
            r == Rolling.RECORDING -> if (v.stop.pending) Roll.STOPPING else if (v.stop == Answer.MISSING) Roll.NOT_STOPPED else Roll.ROLLING
            m in waiting || v.rec.pending -> Roll.STARTING
            v.rec == Answer.MISSING -> Roll.NOT_CONFIRMED
            else -> Roll.STOPPED
        }
    }

    /** A recorder that has not obeyed STOP must be dealt with first. */
    val canRec get() = take == null && following.none { it.roll == Roll.STOPPING || it.roll == Roll.NOT_STOPPED || it.roll == Roll.STARTING } && following.any { it.session.view.canRec }
    val canStop get() = take != null || running || main.session.view.canStop

    /** Starts a take. [Session.rec] sends nothing to a recorder that is not known to stand still, which matters if its REC is a toggle. */
    fun rec() {
        if (!canRec) return
        late.clear()
        val rolls = members.filter { it.follow == Follow.ROLLS && it.roll == Roll.ROLLING }
        take = SharedTake(++number, now, emptySet(), rolls.mapNotNull { m -> m.session.view.recorder.elapsedSeconds?.let { m.label to it } }.toMap())
        val (first, others) = following.partition { it === main }
        first.forEach { it.session.rec() }
        if (first.isEmpty()) others.forEach { it.session.rec() } else waiting += others.filter { it.session.view.canRec }
        members.forEach(::judge)
    }

    /** Ends the take, and the recordings that belong to it. Recorders still waiting for their turn never start. */
    fun stop() {
        waiting.clear(); take = null
        following.forEach { if (it.session.view.rec.pending) late[it] = now; it.session.forget(); it.session.stop(); it.released = true }
        members.forEach(::judge)
    }

    /** For a recorder that rolls all the time, or one that did not start with the others. Never done automatically. */
    fun start(m: Member) { late.remove(m); m.session.rec(); judge(m) }
    fun end(m: Member) { m.session.stop(); judge(m) }

    /** Who has the take that runs now. */
    fun parts(): List<Part> = take?.let { t -> members.map { m ->
        if (m.follow == Follow.ROLLS) t.marks[m.label].let { Part(m.label, if (it == null) Part.Has.MISSING else if (m.roll == Roll.MAY_BE_RECORDING) Part.Has.LOST else Part.Has.RECORDED, it) }
        else Part(m.label, if (m.label !in t.started) Part.Has.MISSING else if (m.roll == Roll.MAY_BE_RECORDING) Part.Has.LOST else Part.Has.RECORDED)
    } }.orEmpty()

    fun view() = CrewView(members.map { MemberView(it.key, it.label, it.name, it.session.driver.name, it.follow, it.roll, it.session.view) }, running, canRec, canStop)

    private companion object { const val LATE_MS = 5000L }
}
