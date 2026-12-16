package com.ilcf.weilemao.reminder

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.annotation.RequiresApi
import com.ilcf.weilemao.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * 提醒时 App 自己响铃 + 振动。
 *
 * 为什么不全靠通知自己的提示音：小米、一加等系统对新装的 App 默认把通知设成"静默"，
 * 通知发出去了也不响不振，App 还查不到。自己放一遍声音、振一下，就不受那个开关影响。
 *
 * 规矩：手机静音 → 不响不振；振动模式 → 只振；开了勿扰 → 不打扰。
 * 系统提示音能响的手机上，等系统那一声放完（1.5 秒）再接着响，听起来是"连响几声"，不会叠在一起。
 */
class ReminderAlerter(private val context: Context) {

    /** @param times 声音放几遍（每遍 1.4 秒） */
    suspend fun ring(times: Int) {
        delay(1_500)
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        val filter = notificationManager?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
        if (filter != NotificationManager.INTERRUPTION_FILTER_ALL && filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN) {
            return // 勿扰模式
        }
        when (context.getSystemService(AudioManager::class.java)?.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> return
            AudioManager.RINGER_MODE_VIBRATE -> vibrate()
            else -> {
                vibrate()
                playSound(times)
            }
        }
    }

    private suspend fun playSound(times: Int) {
        withContext(Dispatchers.Main) {
            withTimeoutOrNull(10_000) {
                suspendCancellableCoroutine<Unit> { cont ->
                    val player = MediaPlayer()
                    var played = 0
                    fun done() {
                        runCatching { player.release() }
                        if (cont.isActive) cont.resume(Unit)
                    }
                    cont.invokeOnCancellation { runCatching { player.release() } }
                    try {
                        player.setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build(),
                        )
                        context.resources.openRawResourceFd(R.raw.reminder_sound).use { afd ->
                            player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                        }
                        player.setOnCompletionListener { mp ->
                            played++
                            if (played < times) {
                                mp.seekTo(0)
                                mp.start()
                            } else {
                                done()
                            }
                        }
                        player.setOnErrorListener { _, _, _ ->
                            done()
                            true
                        }
                        player.prepare()
                        player.start()
                    } catch (e: Exception) {
                        done()
                    }
                }
            }
        }
    }

    private fun vibrate() {
        val vibrator = vibrator() ?: return
        if (!vibrator.hasVibrator()) return
        val effect = VibrationEffect.createWaveform(PATTERN, -1)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrateWithUsage(vibrator, effect)
        } else {
            vibrateLegacy(vibrator, effect)
        }
    }

    // App 在后台时，系统只放行"通知 / 闹钟"这类用途的振动，所以要标明用途
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun vibrateWithUsage(vibrator: Vibrator, effect: VibrationEffect) {
        vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_NOTIFICATION))
    }

    @Suppress("DEPRECATION")
    private fun vibrateLegacy(vibrator: Vibrator, effect: VibrationEffect) {
        vibrator.vibrate(
            effect,
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT).build(),
        )
    }

    @Suppress("DEPRECATION")
    private fun vibrator(): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            context.getSystemService(Vibrator::class.java)
        }

    private companion object {
        /** 停 0 → 振 500 → 停 250 → 振 500 → 停 250 → 振 500 */
        val PATTERN = longArrayOf(0, 500, 250, 500, 250, 500)
    }
}
