// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.clock.ring

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.goreecloud.clock.schedule.Reason

/** An alarm is due. Android keeps the phone awake only until this returns, so the service is given its own time. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        context.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$TAG:start").acquire(10_000)
        context.startForegroundService(Intent(context, RingService::class.java).setAction(RingService.RING).putExtras(intent))
    }
}

/** The phone restarted, the clock or the time zone changed, or Clock was updated: everything is worked out again. */
class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val why = when (intent.action) {
            Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_BOOT_COMPLETED -> Reason.PHONE_WAS_OFF
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> Reason.CLOCK_WAS_CHANGED
            else -> Reason.UNKNOWN
        }
        Engine(context).refresh(why)
    }
}
