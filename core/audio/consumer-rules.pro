# SPECTRA audio engine public JNI entry points are reached from Kotlin only.
# Keep the bridge classes if a future release enables shrinking for this module.
-keep class com.spectra.audio.NativeBridge { *; }
-keep class com.spectra.audio.NativeInputEngine { *; }
