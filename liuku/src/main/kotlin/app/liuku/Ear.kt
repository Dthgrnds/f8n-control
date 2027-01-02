package app.liuku

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.os.*
import java.util.UUID

/** The radio of the listening mode. */
interface Ear {
    /** null if it can search, or what is in the way. */
    fun problem(): Int?
    fun search()
    fun open(address: String)
    fun close()
    interface Events {
        fun found(address: String, name: String, facts: List<String>)
        fun noSearch()
        fun fact(text: String)
        /** Everything the recorder offers is being listened to. */
        fun listening()
        fun heard(source: String, bytes: ByteArray)
        fun gone(reason: String)
    }
}

/**
 * Listens to any recorder, known or not. NOTHING HERE MAY WRITE TO A CHARACTERISTIC: that is how commands are sent, and a test
 * looks for it. The only thing written is the standard subscription (descriptor 2902), which asks a device to send its messages.
 * Read are only texts of the standard service Device Information, without the serial number.
 */
@SuppressLint("MissingPermission") // The activity asks for permission before calling in.
class EarRadio(private val context: Context) : Ear {
    lateinit var events: Ear.Events
    private val main = Handler(Looper.getMainLooper())
    private val adapter get() = context.getSystemService(BluetoothManager::class.java)?.adapter
    private var scanner: BluetoothLeScanner? = null
    private var gatt: BluetoothGatt? = null
    private val todo = ArrayDeque<() -> Boolean>()
    private var ready = false
    private val late = Runnable { next() }

    override fun problem() = when {
        adapter?.isEnabled != true -> R.string.bluetooth_off
        // Before Android 12 a search finds nothing, and says nothing, while location is off.
        Build.VERSION.SDK_INT in 28..30 && context.getSystemService(android.location.LocationManager::class.java)?.isLocationEnabled == false -> R.string.location_off
        else -> null
    }

    private val scan = object : ScanCallback() {
        override fun onScanResult(type: Int, r: ScanResult) {
            if (scanner == null) return
            val record = r.scanRecord; val services = record?.serviceUuids.orEmpty().map { "$it" }
            val name = record?.deviceName ?: r.device.name ?: return
            val makers = record?.manufacturerSpecificData?.let { d -> (0 until d.size()).map { "advertised maker %04X with %d bytes".format(d.keyAt(it), d.valueAt(it)?.size ?: 0) } }.orEmpty()
            events.found(r.device.address, name, services.map { "advertised service $it" } + makers)
        }
        override fun onScanFailed(code: Int) { scanner = null; events.noSearch() }
    }
    /** All devices with a name, as the service of an unknown recorder is not known. Only the chosen one reaches the report. */
    override fun search() {
        close(); val s = adapter?.bluetoothLeScanner ?: return events.noSearch(); scanner = s
        s.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), scan)
    }

    override fun open(address: String) {
        close(); ready = false
        gatt = adapter?.getRemoteDevice(address)?.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE, BluetoothDevice.PHY_LE_1M_MASK, main)
        if (gatt == null) events.gone("no connection")
    }
    override fun close() {
        val s = scanner; scanner = null; if (adapter?.isEnabled == true) radio { s?.stopScan(scan) }
        main.removeCallbacks(late); todo.clear()
        val g = gatt ?: return; gatt = null
        radio { g.disconnect() }; main.postDelayed({ radio { g.close() } }, 300)
    }
    private fun fail(reason: String) { if (gatt != null) { close(); events.gone(reason) } }

    /** One thing at a time. A step that is never answered must not stop the rest. */
    private fun next() {
        main.removeCallbacks(late)
        while (true) { val step = todo.removeFirstOrNull() ?: break; if (radio(step) == true) { main.postDelayed(late, 3000); return } }
        if (gatt != null && !ready) { ready = true; events.listening() }
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, state: Int) {
            if (g !== gatt) return
            if (state == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) { if (radio { g.discoverServices() } != true) fail("no services") } else fail("disconnected, code $status")
        }
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (g !== gatt) return
            if (status != BluetoothGatt.GATT_SUCCESS) return fail("services not told, code $status")
            g.services.forEach { s ->
                events.fact("service ${s.uuid}")
                s.characteristics.forEach { c -> events.fact("  characteristic ${c.uuid}: ${abilities(c.properties)}") }
            }
            g.getService(INFORMATION)?.characteristics.orEmpty().filter { it.uuid in TEXTS && it.properties and BluetoothGattCharacteristic.PROPERTY_READ != 0 }.forEach { c -> todo += { g.readCharacteristic(c) } }
            g.services.filter { !standard(it.uuid) }.flatMap { it.characteristics }.filter { it.properties and (NOTIFY or INDICATE) != 0 }.forEach { c -> todo += { subscribe(g, c) } }
            next()
        }
        private fun subscribe(g: BluetoothGatt, c: BluetoothGattCharacteristic): Boolean {
            val d = c.getDescriptor(SUBSCRIPTION) ?: return false
            if (!g.setCharacteristicNotification(c, true)) return false
            val v = if (c.properties and NOTIFY != 0) BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE else BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
            return if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(d, v) == BluetoothStatusCodes.SUCCESS else @Suppress("DEPRECATION") { d.value = v; g.writeDescriptor(d) }
        }
        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            if (g !== gatt) return
            events.fact("listening to ${d.characteristic.uuid}" + if (status == BluetoothGatt.GATT_SUCCESS) "" else " was refused, code $status"); next()
        }
        private fun read(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray?, status: Int) {
            if (g !== gatt) return
            TEXTS[c.uuid]?.let { events.fact("$it: " + if (status == BluetoothGatt.GATT_SUCCESS && value != null) String(value, Charsets.UTF_8).filter { ch -> ch >= ' ' } else "not told, code $status") }; next()
        }
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) = read(g, c, value, status)
        @Deprecated("Used before Android 13")
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) { @Suppress("DEPRECATION") if (Build.VERSION.SDK_INT < 33) read(g, c, c.value, status) }
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) { if (g === gatt) events.heard("${c.uuid}", value) }
        @Deprecated("Used before Android 13")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) { @Suppress("DEPRECATION") if (Build.VERSION.SDK_INT < 33 && g === gatt) events.heard("${c.uuid}", c.value.copyOf()) }
    }

    private companion object {
        const val NOTIFY = BluetoothGattCharacteristic.PROPERTY_NOTIFY
        const val INDICATE = BluetoothGattCharacteristic.PROPERTY_INDICATE
        fun short(n: String): UUID = UUID.fromString("0000$n-0000-1000-8000-00805f9b34fb")
        fun standard(u: UUID) = "$u".endsWith("-0000-1000-8000-00805f9b34fb") && "$u" < "0000fe00"
        val SUBSCRIPTION = short("2902"); val INFORMATION = short("180a")
        /** The serial number (2A25) and the system id (2A23) are left out on purpose: they point to one single recorder. */
        val TEXTS = mapOf(short("2a29") to "maker", short("2a24") to "model", short("2a26") to "firmware", short("2a27") to "hardware", short("2a28") to "software")
        fun abilities(p: Int) = listOf(2 to "read", 4 to "write without answer", 8 to "write", 16 to "notify", 32 to "indicate").filter { p and it.first != 0 }.joinToString(", ") { it.second }.ifEmpty { "other" }
    }
}
