package app.liuku

import android.app.Application
import android.bluetooth.*
import android.os.DeadObjectException
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.*
import org.robolectric.shadow.api.Shadow
import java.util.UUID

/** As on a Pixel 8 Pro when Bluetooth is turned off while the recorder is connected. */
@Implements(BluetoothGatt::class)
class DeadGatt {
    @Implementation fun writeCharacteristic(c: BluetoothGattCharacteristic, b: ByteArray, type: Int): Int = throw RuntimeException(DeadObjectException())
    @Implementation fun readRemoteRssi(): Boolean = throw RuntimeException(DeadObjectException())
    @Implementation fun disconnect() { throw RuntimeException(DeadObjectException()) }
    @Implementation fun close() { throw RuntimeException(DeadObjectException()) }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [DeadGatt::class])
class RadioTest {
    private val closed = mutableListOf<String>()
    private val wire = BleWire(ApplicationProvider.getApplicationContext<Application>(), object : BleWire.Events {
        override fun onFound(address: String, name: String) = Unit
        override fun onScanFailed() = Unit
        override fun onOpen() = Unit
        override fun onBytes(bytes: ByteArray) = Unit
        override fun onReady() = Unit
        override fun onClosed(reason: String) { closed += reason }
        override fun onNote(text: String) = Unit
    })
    private fun set(name: String, v: Any) = BleWire::class.java.getDeclaredField(name).run { isAccessible = true; set(wire, v) }

    @Test fun bluetoothTurnedOffIsALostLinkAndNotACrash() {
        set("gatt", Shadow.newInstanceOf(BluetoothGatt::class.java)); set("target", BluetoothGattCharacteristic(UUID.randomUUID(), 4, 0))
        wire.tick(10_000); assertTrue("a missing signal strength alone ends nothing", wire.linked)
        assertFalse("nothing was sent", wire.write(byteArrayOf(1))); assertTrue("told afterwards", closed.isEmpty())
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
        assertEquals(1, closed.size); assertFalse(wire.linked); assertFalse(wire.write(byteArrayOf(1)))
    }
}
