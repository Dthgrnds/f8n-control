package app.liuku

import android.content.Context
import android.util.AtomicFile
import app.liuku.core.TakeStore
import java.io.File

/** One small file for each take, so a crash can hurt one at most. The user's own notes: never sent anywhere by the app. */
class TakeFiles(context: Context) : TakeStore {
    private val folder = File(context.filesDir, "takes").apply { mkdirs() }

    /** The latest ones; older files stay on the phone. */
    override fun load() = folder.listFiles { f -> f.name.endsWith(".txt") }.orEmpty().sortedBy { it.name }.takeLast(300)
        .mapNotNull { runCatching { AtomicFile(it).readFully().toString(Charsets.UTF_8) }.getOrNull() }

    override fun save(id: Long, text: String) {
        val f = AtomicFile(File(folder, "%015d.txt".format(java.util.Locale.ROOT, id)))
        val out = runCatching { f.startWrite() }.getOrNull() ?: return
        runCatching { out.write(text.toByteArray()); f.finishWrite(out) }.onFailure { f.failWrite(out) }
    }
}
