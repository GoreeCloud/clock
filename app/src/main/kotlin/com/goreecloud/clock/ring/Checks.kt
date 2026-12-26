// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.clock.ring

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import java.io.IOException

/** What could stop the next alarm. The app gives each one a sentence and a button. */
enum class Problem {
    EXACT_ALARMS_NOT_ALLOWED,
    NEXT_RING_NOT_SET,
    VOLUME_IS_ZERO,
    DO_NOT_DISTURB_IS_SILENT,
    SOUND_FILE_MISSING,
    BACKGROUND_RESTRICTED,

    /** The alarm rings, but it can't be seen or stopped from its notification. */
    NOTIFICATIONS_OFF,

    /** Not a fault by itself. It becomes one when the phone maker adds stricter limits. */
    BATTERY_LIMITED,
}

class Checks(private val context: Context) {
    fun problems(): Set<Problem> = buildSet {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val notifications = context.getSystemService(NotificationManager::class.java)
        val engine = Engine(context)
        if (Build.VERSION.SDK_INT >= 31 && !alarms.canScheduleExactAlarms()) add(Problem.EXACT_ALARMS_NOT_ALLOWED)
        if (!engine.isNextRingSet()) add(Problem.NEXT_RING_NOT_SET)
        if (context.getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_ALARM) == 0) add(Problem.VOLUME_IS_ZERO)
        if (Sound.isSilencedByDoNotDisturb(context)) add(Problem.DO_NOT_DISTURB_IS_SILENT)
        if (engine.state().alarms.any { it.enabled && it.sound != null && !canOpen(it.sound!!) }) add(Problem.SOUND_FILE_MISSING)
        if (context.getSystemService(ActivityManager::class.java).isBackgroundRestricted) add(Problem.BACKGROUND_RESTRICTED)
        if (!notifications.areNotificationsEnabled()) add(Problem.NOTIFICATIONS_OFF)
        if (!context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)) add(Problem.BATTERY_LIMITED)
    }

    private fun canOpen(address: String): Boolean = try {
        context.contentResolver.openAssetFileDescriptor(Uri.parse(address), "r")?.use { true } ?: false
    } catch (_: IOException) {
        false
    } catch (_: SecurityException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    }
}
