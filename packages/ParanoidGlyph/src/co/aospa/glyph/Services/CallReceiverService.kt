/*
 * SPDX-FileCopyrightText: Paranoid Android
 * SPDX-License-Identifier: Apache-2.0
 */

package co.aospa.glyph.Services

import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import androidx.lifecycle.lifecycleScope
import co.aospa.glyph.util.awaitService
import co.aospa.glyph.util.glyph
import co.aospa.glyph.util.requireSystemService
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Rings the strips for as long as a call is ringing, while the setting is on. */
class CallReceiverService : FeatureService(TAG) {
    companion object {
        private const val TAG = "GlyphCallReceiverService"

        /** Where call state listeners register. */
        private const val TELEPHONY_REGISTRY = "telephony.registry"

        /** How long to wait for a ringtone that may never sound, as under do not disturb. */
        private val RINGTONE_TIMEOUT = 1.seconds
    }

    private val audioManager by lazy { requireSystemService<AudioManager>() }

    private val telephonyManager by lazy { requireSystemService<TelephonyManager>() }

    /** Whether a call is ringing, which silent and vibrating calls do as well. */
    private val isRinging: Flow<Boolean> =
        callbackFlow {
                val callback =
                    object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                        override fun onCallStateChanged(state: Int) {
                            trySend(state == TelephonyManager.CALL_STATE_RINGING)
                        }
                    }

                telephonyManager.registerTelephonyCallback(mainExecutor, callback)
                awaitClose { telephonyManager.unregisterTelephonyCallback(callback) }
            }
            .distinctUntilChanged()

    /** Whether the ringtone is sounding, which it starts to some time after the call rings. */
    private val isRingtonePlaying: Flow<Boolean> = callbackFlow {
        val callback =
            object : AudioManager.AudioPlaybackCallback() {
                override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) {
                    trySend(configs.any(::isRingtone))
                }
            }

        audioManager.registerAudioPlaybackCallback(callback, null)
        trySend(audioManager.activePlaybackConfigurations.any(::isRingtone))
        awaitClose { audioManager.unregisterAudioPlaybackCallback(callback) }
    }

    private fun isRingtone(config: AudioPlaybackConfiguration) =
        config.isActive &&
            config.audioAttributes.usage == AudioAttributes.USAGE_NOTIFICATION_RINGTONE

    /** Waits for the ringtone to sound, unless the ringer is silent. */
    private suspend fun awaitRingtone() {
        if (audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        withTimeoutOrNull(RINGTONE_TIMEOUT) { isRingtonePlaying.first { it } }
    }

    override fun onCreate() {
        super.onCreate()

        lifecycleScope.launch {
            // Telephony can start after this app.
            if (!awaitService(TELEPHONY_REGISTRY)) {
                Log.e(TAG, "May not find $TELEPHONY_REGISTRY")
                return@launch
            }

            isRinging.collectLatest { ringing ->
                if (!ringing) return@collectLatest

                awaitRingtone()

                // The glyphs ring for as long as this block does, and stop when it is canceled.
                try {
                    glyph.animator.playCall(
                        glyph.preferences.callAnimation,
                        glyph.preferences.isCallAnimationReversed,
                        glyph.preferences.isCallToneSyncEnabled,
                    )
                    awaitCancellation()
                } finally {
                    glyph.animator.stopCall()
                }
            }
        }
    }
}
