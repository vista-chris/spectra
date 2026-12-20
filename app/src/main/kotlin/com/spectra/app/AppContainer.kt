package com.spectra.app

import android.content.Context
import com.spectra.audio.AndroidAudioDeviceRepository
import com.spectra.audio.AudioEngineManager
import com.spectra.audio.SignalOutputManager
import com.spectra.data.UserPreferencesRepository
import com.spectra.data.session.RoomSessionRepository
import com.spectra.data.session.SpectraDatabase
import com.spectra.data.spectraPreferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Manual dependency container. Keeps the app graph explicit and cheap for a foundation build;
 * application-scoped components use a SupervisorJob so one failed audio operation cannot cancel
 * preference persistence or future session work.
 */
class AppContainer(
    context: Context,
) {
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val preferences: UserPreferencesRepository =
        UserPreferencesRepository(context.spectraPreferencesDataStore)

    val audioEngine: AudioEngineManager = AudioEngineManager(applicationScope)

    val generator: SignalOutputManager = SignalOutputManager(applicationScope, context)

    val devices: AndroidAudioDeviceRepository = AndroidAudioDeviceRepository(context)

    val sessions: RoomSessionRepository = RoomSessionRepository(
        SpectraDatabase.create(context).sessionDao(),
    )
}
