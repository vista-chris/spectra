package com.spectra.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.Build
import com.spectra.model.AudioDevice
import com.spectra.model.AudioDeviceKind
import com.spectra.model.AudioDirection
import com.spectra.model.AudioRouteSnapshot
import java.io.Closeable
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Observes Android's AudioManager device inventory. Values are exactly what the platform reports;
 * the repository does not invent capabilities for endpoints.
 */
class AndroidAudioDeviceRepository(
    context: Context,
) : Closeable {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val _snapshot = MutableStateFlow(readSnapshot())
    private var registered = false

    val snapshot: StateFlow<AudioRouteSnapshot> = _snapshot.asStateFlow()

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            refresh()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            refresh()
        }
    }

    init {
        audioManager.registerAudioDeviceCallback(callback, mainHandler)
        registered = true
    }

    fun refresh() {
        _snapshot.value = readSnapshot()
    }

    private fun readSnapshot(): AudioRouteSnapshot {
        val devices = try {
            audioManager.getDevices(
                AudioManager.GET_DEVICES_INPUTS or AudioManager.GET_DEVICES_OUTPUTS,
            )
        } catch (_: SecurityException) {
            emptyArray()
        }

        val inputs = devices
            .asSequence()
            .filter { it.isSource }
            .map { it.toModel(AudioDirection.INPUT) }
            .sortedWith(deviceComparator)
            .toList()
        val outputs = devices
            .asSequence()
            .filter { it.isSink }
            .map { it.toModel(AudioDirection.OUTPUT) }
            .sortedWith(deviceComparator)
            .toList()
        return AudioRouteSnapshot(inputs = inputs, outputs = outputs)
    }

    private fun AudioDeviceInfo.toModel(direction: AudioDirection): AudioDevice {
        val kind = kindOf(type)
        val address = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            this.address?.trim()?.takeIf { it.isNotEmpty() }
        } else {
            null
        }
        val micPositionNameRes = when (address?.lowercase(Locale.ROOT)) {
            "top", "upper" -> R.string.device_name_mic_top
            "back", "rear" -> R.string.device_name_mic_back
            "bottom", "lower" -> R.string.device_name_mic_bottom
            else -> null
        }
        val fallbackName = when (kind) {
            AudioDeviceKind.BUILT_IN -> when (type) {
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> R.string.device_name_builtin_speaker
                AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> R.string.device_name_builtin_earpiece
                else -> R.string.device_name_builtin_mic
            }
            AudioDeviceKind.USB -> R.string.device_name_usb
            AudioDeviceKind.BLUETOOTH -> R.string.device_name_bluetooth
            AudioDeviceKind.WIRED -> R.string.device_name_wired
            AudioDeviceKind.HDMI -> R.string.device_name_hdmi
            AudioDeviceKind.TELEPHONY -> R.string.device_name_telephony
            AudioDeviceKind.LINE -> R.string.device_name_line
            AudioDeviceKind.OTHER -> R.string.device_name_other
        }
        val reportedName = productName?.toString()?.trim().orEmpty()
        val semanticName = appContext.getString(fallbackName)
        return AudioDevice(
            id = id,
            // Built-in endpoints often report the handset model as their product name. Use the
            // semantic role ("Built-in microphone") for those, while preserving vendor product
            // names for USB/Bluetooth/line endpoints where identity matters.
            name = if (kind == AudioDeviceKind.BUILT_IN && direction == AudioDirection.INPUT &&
                micPositionNameRes != null
            ) {
                appContext.getString(micPositionNameRes)
            } else if (kind == AudioDeviceKind.BUILT_IN) {
                semanticName
            } else {
                reportedName.ifBlank { semanticName }
            },
            kind = kind,
            direction = direction,
            channelCounts = channelCounts.filter { it > 0 }.distinct().sorted(),
            sampleRates = sampleRates.filter { it > 0 }.distinct().sorted(),
            address = address,
        )
    }

    private fun kindOf(type: Int): AudioDeviceKind = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_MIC,
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
        -> AudioDeviceKind.BUILT_IN

        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_ACCESSORY,
        -> AudioDeviceKind.USB

        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLE_SPEAKER,
        AudioDeviceInfo.TYPE_BLE_BROADCAST,
        -> AudioDeviceKind.BLUETOOTH

        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        -> AudioDeviceKind.WIRED

        AudioDeviceInfo.TYPE_HDMI,
        AudioDeviceInfo.TYPE_HDMI_ARC,
        AudioDeviceInfo.TYPE_HDMI_EARC,
        -> AudioDeviceKind.HDMI

        AudioDeviceInfo.TYPE_TELEPHONY -> AudioDeviceKind.TELEPHONY
        AudioDeviceInfo.TYPE_LINE_ANALOG,
        AudioDeviceInfo.TYPE_LINE_DIGITAL,
        AudioDeviceInfo.TYPE_AUX_LINE,
        -> AudioDeviceKind.LINE

        else -> AudioDeviceKind.OTHER
    }

    override fun close() {
        if (registered) {
            audioManager.unregisterAudioDeviceCallback(callback)
            registered = false
        }
        mainHandler.removeCallbacksAndMessages(null)
    }

    private companion object {
        fun kindRank(kind: AudioDeviceKind): Int = when (kind) {
            AudioDeviceKind.BUILT_IN -> 0
            AudioDeviceKind.USB -> 1
            AudioDeviceKind.WIRED -> 2
            AudioDeviceKind.BLUETOOTH -> 3
            AudioDeviceKind.HDMI -> 4
            AudioDeviceKind.TELEPHONY -> 5
            AudioDeviceKind.LINE -> 6
            AudioDeviceKind.OTHER -> 7
        }

        val deviceComparator = Comparator<AudioDevice> { left, right ->
            val kindComparison = kindRank(left.kind).compareTo(kindRank(right.kind))
            if (kindComparison != 0) {
                kindComparison
            } else {
                left.name.lowercase(Locale.ROOT).compareTo(right.name.lowercase(Locale.ROOT))
            }
        }
    }
}
