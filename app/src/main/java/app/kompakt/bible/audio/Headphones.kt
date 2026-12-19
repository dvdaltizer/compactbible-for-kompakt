package app.kompakt.bible.audio

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings

/**
 * Bluetooth headphones, for the Audio sheet's Headphones row. Android won't let an app connect a
 * headset itself, so Connect opens the system's own device page (MuditaOS: Manage Device), whose
 * Connect pulls AirPods over even from another phone.
 */
object Headphones {
    /** [connected]: audio is going to it now. [address] is null when there's no single headset to open. */
    data class State(val name: String?, val address: String?, val connected: Boolean, val known: Int)

    fun canRead(ctx: Context): Boolean = Build.VERSION.SDK_INT < 31 ||
        ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    /** Which headset the row is about: the one playing, else the last one used, else the only one paired. */
    @SuppressLint("MissingPermission")
    fun state(ctx: Context): State {
        val playing = connectedOutputs(ctx)
        if (!canRead(ctx)) return playing.firstOrNull()?.let { State(it.productName?.toString(), null, true, 0) }
            ?: State(null, null, false, 0)
        val bonded = runCatching {
            (ctx.getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices ?: emptySet())
                .filter { it.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO }
        }.getOrDefault(emptyList())
        val prefs = ctx.getSharedPreferences("headphones", Context.MODE_PRIVATE)
        val now = bonded.firstOrNull { d -> playing.any { it.address.equals(d.address, ignoreCase = true) } }
        if (now != null) prefs.edit().putString("last", now.address).apply()
        val last = prefs.getString("last", null)
        val pick = now ?: bonded.firstOrNull { it.address == last } ?: bonded.singleOrNull()
        val name = pick?.let { d -> runCatching { (if (Build.VERSION.SDK_INT >= 30) d.alias else null) ?: d.name }.getOrNull() }
            ?: playing.firstOrNull()?.productName?.toString()
        return State(name, pick?.address, now != null || playing.isNotEmpty(), bonded.size)
    }

    private fun connectedOutputs(ctx: Context): List<AudioDeviceInfo> =
        (ctx.getSystemService(AudioManager::class.java)?.getDevices(AudioManager.GET_DEVICES_OUTPUTS) ?: emptyArray())
            .filter { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }

    /** The headset's own page (Manage Device), else Bluetooth and USB. */
    fun open(ctx: Context, address: String?) {
        if (address != null && canRead(ctx)) {
            val detail = Intent("com.android.settings.BLUETOOTH_DEVICE_DETAIL_SETTINGS")
                .putExtra(":settings:show_fragment_args", Bundle().apply { putString("device_address", address) })
            if (launch(ctx, detail)) return
        }
        launch(ctx, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
    }

    private fun launch(ctx: Context, intent: Intent): Boolean = try {
        ctx.startActivity(intent); true
    } catch (_: ActivityNotFoundException) { false } catch (_: SecurityException) { false }
}
