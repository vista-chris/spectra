package com.spectra.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MicrophoneSelectionTest {
    private fun mic(
        id: Int,
        name: String,
        address: String? = null,
        kind: AudioDeviceKind = AudioDeviceKind.BUILT_IN,
    ) = AudioDevice(
        id = id,
        name = name,
        kind = kind,
        direction = AudioDirection.INPUT,
        channelCounts = listOf(1),
        sampleRates = listOf(48000),
        address = address,
    )

    @Test
    fun `single built-in microphone leaves the Android default alone`() {
        val inputs = listOf(mic(1, "Bottom microphone", "bottom"))
        assertNull(MicrophoneSelection.automaticDeviceId(inputs))
        assertNull(MicrophoneSelection.resolveDeviceId(null, inputs))
    }

    @Test
    fun `multiple built-in microphones prefer the top microphone`() {
        val inputs = listOf(
            mic(1, "Bottom microphone", "bottom"),
            mic(2, "Top microphone", "top"),
            mic(3, "Back microphone", "back"),
        )
        assertEquals(2, MicrophoneSelection.automaticDeviceId(inputs))
    }

    @Test
    fun `back or top-edge microphone is the fallback when no top mic exists`() {
        val inputs = listOf(
            mic(11, "Bottom microphone", "bottom"),
            mic(7, "Back microphone", "back"),
        )
        assertEquals(7, MicrophoneSelection.automaticDeviceId(inputs))
    }

    @Test
    fun `explicit connected choice wins and a missing choice falls back to automatic`() {
        val inputs = listOf(
            mic(1, "Bottom microphone", "bottom"),
            mic(2, "Top microphone", "top"),
        )
        assertEquals(1, MicrophoneSelection.resolveDeviceId(1, inputs))
        assertEquals(2, MicrophoneSelection.resolveDeviceId(99, inputs))
        assertEquals(2, MicrophoneSelection.resolveDeviceId(null, inputs))
    }

    @Test
    fun `external input can be chosen explicitly but does not replace automatic built-in ranking`() {
        val usb = mic(9, "USB microphone", null, AudioDeviceKind.USB)
        val inputs = listOf(
            mic(1, "Bottom microphone", "bottom"),
            mic(2, "Top microphone", "top"),
            usb,
        )
        assertEquals(9, MicrophoneSelection.resolveDeviceId(9, inputs))
        assertEquals(2, MicrophoneSelection.automaticDeviceId(inputs))
    }

    @Test
    fun `microphone position comes from Android address when present`() {
        assertEquals(MicrophonePosition.TOP, mic(1, "Mic", "top").microphonePosition)
        assertEquals(MicrophonePosition.BACK, mic(2, "Mic", "back").microphonePosition)
        assertEquals(MicrophonePosition.BOTTOM, mic(3, "Mic", "bottom").microphonePosition)
        assertEquals(MicrophonePosition.UNKNOWN, mic(4, "Mic", "unknown").microphonePosition)
    }
}
