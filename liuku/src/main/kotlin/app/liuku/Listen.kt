package app.liuku

import androidx.compose.runtime.*
import app.liuku.core.*

/** Set up as a mailbox of its own. Reports are the only thing that should come there. */
const val LISTENING_MAIL = "listening@liuku.app"

/** The listening mode: helps us to learn recorders that the app does not know. It never sends a command. */
class Listen(private val ear: Ear, about: String, private val now: () -> Long) : Ear.Events {
    sealed interface At {
        data class Start(val problem: Int? = null) : At
        data object Searching : At
        data object Opening : At
        data class Doing(val step: ListenStep) : At
        /** [lost]: contact ended before the last step. */
        data class Ready(val lost: Boolean) : At
    }
    data class Found(val address: String, val name: String)

    var at by mutableStateOf<At>(At.Start()); private set
    var found by mutableStateOf(emptyList<Found>()); private set
    var messages by mutableIntStateOf(0); private set
    var words by mutableStateOf("")
    /** The whole report is shown. */
    var reading by mutableStateOf(false)
    /** Seconds since this step began. */
    var seconds by mutableIntStateOf(0); private set
    private val session = Listening(about)
    private val facts = HashMap<String, List<String>>()
    private var since = 0L

    /** Set by the activity, which must ask for permission first, and opens other apps. */
    var permit: (() -> Unit) -> Unit = { it() }
    var mail: (subject: String, report: String) -> Unit = { _, _ -> }
    var share: (report: String) -> Unit = {}

    val name get() = session.name
    val report get() = session.report(words)

    fun search() = permit {
        val p = ear.problem(); if (p != null) at = At.Start(p) else { found = emptyList(); facts.clear(); at = At.Searching; since = now(); ear.search() }
    }
    fun denied() { at = At.Start(R.string.no_permission) }
    fun choose(f: Found) {
        session.begin(now(), f.name); facts[f.address].orEmpty().forEach(session::fact); messages = 0; words = ""
        at = At.Opening; since = now(); ear.open(f.address)
    }
    /** The tester did what was asked, or could not. */
    fun next(done: Boolean) {
        val step = (at as? At.Doing)?.step ?: return
        session.event(now(), if (done) step.english else "${step.name}: not possible")
        val following = ListenStep.entries.getOrNull(step.ordinal + 1)
        since = now(); seconds = 0
        if (following != null) at = At.Doing(following) else finish()
    }
    fun finish() { session.event(now(), "the app stopped listening"); ear.close(); at = At.Ready(false) }
    fun close() { ear.close(); at = At.Start(); reading = false; found = emptyList() }
    fun sendMail() = mail("Liuku listening report: ${session.name}", report)
    fun shareReport() = share(report)

    /** Called about 20 times a second. */
    fun tick() {
        messages = session.messages
        seconds = ((now() - since) / 1000).toInt()
        if (at == At.Opening && seconds >= 30) { ear.close(); at = At.Start(R.string.connect_failed) }
    }

    override fun found(address: String, name: String, facts: List<String>) {
        if (at != At.Searching) return
        this.facts[address] = (this.facts[address].orEmpty() + facts).distinct()
        if (found.none { it.address == address }) found += Found(address, name)
    }
    override fun noSearch() { if (at == At.Searching) at = At.Start(ear.problem() ?: R.string.scan_failed) }
    override fun fact(text: String) = session.fact(text)
    override fun listening() { if (at == At.Opening) { session.event(now(), "listening"); since = now(); seconds = 0; at = At.Doing(ListenStep.QUIET) } }
    override fun heard(source: String, bytes: ByteArray) = session.heard(now(), source, bytes)
    override fun gone(reason: String) {
        if (at is At.Doing) { session.event(now(), reason); at = At.Ready(true) } else if (at == At.Opening) at = At.Start(R.string.connect_failed)
    }
}
