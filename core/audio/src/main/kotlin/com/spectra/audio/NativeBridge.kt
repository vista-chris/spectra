package com.spectra.audio

internal object NativeBridge {
    init {
        System.loadLibrary("spectra_engine")
    }

    /** Touch this object before calling native methods declared on another class. */
    fun ensureLoaded() = Unit

    @JvmStatic
    external fun nativeBuildInfo(): String
}
