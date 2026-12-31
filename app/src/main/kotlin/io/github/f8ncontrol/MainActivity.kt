package io.github.f8ncontrol

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect

class MainActivity : ComponentActivity() {
    private val controller: Controller by viewModels()
    private val permissions = arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)

    private val ask = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.all { it }) controller.scan()
        else controller.message = "Allow Nearby devices in Android settings to connect to the recorder."
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            LaunchedEffect(controller.night) { // keeps the clock and battery readable on both backgrounds
                val clear = android.graphics.Color.TRANSPARENT
                val bars = if (controller.night) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
                enableEdgeToEdge(bars, bars)
            }
            App(controller, onScan = {
                if (permissions.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) controller.scan()
                else ask.launch(permissions)
            }, onShareLog = { startActivity(controller.shareLog()) })
        }
    }
}
