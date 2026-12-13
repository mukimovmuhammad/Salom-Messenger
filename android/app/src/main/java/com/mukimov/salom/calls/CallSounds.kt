package com.mukimov.salom.calls

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Звуки звонка, пока на экране звонок:
 * - «ringing» (я звоню, друг ещё не ответил) — гудок 425 Гц: 1 с звук, 4 с тишина;
 * - «incoming» (звонят мне) — рингтон телефона по кругу и вибрация, с учётом беззвучного режима.
 */
@Composable
internal fun CallSounds(state: String, callId: String) {
    val context = LocalContext.current
    DisposableEffect(state, callId) {
        val sound = when (state) {
            "ringing" -> Ringback()
            "incoming" -> IncomingRing(context).also { com.mukimov.salom.PushNotifications.cancelCall(context, callId) }
            else -> null
        }
        sound?.start()
        onDispose { sound?.stop() }
    }
}

private interface CallSound { fun start(); fun stop() }

/** Гудок «вызов»: стандартный сигнал CEPT (425 Гц, 1 с / 4 с) в разговорный динамик. */
private class Ringback : CallSound {
    private var tone: ToneGenerator? = null
    override fun start() {
        tone = runCatching { ToneGenerator(AudioManager.STREAM_VOICE_CALL, 70) }.getOrNull()
        tone?.startTone(ToneGenerator.TONE_SUP_RINGTONE)
    }
    override fun stop() { tone?.stopTone(); tone?.release(); tone = null }
}

private class IncomingRing(private val context: Context) : CallSound {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var loop: Job? = null

    override fun start() {
        val mode = audio.ringerMode
        if (mode != AudioManager.RINGER_MODE_SILENT) vibrate()
        if (mode != AudioManager.RINGER_MODE_NORMAL) return
        val uri = RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE) ?: return
        val ring = RingtoneManager.getRingtone(context, uri) ?: return
        ring.audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        if (Build.VERSION.SDK_INT >= 28) ring.isLooping = true
        ringtone = ring
        runCatching { ring.play() }
        // До Android 9 зацикливания нет — перезапускаем сами.
        if (Build.VERSION.SDK_INT < 28) loop = CoroutineScope(Dispatchers.Main).launch {
            while (isActive) { delay(1000); if (!ring.isPlaying) runCatching { ring.play() } }
        }
    }

    private fun vibrate() {
        @Suppress("DEPRECATION")
        val device = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        if (!device.hasVibrator()) return
        vibrator = device
        val pattern = longArrayOf(0, 800, 1200)
        if (Build.VERSION.SDK_INT >= 26) device.vibrate(VibrationEffect.createWaveform(pattern, 0))
        else @Suppress("DEPRECATION") device.vibrate(pattern, 0)
    }

    override fun stop() {
        loop?.cancel()
        runCatching { ringtone?.stop() }
        vibrator?.cancel()
        ringtone = null; vibrator = null
    }
}
