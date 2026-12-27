// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.clock.ring

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import com.goreecloud.clock.R
import com.goreecloud.clock.schedule.Outcome
import com.goreecloud.clock.schedule.Reason
import java.io.IOException
import java.time.Instant

/** Rings until someone stops or snoozes it, or until the time is up. Several alarms at once share one sound. */
class RingService : Service() {
    private data class Current(val alarmId: Long, val planned: Instant, var backup: Boolean, var confirmed: Boolean = false)

    private val handler = Handler(Looper.getMainLooper())
    private val current = mutableListOf<Current>()
    private lateinit var engine: Engine
    private lateinit var sound: Sound
    private lateinit var awake: PowerManager.WakeLock
    private var began = 0L
    private var address: String? = null

    /** Why the sound that was asked for is not the one that plays, or why nothing can be heard. */
    private var trouble = Reason.NONE

    override fun onCreate() {
        super.onCreate()
        engine = Engine(this)
        sound = Sound(this)
        awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$TAG:ring")
    }

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Android wants this within seconds, whatever comes next.
        show()
        when (intent?.action) {
            RING -> ring(intent)
            STOP -> end(Outcome.STOPPED)
            SNOOZE -> snoozeOr(Outcome.STOPPED)
        }
        if (current.isEmpty()) finish()
        // If Android kills this, the backup is still set. A restart without knowing the alarm would help nobody.
        return START_NOT_STICKY
    }

    private fun ring(intent: Intent) {
        val alarmId = intent.getLongExtra(Engine.ALARM, 0)
        val planned = Instant.ofEpochMilli(intent.getLongExtra(Engine.PLANNED, 0))
        val slot = intent.getStringExtra(Engine.SLOT)?.let { name -> Slot.entries.find { it.name == name } } ?: return
        val state = engine.state()
        val alarm = state.alarms.find { it.id == alarmId && it.enabled } ?: return
        val outcome = state.entry(alarmId, planned)?.outcome
        val backup = slot == Slot.BACKUP || slot == Slot.SNOOZE_BACKUP || slot == Slot.LATE_BACKUP
        val same = current.find { it.alarmId == alarmId && it.planned == planned }

        if (same != null) {
            if (backup) tryAgain(listOf(same))
            return
        }
        val wanted = when (slot) {
            Slot.RING -> true
            Slot.SNOOZE, Slot.SNOOZE_BACKUP -> state.snoozes.any { it.alarmId == alarmId && it.planned == planned }
            Slot.BACKUP, Slot.LATE, Slot.LATE_BACKUP -> outcome == null || outcome == Outcome.PLANNED
        }
        if (!wanted) return
        if (slot == Slot.RING) safely { engine.begin(alarmId, planned) }
        val first = current.isEmpty()
        current += Current(alarmId, planned, backup)
        show()
        if (first) {
            began = SystemClock.elapsedRealtime()
            awake.acquire(ringForMillis + 60_000)
            trouble = if (backup) Reason.FIRST_RING_SILENT else Reason.NONE
            vibrate()
            play(if (backup) null else alarm.sound)
        }
        handler.removeCallbacks(watch)
        handler.post(watch)
    }

    /** The first ring is still not confirmed: again from the start, with the sound inside the app. Once for each ring. */
    private fun tryAgain(rings: List<Current>) {
        val silent = rings.filter { !it.confirmed && !it.backup }
        if (silent.isEmpty()) return
        for (ring in silent) ring.backup = true
        if (trouble == Reason.NONE) trouble = Reason.FIRST_RING_SILENT
        play(null)
    }

    private fun play(address: String?) {
        this.address = address
        if (!sound.start(address) && address != null) {
            trouble = Reason.SOUND_FILE_MISSING
            play(null)
        }
    }

    private val watch = object : Runnable {
        override fun run() {
            if (current.isEmpty()) return
            val ringing = SystemClock.elapsedRealtime() - began
            // Android should have sent the backup by now. If it lost it, this does not wait for it.
            if (ringing >= OWN_BACKUP_MILLIS) tryAgain(current)
            when (val hearing = sound.hearing()) {
                Hearing.Playing -> for (ring in current.filter { !it.confirmed }) {
                    ring.confirmed = true
                    if (sound.raisedVolume) trouble = Reason.VOLUME_WAS_ZERO
                    safely { engine.sounded(ring.alarmId, ring.planned, Instant.now(), ring.backup, trouble) }
                    Log.i(TAG, "Alarm ${ring.alarmId} is sounding, backup ${ring.backup}, $trouble")
                }
                is Hearing.Silent ->
                    if (address != null && hearing.reason == Reason.UNKNOWN) {
                        trouble = Reason.SOUND_FILE_MISSING
                        play(null)
                    } else {
                        // The backup comes next. When that is silent too, it was missed, and the phone goes on vibrating.
                        for (ring in current.filter { it.backup && !it.confirmed }) {
                            ring.confirmed = true
                            val reason = if (hearing.reason == Reason.UNKNOWN) trouble else hearing.reason
                            safely { engine.ended(ring.alarmId, ring.planned, Outcome.MISSED, reason) }
                            Log.e(TAG, "Alarm ${ring.alarmId} can't be heard: $reason")
                        }
                    }
                Hearing.Waiting -> {}
            }
            sound.rise(ringing / RISE_MILLIS.toFloat())
            if (ringing >= ringForMillis) {
                snoozeOr(Outcome.UNANSWERED)
                finish()
            } else {
                handler.postDelayed(this, 200)
            }
        }
    }

    private fun end(outcome: Outcome) {
        for (ring in current) safely { engine.ended(ring.alarmId, ring.planned, outcome) }
        current.clear()
    }

    /** Snoozes what may still be snoozed. The rest ends with [otherwise]. */
    private fun snoozeOr(otherwise: Outcome) {
        for (ring in current) safely { if (!engine.snooze(ring.alarmId, ring.planned, Instant.now())) engine.ended(ring.alarmId, ring.planned, otherwise) }
        current.clear()
    }

    /** A full phone must not silence an alarm. If this can't be written down, the backup stays set and rings again. */
    private fun safely(write: () -> Unit) = try {
        write()
    } catch (e: IOException) {
        Log.e(TAG, "Could not save what happened", e)
        Unit
    }

    private fun finish() {
        handler.removeCallbacks(watch)
        sound.stop()
        getSystemService(Vibrator::class.java).cancel()
        if (awake.isHeld) awake.release()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        finish()
        super.onDestroy()
    }

    private fun vibrate() {
        val pattern = VibrationEffect.createWaveform(longArrayOf(0, 600, 600), 0)
        val alarm = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
        @Suppress("DEPRECATION") // The newer form does not exist before Android 13, and this one still works.
        getSystemService(Vibrator::class.java).vibrate(pattern, alarm)
    }

    private fun show() {
        val notifications = getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.channel_alarms), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(getString(R.string.alarm_ringing))
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .addAction(action(R.string.snooze, SNOOZE))
            .addAction(action(R.string.stop, STOP))
            .apply { if (Build.VERSION.SDK_INT >= 31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE) }
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED) else startForeground(1, notification)
    }

    private fun action(text: Int, action: String): Notification.Action {
        val intent = PendingIntent.getService(this, 0, Intent(this, RingService::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Action.Builder(null, getString(text), intent).build()
    }

    companion object {
        const val RING = "com.goreecloud.clock.RING"
        const val STOP = "com.goreecloud.clock.STOP"
        const val SNOOZE = "com.goreecloud.clock.SNOOZE"
        private const val CHANNEL = "alarms"
        private const val RISE_MILLIS = 60_000L

        /** One second after the backup that Android holds, so that one comes first. */
        private const val OWN_BACKUP_MILLIS = 61_000L

        /** After ten minutes without an answer it snoozes by itself. Only the tests shorten this. */
        @Volatile internal var ringForMillis = 600_000L
    }
}
