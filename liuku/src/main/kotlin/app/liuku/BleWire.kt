package app.liuku

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.os.*
import app.liuku.core.Wire
import io.github.f8ncontrol.core.ZoomProtocol
import java.util.UUID

/** Android throws if Bluetooth is turned off at the same moment, instead of answering false. Null then. */
internal inline fun <T> radio(f: () -> T): T? = try { f() } catch (e: RuntimeException) { android.util.Log.w("radio", e); null }

/** The Bluetooth radio: finds recorders and carries bytes. One operation at a time, all on the main thread. */
@SuppressLint("MissingPermission") // The activity asks for permission before calling in.
class BleWire(private val context: Context, private val events: Events) : Wire {
    interface Events {
        fun onFound(address: String, name: String)
        fun onScanFailed()
        fun onOpen()
        fun onBytes(bytes: ByteArray)
        /** The radio can take more. */
        fun onReady()
        fun onClosed(reason: String)
        fun onNote(text: String)
    }

    private val main = Handler(Looper.getMainLooper())
    private val adapter get() = context.getSystemService(BluetoothManager::class.java)?.adapter
    private var scanner: BluetoothLeScanner? = null
    private var gatt: BluetoothGatt? = null
    private var target: BluetoothGattCharacteristic? = null
    private var busy = false
    private var found: BluetoothGattCharacteristic? = null
    /** Written with an answer, if the recorder allows nothing else. */
    private var answered = false
    /** The link goes through a BTA-1, which fits many recorders. */
    var throughAdapter = false; private set
    private var rssiAt = 0L
    private var openedAt = 0L
    override var rssi: Int? = null; private set

    val on get() = adapter?.isEnabled == true
    val scanning get() = scanner != null
    val linked get() = gatt != null

    private val scan = object : ScanCallback() {
        override fun onScanResult(type: Int, r: ScanResult) { if (scanner != null) events.onFound(r.device.address, r.scanRecord?.deviceName ?: r.device.name ?: "Zoom") }
        override fun onScanFailed(code: Int) { scanner = null; events.onScanFailed() }
    }

    fun find() {
        if (scanner != null) return
        val s = adapter?.bluetoothLeScanner ?: return events.onScanFailed()
        scanner = s
        val filters = SERVICES.map { ScanFilter.Builder().setServiceUuid(ParcelUuid(it.service)).build() } + listOf("F8n Pro", "F6").map { ScanFilter.Builder().setDeviceName(it).build() }
        radio { s.startScan(filters, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), scan) } ?: run { scanner = null; events.onScanFailed() }
    }

    fun stopFinding() { val s = scanner; scanner = null; if (on) radio { s?.stopScan(scan) } }

    fun open(address: String) {
        stopFinding(); drop()
        openedAt = SystemClock.elapsedRealtime()
        gatt = adapter?.getRemoteDevice(address)?.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE, BluetoothDevice.PHY_LE_1M_MASK, main)
        if (gatt == null) events.onClosed("no GATT")
    }

    /** Closes without telling anyone. Android needs a moment between disconnect and close. */
    fun drop() {
        val g = gatt ?: return
        gatt = null; target = null; found = null; busy = false; rssi = null
        radio { g.disconnect() }
        main.postDelayed({ radio { g.close() } }, 300)
    }

    private fun fail(reason: String) { if (gatt != null) { drop(); events.onClosed(reason) } }

    /** Called about 20 times a second. */
    fun tick(now: Long) {
        val g = gatt ?: return
        if (target == null) { if (now - openedAt > 15_000) fail("no answer"); return }
        if (!busy && now - rssiAt > 500) { rssiAt = now; busy = radio { g.readRemoteRssi() } ?: false }
    }

    override fun write(bytes: ByteArray): Boolean {
        val g = gatt ?: return false
        val c = target ?: return false
        if (busy) return false
        val type = if (answered) BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT else BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        val sent = radio {
            if (Build.VERSION.SDK_INT >= 33) g.writeCharacteristic(c, bytes, type) == BluetoothStatusCodes.SUCCESS
            else @Suppress("DEPRECATION") { c.writeType = type; c.value = bytes; g.writeCharacteristic(c) }
        }
        // Afterwards, as the driver is in the middle of sending.
        if (sent == null) main.post { if (g === gatt) fail("the radio is gone") }
        busy = sent == true
        return busy
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, state: Int) {
            if (g !== gatt) return
            if (state == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
                if (radio { g.discoverServices() } != true) fail("no services")
            } else fail("disconnected, code $status")
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (g !== gatt) return
            events.onNote("services " + g.services.joinToString { it.uuid.toString() })
            val v0 = SERVICES.firstOrNull { g.getService(it.service)?.getCharacteristic(it.write) != null }
            val notify = v0?.let { g.getService(it.service).getCharacteristic(it.notify) }; val d = notify?.getDescriptor(CCCD)
            if (d == null || !g.setCharacteristicNotification(notify, true)) return fail("not a known recorder")
            throughAdapter = v0 !== SERVICES[0]
            found = g.getService(v0.service).getCharacteristic(v0.write)
            val v = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            val sent = radio {
                if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(d, v) == BluetoothStatusCodes.SUCCESS
                else @Suppress("DEPRECATION") { d.value = v; g.writeDescriptor(d) }
            }
            if (sent != true) fail("could not subscribe")
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            if (g !== gatt) return
            if (status != BluetoothGatt.GATT_SUCCESS) return fail("could not subscribe, code $status")
            target = found
            answered = found?.let { it.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE == 0 } == true
            events.onNote("write " + if (answered) "with answer" else "without answer")
            busy = false
            events.onOpen()
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) { if (g === gatt) { busy = false; events.onReady() } }
        override fun onReadRemoteRssi(g: BluetoothGatt, value: Int, status: Int) { if (g === gatt) { if (status == BluetoothGatt.GATT_SUCCESS) rssi = value; busy = false; events.onReady() } }
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) { if (g === gatt) events.onBytes(value) }
        @Deprecated("Used before Android 13")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION") if (Build.VERSION.SDK_INT < 33 && g === gatt) events.onBytes(c.value.copyOf())
        }
    }

    private companion object {
        class Service(service: String, notify: String, write: String) { val service: UUID = UUID.fromString(service); val notify: UUID = UUID.fromString(notify); val write: UUID = UUID.fromString(write) }
        val SERVICES = listOf(
            Service(ZoomProtocol.SERVICE, ZoomProtocol.NOTIFY, ZoomProtocol.WRITE), // F8n Pro
            // The BTA-1 adapter, as seen on an F6 and on an H6studio by LifoSuello/F6-Remote and jdaugherty/zoom-control (both MIT).
            Service("5e981594-cd7d-4201-86b9-560cf375abae", "4076b47f-130b-407c-a2f4-d52945cb84b5", "cbeb8809-028a-4195-b4a5-762ff6e500a9"),
            Service("530ca1f1-ae57-208b-d745-7e1550e00cc3", "3dd03220-904f-ddae-be4c-c3209199ab2d", "a81759ef-a552-789f-8347-b53abb5e631e"),
        )
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
