// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.clock.ring

import android.app.NotificationManager
import android.content.ContentResolver
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.goreecloud.clock.R
import com.goreecloud.clock.schedule.Reason
import java.io.IOException

/** What can be said about the sound right now. */
sealed interface Hearing {
    /** Too early to say. */
    data object Waiting : Hearing

    /** Android is playing it, on the alarm volume, and nothing known silences it. */
    data object Playing : Hearing
    data class Silent(val reason: Reason) : Hearing
}

/** Plays one alarm sound and says honestly whether it is really playing. */
class Sound(private val context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val alarm = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(alarm).setOnAudioFocusChangeListener { }.build()
    private var player: MediaPlayer? = null
    private var started = 0L
    private var focusRefused = false
    private var volumeBefore: Int? = null

    /** The volume was at zero, and Clock turned it up for this ring. */
    var raisedVolume = false
        private set

    /** Starts [address], or the sound inside the app. False when it could not even begin. */
    fun start(address: String?): Boolean {
        releasePlayer()
        started = SystemClock.elapsedRealtime()
        raiseFromZero()
        focusRefused = audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_FAILED
        val uri = if (address != null) Uri.parse(address) else Uri.parse("${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/${R.raw.morning}")
        val new = MediaPlayer()
        player = new
        return try {
            new.setAudioAttributes(alarm)
            new.setDataSource(context, uri)
            new.isLooping = true
            new.setVolume(QUIET, QUIET)
            new.setOnErrorListener { _, what, extra -> Log.w(TAG, "The player stopped: $what $extra"); true }
            // Reading a file on a slow or missing place must not hold up the alarm, so it gets ready in the background.
            new.setOnPreparedListener {
                if (it === player) {
                    if (silentForTest) silentStartObservedForTest = true else it.start()
                }
            }
            new.prepareAsync()
            true
        } catch (e: IOException) {
            refused(e)
        } catch (e: IllegalStateException) {
            refused(e)
        } catch (e: IllegalArgumentException) {
            refused(e)
        } catch (e: SecurityException) {
            refused(e)
        }
    }

    private fun refused(e: Exception): Boolean {
        Log.w(TAG, "This sound can't be played: ${e.javaClass.simpleName}")
        return false
    }

    /**
     * Android can silence sound without an error, and the player then goes on counting. So a moving position alone
     * proves nothing: the volume, Do Not Disturb and the answer about the audio focus count too.
     */
    fun hearing(): Hearing {
        val position = try {
            player?.takeIf { it.isPlaying }?.currentPosition ?: 0
        } catch (_: IllegalStateException) {
            0
        }
        val waited = SystemClock.elapsedRealtime() - started
        return when {
            isSilencedByDoNotDisturb(context) -> Hearing.Silent(Reason.DO_NOT_DISTURB)
            audio.getStreamVolume(AudioManager.STREAM_ALARM) == 0 -> Hearing.Silent(Reason.VOLUME_WAS_ZERO)
            position >= PROOF_MILLIS && focusRefused && audio.mode == AudioManager.MODE_NORMAL -> Hearing.Silent(Reason.BLOCKED_BY_ANDROID)
            position >= PROOF_MILLIS -> Hearing.Playing
            waited >= GIVE_UP_MILLIS -> Hearing.Silent(Reason.UNKNOWN)
            else -> Hearing.Waiting
        }
    }

    /** From quiet to full, as [part] goes from 0 to 1. */
    fun rise(part: Float) {
        val level = QUIET + (1 - QUIET) * part.coerceIn(0f, 1f)
        try {
            player?.setVolume(level, level)
        } catch (_: IllegalStateException) {
            // It ended in the meantime.
        }
    }

    fun stop() {
        releasePlayer()
        audio.abandonAudioFocusRequest(focus)
        volumeBefore?.let(::setVolume)
        volumeBefore = null
    }

    private fun releasePlayer() {
        player?.release()
        player = null
    }

    private fun raiseFromZero() {
        if (audio.getStreamVolume(AudioManager.STREAM_ALARM) > 0) return
        if (setVolume((audio.getStreamMaxVolume(AudioManager.STREAM_ALARM) + 1) / 2)) {
            volumeBefore = volumeBefore ?: 0
            raisedVolume = true
        }
    }

    private fun setVolume(level: Int) = try {
        audio.setStreamVolume(AudioManager.STREAM_ALARM, level, 0)
        audio.getStreamVolume(AudioManager.STREAM_ALARM) == level
    } catch (_: SecurityException) {
        // Do Not Disturb does not allow it.
        false
    }

    companion object {
        private const val QUIET = 0.25f
        private const val PROOF_MILLIS = 300
        const val GIVE_UP_MILLIS = 3_000L

        /** Only the tests set this: the player gets ready and then never starts. */
        @Volatile internal var silentForTest = false

        /** The test waits for actual suppression, not merely for the saved ring entry. */
        @Volatile internal var silentStartObservedForTest = false

        fun isSilencedByDoNotDisturb(context: Context): Boolean {
            val notifications = context.getSystemService(NotificationManager::class.java)
            return when (notifications.currentInterruptionFilter) {
                NotificationManager.INTERRUPTION_FILTER_NONE -> true
                NotificationManager.INTERRUPTION_FILTER_PRIORITY ->
                    Build.VERSION.SDK_INT >= 30 && notifications.consolidatedNotificationPolicy.priorityCategories and NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS == 0
                else -> false
            }
        }
    }
}
