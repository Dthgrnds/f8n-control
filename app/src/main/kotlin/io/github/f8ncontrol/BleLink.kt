package io.github.f8ncontrol

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import io.github.f8ncontrol.core.*
import java.util.UUID

/** Bluetooth LE connection to the recorder. Everything runs on the main thread. */
@SuppressLint("MissingPermission") // The activity asks for permission before calling in.
class BleLink(private val context: Context, private val listener: Listener) {
    interface Listener {
        fun onFound(device: BluetoothDevice, name: String)
        fun onScanFailed(message: String)
        fun onFrame(frame: Frame)
        fun onHandshakeSent()
        /** [error] is null after a requested disconnect. */
        fun onClosed(error: String?)
        fun onLog(direction: String, text: String)
    }

    private val main = Handler(Looper.getMainLooper())
    private val adapter get() = context.getSystemService(BluetoothManager::class.java)?.adapter
    private var scanner: BluetoothLeScanner? = null
    private var gatt: BluetoothGatt? = null
    private var write: BluetoothGattCharacteristic? = null
    private val parser = FrameParser()

    private var acks = 0
    private val commands = ArrayDeque<Frame>()
    /** Latest value per control, so fast fader moves never queue up. */
    private val parameters = LinkedHashMap<Pair<Param, Int>, Frame>()
    private var handshakeLeft = 0
    private var busy = false
    private var nextWriteAt = 0L
    private var lastReceived = 0L

