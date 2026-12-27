// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.clock.ring

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.goreecloud.clock.schedule.Alarm
import com.goreecloud.clock.schedule.Entry
import com.goreecloud.clock.schedule.Outcome
import com.goreecloud.clock.schedule.Plan
import com.goreecloud.clock.schedule.Planned
import com.goreecloud.clock.schedule.Planner
import com.goreecloud.clock.schedule.Reason
import com.goreecloud.clock.schedule.Ring
import com.goreecloud.clock.schedule.Schedule
import com.goreecloud.clock.schedule.Snooze
import com.goreecloud.clock.schedule.State
import com.goreecloud.clock.schedule.StateText
import java.time.Instant
import java.time.ZoneId

/** Each alarm has these places in Android's alarm list. A ring and its backup never share one. */
enum class Slot { RING, BACKUP, SNOOZE, SNOOZE_BACKUP, LATE, LATE_BACKUP }

/** The only way to change alarms. Every change is saved first and then handed to Android. */
class Engine(context: Context) {
    private val context: Context = context.applicationContext.createDeviceProtectedStorageContext()
    private val store = Store(this.context.filesDir.resolve("engine"))
    private val manager = this.context.getSystemService(AlarmManager::class.java)

    fun state(): State = synchronized(LOCK) { store.read() }

    fun set(alarm: Alarm) = change {
        val others = it.alarms.filterNot { other -> other.id == alarm.id }
        require(others.size < StateText.MAX_ALARMS) { "There are too many alarms" }
        it.withoutSnooze(alarm.id).copy(alarms = others + alarm.copy(since = Instant.now()))
    }

    fun delete(alarmId: Long) = change { it.withoutSnooze(alarmId).copy(alarms = it.alarms.filterNot { alarm -> alarm.id == alarmId }) }

    /** Looks at what happened since the last time, and sets everything again. */
    fun refresh(why: Reason = Reason.UNKNOWN) = change(why) { it }

    /** A new ring begins. Its backup stays set, so nothing else is touched here. */
    internal fun begin(alarmId: Long, planned: Instant) = synchronized(LOCK) {
        store.write(store.read().record(alarmId, planned) { Entry(alarmId, planned) })
    }

    /** Android is playing the sound. Only now does the backup go away. */
    internal fun sounded(alarmId: Long, planned: Instant, at: Instant, byBackup: Boolean, reason: Reason) = change {
        it.withoutSnooze(alarmId).record(alarmId, planned) { old ->
            old.copy(
                outcome = Outcome.SOUNDED, sounded = old.sounded ?: at, byBackup = old.byBackup || byBackup,
                reason = if (reason == Reason.NONE) old.reason else reason,
            )
        }
    }

    internal fun ended(alarmId: Long, planned: Instant, outcome: Outcome, reason: Reason? = null) = change {
        it.withoutSnooze(alarmId).record(alarmId, planned) { old -> old.copy(outcome = outcome, reason = reason ?: old.reason) }
    }

    /** False when this alarm may not be snoozed again. */
    internal fun snooze(alarmId: Long, planned: Instant, now: Instant): Boolean {
        val state = state()
        val alarm = state.alarms.find { it.id == alarmId } ?: return false
        if ((state.entry(alarmId, planned)?.snoozes ?: 0) >= alarm.snoozeLimit) return false
        change {
            it.withoutSnooze(alarmId)
                .record(alarmId, planned) { old -> old.copy(outcome = Outcome.SNOOZED, snoozes = old.snoozes + 1) }
                .let { new -> new.copy(snoozes = new.snoozes + Snooze(alarmId, planned, now.plusSeconds(alarm.snoozeMinutes * 60L))) }
        }
        return true
    }

    /** True when Android still holds the next ring that Clock expects, and nothing later in its place. */
    fun isNextRingSet(): Boolean {
        val state = state()
        val next = state.alarms.mapNotNull { alarm -> Schedule.next(alarm, Instant.now(), ZoneId.systemDefault()) }.minByOrNull { it.at } ?: return true
        val held = manager.nextAlarmClock?.triggerTime ?: return false
        return held <= next.at.toEpochMilli() && place(next.alarmId, Slot.RING, next.at, PendingIntent.FLAG_NO_CREATE) != null
    }

    private fun change(why: Reason = Reason.UNKNOWN, edit: (State) -> State) = synchronized(LOCK) {
        val old = store.read()
        val (new, plan) = Planner.plan(edit(old), Instant.now(), ZoneId.systemDefault(), why)
        if (new != old) store.write(new)
        apply(plan, (old.alarms + new.alarms).map { it.id }.toSet(), new)
    }

    private fun apply(plan: Plan, alarmIds: Set<Long>, state: State) {
        val wanted = mutableMapOf<Pair<Long, Slot>, Planned>()
        for (ring in plan.rings) {
            val snoozed = state.snoozes.any { it.alarmId == ring.alarmId && it.planned == ring.planned }
            val slot = if (snoozed) (if (ring.backup) Slot.SNOOZE_BACKUP else Slot.SNOOZE) else (if (ring.backup) Slot.BACKUP else Slot.RING)
            wanted[ring.alarmId to slot] = ring
        }
        for (ring in plan.late) addLate(ring, wanted)
        for (id in alarmIds) for (slot in Slot.entries) {
            val ring = wanted[id to slot]
            if (ring != null) {
                // Shown by Android as the next alarm, allowed while the phone sleeps, and never put off.
                manager.setAlarmClock(AlarmManager.AlarmClockInfo(ring.at.toEpochMilli(), null), place(id, slot, ring.planned)!!)
            } else {
                place(id, slot, Instant.EPOCH, PendingIntent.FLAG_NO_CREATE)?.let { manager.cancel(it); it.cancel() }
            }
        }
    }

    /** Never rings from here: after a restart, Android 17 silences sound that starts then. A new alarm is allowed. */
    private fun addLate(ring: Ring, wanted: MutableMap<Pair<Long, Slot>, Planned>) {
        val at = Instant.now().plusSeconds(LATE_AFTER_SECONDS)
        wanted[ring.alarmId to Slot.LATE] = Planned(ring.alarmId, ring.at, at, false)
        wanted[ring.alarmId to Slot.LATE_BACKUP] = Planned(ring.alarmId, ring.at, at.plus(Schedule.BACKUP_AFTER), true)
    }

    internal fun place(alarmId: Long, slot: Slot, planned: Instant, flag: Int = PendingIntent.FLAG_UPDATE_CURRENT): PendingIntent? =
        PendingIntent.getBroadcast(
            context, 0,
            // Urgent. Otherwise it waits in line behind every other app, and while a phone starts that takes minutes.
            Intent(context, AlarmReceiver::class.java).addFlags(Intent.FLAG_RECEIVER_FOREGROUND).setData(Uri.parse("clock:$alarmId/$slot"))
                .putExtra(ALARM, alarmId).putExtra(PLANNED, planned.toEpochMilli()).putExtra(SLOT, slot.name),
            flag or PendingIntent.FLAG_IMMUTABLE,
        )

    companion object {
        const val ALARM = "alarm"
        const val PLANNED = "planned"
        const val SLOT = "slot"
        private const val LATE_AFTER_SECONDS = 3L
        private val LOCK = Any()
    }
}
