package io.github.f8ncontrol

import android.content.Context
import android.media.midi.*
import android.os.Handler
import android.os.Looper
import io.github.f8ncontrol.core.SmcParser
import io.github.f8ncontrol.core.SurfaceEvent
import io.github.f8ncontrol.core.isSmcMixer
import io.github.f8ncontrol.core.mixerCandidates
import java.io.IOException

/** Finds the SMC-Mixer and exchanges MIDI with it. Callbacks arrive on the main thread. */
class UsbMixer(
    context: Context,
    private val log: (String) -> Unit,
    private val onConnected: (name: String?) -> Unit,
    private val onEvent: (SurfaceEvent) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private val manager: MidiManager? = context.getSystemService(MidiManager::class.java)
    private var info: MidiDeviceInfo? = null
    private var device: MidiDevice? = null
    private var toMixer: MidiInputPort? = null
    private var fromMixer: MidiOutputPort? = null
    /** Devices that could not be used in this search. */
    private val failed = mutableSetOf<Int>()

    private val deviceCallback = object : MidiManager.DeviceCallback() {
        override fun onDeviceAdded(d: MidiDeviceInfo) { log("added ${describe(d)}"); openNext() }
        override fun onDeviceRemoved(d: MidiDeviceInfo) {
            log("removed ${describe(d)}")
            failed -= d.id
            if (d.id == info?.id) { close(); onConnected(null); openNext() }
        }
    }

    fun start() {
        manager?.registerDeviceCallback(deviceCallback, main)
        search()
    }

    fun stop() {
        manager?.unregisterDeviceCallback(deviceCallback)
        close()
    }

    /** Tries again and says what was found. */
    fun search(): String {
        if (manager == null) return "This phone has no MIDI support.".also(log)
        failed.clear()
        val found = devices()
        log("search: ${found.size} device(s) ${found.joinToString { describe(it) }}")
        if (device == null) { info = null; openNext() }
        return if (found.isEmpty()) "Android reports no MIDI device to this app. Close other music apps, then unplug the mixer and plug it in again."
        else "Found ${found.joinToString { name(it) }}. Connecting."
    }

    @Suppress("DEPRECATION") // The replacement needs Android 13.
    private fun devices() = manager?.devices.orEmpty()
        .filter { it.type != MidiDeviceInfo.TYPE_VIRTUAL && it.outputPortCount > 0 }

    private fun property(d: MidiDeviceInfo, key: String) = d.properties.getString(key).orEmpty()
    private fun name(d: MidiDeviceInfo) = property(d, MidiDeviceInfo.PROPERTY_PRODUCT)
        .ifEmpty { property(d, MidiDeviceInfo.PROPERTY_NAME) }.ifEmpty { "MIDI device" }

    private fun describe(d: MidiDeviceInfo) = "[${d.id} type=${d.type} in=${d.inputPortCount} out=${d.outputPortCount} " +
        "name='${property(d, MidiDeviceInfo.PROPERTY_NAME)}' product='${property(d, MidiDeviceInfo.PROPERTY_PRODUCT)}' " +
        "ports=${d.ports.joinToString("|") { it.name.orEmpty() }}]"

    private fun openNext() {
        if (info != null) return
        val all = devices()
        val names = all.map { "${property(it, MidiDeviceInfo.PROPERTY_NAME)} ${name(it)} ${it.ports.joinToString(" ") { p -> p.name.orEmpty() }}" }
        val next = mixerCandidates(names).map(all::get).firstOrNull { it.id !in failed } ?: return
        info = next
        try {
            manager?.openDevice(next, { opened(next, it) }, main)
        } catch (e: RuntimeException) { // for example a missing permission for a Bluetooth device
            fail(next, e.toString())
        }
    }

    private fun fail(d: MidiDeviceInfo, reason: String) {
        log("cannot use ${describe(d)}: $reason")
        failed += d.id
        close()
        openNext()
    }

    private fun opened(d: MidiDeviceInfo, result: MidiDevice?) {
        if (info?.id != d.id || device != null) { result?.close(); return }
        if (result == null) return fail(d, "Android could not open it")
        device = result
        // The mixer repeats every message on both of its ports, so listen to one only.
        val source = result.openOutputPort(0) ?: return fail(d, "could not open its output port")
        fromMixer = source
        // An input port has one owner. Another app may hold the first, and either one works.
        toMixer = (0 until d.inputPortCount).firstNotNullOfOrNull { result.openInputPort(it) }
        val parser = SmcParser()
        source.connect(object : MidiReceiver() {
            override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
                val events = parser.feed(msg, offset, count)
                if (events.isNotEmpty()) main.post { if (device === result) events.forEach(onEvent) }
            }
        })
        log("connected ${describe(d)} lights=${toMixer != null}")
        onConnected(if (isSmcMixer(name(d))) "SMC-Mixer" else name(d))
    }

    fun send(message: ByteArray) {
        try { toMixer?.send(message, 0, message.size) } catch (_: IOException) { /* unplugged; the callback follows */ }
    }

    private fun close() {
        listOf(fromMixer, toMixer, device).forEach { try { it?.close() } catch (_: IOException) {} }
        fromMixer = null; toMixer = null; device = null; info = null
    }
}