    val bluetoothOn get() = adapter?.isEnabled == true

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(type: Int, result: ScanResult) {
            val name = result.scanRecord?.deviceName ?: result.device.name
            val ours = result.scanRecord?.serviceUuids?.any { it.uuid == SERVICE } == true
            val named = name?.contains("F8", true) == true || name?.contains("ZOOM", true) == true
            if (ours || named) listener.onFound(result.device, name ?: "Zoom recorder")
        }
        override fun onScanFailed(errorCode: Int) = listener.onScanFailed("Bluetooth scan failed (code $errorCode).")
    }

    fun startScan() {
        stopScan()
        val s = adapter?.bluetoothLeScanner ?: return listener.onScanFailed("Bluetooth is off.")
        scanner = s
        s.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), scanCallback)
    }

    fun stopScan() {
        if (bluetoothOn) scanner?.stopScan(scanCallback)
        scanner = null
    }

    fun connect(device: BluetoothDevice) {
        stopScan()
        close(null, notify = false)
        lastReceived = SystemClock.uptimeMillis()
        gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE,
            BluetoothDevice.PHY_LE_1M_MASK, main)
        if (gatt == null) return listener.onClosed("Could not open a Bluetooth connection.")
        main.postDelayed(watchdog, 1000)
    }

    fun disconnect() = close(null, notify = true)

    fun set(param: Param, channel: Int, value: Int) {
        parameters[param to channel] = ZoomProtocol.set(param, channel, value)
        pump()
    }

    /** The gap between commands also separates key down from key up. */
    fun key(code: Int) {
        if (write == null) return
        commands += ZoomProtocol.keyPress(code)
        pump()
    }

    private fun close(error: String?, notify: Boolean) {
        val g = gatt
        gatt = null
        write = null
        main.removeCallbacks(watchdog)
        main.removeCallbacks(pumpLater)
        acks = 0; commands.clear(); parameters.clear(); busy = false; handshakeLeft = 0; nextWriteAt = 0
        parser.reset()
        g?.disconnect()
        g?.close()
        if (notify && g != null) listener.onClosed(error)
    }

    private val watchdog = object : Runnable {
        override fun run() {
            val limit = if (write == null) 15_000 else 5_000
            if (SystemClock.uptimeMillis() - lastReceived > limit) close("The recorder stopped responding.", true)
            else main.postDelayed(this, 1000)
        }
    }

    private val pumpLater = Runnable { pump() }

    private fun pump() {
        val g = gatt ?: return
        val c = write ?: return
        if (busy) return
        val now = SystemClock.uptimeMillis()
        val isAck = acks > 0
        if (!isAck && now < nextWriteAt) {
            main.removeCallbacks(pumpLater)
            main.postDelayed(pumpLater, nextWriteAt - now)
            return
        }
        val key = if (isAck || commands.isNotEmpty()) null else parameters.keys.firstOrNull() ?: return
        val frame = when {
            isAck -> ZoomProtocol.ACK
            key == null -> commands.first()
            else -> parameters.getValue(key)
        }
        if (!send(g, c, frame.toBytes())) {
            main.removeCallbacks(pumpLater)
            main.postDelayed(pumpLater, 10)
            return
        }
        busy = true
        if (isAck) { acks--; return }
        listener.onLog("TX", frame.toString())
        if (key != null) {
            parameters.remove(key)
            nextWriteAt = now + 15
        } else {
            commands.removeFirst()
            nextWriteAt = now + ZoomProtocol.HANDSHAKE_GAP_MS
            if (handshakeLeft > 0 && --handshakeLeft == 0) listener.onHandshakeSent()
        }
    }

    private fun send(g: BluetoothGatt, c: BluetoothGattCharacteristic, bytes: ByteArray): Boolean =
        if (Build.VERSION.SDK_INT >= 33) {
            g.writeCharacteristic(c, bytes, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE) == BluetoothStatusCodes.SUCCESS
        } else @Suppress("DEPRECATION") {
            c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            c.value = bytes
            g.writeCharacteristic(c)
        }

    private fun subscribe(g: BluetoothGatt, c: BluetoothGattCharacteristic): Boolean {
        val d = c.getDescriptor(CCCD) ?: return false
        if (!g.setCharacteristicNotification(c, true)) return false
        val v = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        return if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(d, v) == BluetoothStatusCodes.SUCCESS
        else @Suppress("DEPRECATION") { d.value = v; g.writeDescriptor(d) }
    }

    private fun startHandshake(g: BluetoothGatt) {
        lastReceived = SystemClock.uptimeMillis()
        write = g.getService(SERVICE).getCharacteristic(WRITE)
        commands += ZoomProtocol.HANDSHAKE
        handshakeLeft = ZoomProtocol.HANDSHAKE.size
        pump()
    }

    private fun received(c: BluetoothGattCharacteristic, value: ByteArray) {
        lastReceived = SystemClock.uptimeMillis()
        if (c.uuid != NOTIFY) return listener.onLog("FLOW", value.hex())
        listener.onLog("RX", value.hex())
        acks++
        pump()
        parser.feed(value).forEach(listener::onFrame)
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (g !== gatt) return
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
                if (!g.discoverServices()) close("Could not read the recorder's services.", true)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                close("Connection lost (code $status).", true)
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (g !== gatt) return
            g.services.forEach { s ->
                listener.onLog("GATT", "${s.uuid}: ${s.characteristics.joinToString { "${it.uuid}/${it.properties}" }}")
            }
            val service = g.getService(SERVICE)
            val notify = service?.getCharacteristic(NOTIFY)
            if (notify == null || service.getCharacteristic(WRITE) == null)
                return close("This device does not offer the F8n Pro control service.", true)
            if (!subscribe(g, notify)) close("Could not subscribe to the recorder.", true)
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            if (g !== gatt) return
            if (d.characteristic.uuid == NOTIFY) {
                if (status != BluetoothGatt.GATT_SUCCESS) return close("Subscribing failed (code $status).", true)
                val flow = g.getService(SERVICE)?.getCharacteristic(FLOW)
                if (flow != null && subscribe(g, flow)) return // continue when this one is written
            }
            startHandshake(g)
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            if (g !== gatt) return
            busy = false
            pump()
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            if (g === gatt) received(c, value)
        }

        @Deprecated("Used before Android 13")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 33 && g === gatt) received(c, c.value.copyOf())
        }
    }

    private companion object {
        val SERVICE: UUID = UUID.fromString(ZoomProtocol.SERVICE)
        val NOTIFY: UUID = UUID.fromString(ZoomProtocol.NOTIFY)
        val WRITE: UUID = UUID.fromString(ZoomProtocol.WRITE)
        val FLOW: UUID = UUID.fromString(ZoomProtocol.FLOW)
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
