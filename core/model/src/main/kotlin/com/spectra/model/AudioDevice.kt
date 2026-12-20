package com.spectra.model

import java.util.Locale

enum class AudioDirection {
    INPUT,
    OUTPUT,
}

enum class AudioDeviceKind {
    BUILT_IN,
    USB,
    BLUETOOTH,
    WIRED,
    HDMI,
    TELEPHONY,
    LINE,
    OTHER,
}

/**
 * A point-in-time description of an Android audio endpoint.
 *
 * Channel counts and sample rates are the values reported by Android's AudioDeviceInfo. They are
 * not a guarantee that every rate/channel combination can be opened in every sharing mode.
 */
data class AudioDevice(
    val id: Int,
    val name: String,
    val kind: AudioDeviceKind,
    val direction: AudioDirection,
    val channelCounts: List<Int>,
    val sampleRates: List<Int>,
    /** Android's AudioDeviceInfo.address, e.g. "top", "back" or "bottom" when reported. */
    val address: String? = null,
) {
    val key: String get() = "$id:$direction"

    val isBuiltInMicrophone: Boolean
        get() = direction == AudioDirection.INPUT && kind == AudioDeviceKind.BUILT_IN

    /** Best-effort physical position from Android's reported address/name. */
    val microphonePosition: MicrophonePosition
        get() {
            if (!isBuiltInMicrophone) return MicrophonePosition.UNKNOWN
            val addressText = address.orEmpty().lowercase(Locale.ROOT)
            val nameText = name.lowercase(Locale.ROOT)
            return when {
                addressText.contains("top") || addressText.contains("upper") ||
                    nameText.contains("top") || nameText.contains("upper") ->
                    MicrophonePosition.TOP
                addressText.contains("back") || addressText.contains("rear") ||
                    nameText.contains("back") || nameText.contains("rear") ->
                    MicrophonePosition.BACK
                addressText.contains("bottom") || addressText.contains("lower") ||
                    nameText.contains("bottom") || nameText.contains("lower") ->
                    MicrophonePosition.BOTTOM
                else -> MicrophonePosition.UNKNOWN
            }
        }
}

enum class MicrophonePosition { TOP, BACK, BOTTOM, UNKNOWN }

/**
 * Automatic microphone preference for phones with multiple built-in mics. A single built-in mic
 * leaves Android's default choice alone; multiple built-in mics prefer top, then the back/top-edge
 * mic, then bottom, then any other built-in input in stable ID order.
 */
object MicrophoneSelection {
    fun automaticDeviceId(inputs: List<AudioDevice>): Int? {
        val builtIn = inputs.filter { it.isBuiltInMicrophone }
        if (builtIn.size <= 1) return null
        return builtIn.minWithOrNull(
            compareBy<AudioDevice> { positionRank(it.microphonePosition) }
                .thenBy { it.id },
        )?.id
    }

    /** An explicitly chosen still-connected input wins; otherwise use the automatic preference. */
    fun resolveDeviceId(preferredId: Int?, inputs: List<AudioDevice>): Int? {
        if (preferredId != null && inputs.any { it.id == preferredId }) return preferredId
        return automaticDeviceId(inputs)
    }

    fun positionRank(position: MicrophonePosition): Int = when (position) {
        MicrophonePosition.TOP -> 0
        MicrophonePosition.BACK -> 1
        MicrophonePosition.BOTTOM -> 2
        MicrophonePosition.UNKNOWN -> 3
    }
}

data class AudioRouteSnapshot(
    val inputs: List<AudioDevice> = emptyList(),
    val outputs: List<AudioDevice> = emptyList(),
) {
    val isEmpty: Boolean get() = inputs.isEmpty() && outputs.isEmpty()

    /** Returns the endpoint routed by the active native stream, or null when it is not listed. */
    fun activeInput(deviceId: Int?): AudioDevice? =
        deviceId?.let { id -> inputs.firstOrNull { it.id == id } }
}
