// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.clock.schedule

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * One alarm as the engine sees it. Its name is left out on purpose: this is readable before the phone is unlocked.
 *
 * An alarm either repeats on [days] or rings once on [date]. A one-time alarm always has a date. Without one, a
 * missed alarm would quietly move to the next day and nobody would hear that it was missed.
 */
data class Alarm(
    val id: Long,
    val time: LocalTime,
    val days: Set<DayOfWeek> = emptySet(),
    val date: LocalDate? = null,
    val enabled: Boolean = true,
    val skipped: Set<LocalDate> = emptySet(),
    val backup: Boolean = true,
    val snoozeMinutes: Int = 9,
    val snoozeLimit: Int = 3,
    /** The sound file, or null for the one inside the app. */
    val sound: String? = null,
    /** When it was last set or changed. It can't have missed anything before that. */
    val since: Instant = Instant.EPOCH,
) {
    init {
        require(id > 0) { "An alarm needs a number above zero" }
        require(time.nano == 0) { "An alarm rings on a whole second" }
        require(days.isEmpty() != (date == null)) { "An alarm repeats on days or rings on one date, not both and not neither" }
        require(snoozeMinutes in 1..60) { "Snooze is 1 to 60 minutes" }
        require(snoozeLimit in 0..20) { "Snooze is allowed 0 to 20 times" }
    }
}

/** One planned ring. [day] is the day it belongs to, also when a clock change moved the moment itself. */
data class Ring(val alarmId: Long, val day: LocalDate, val at: Instant)

object Schedule {
    /** The second, separate ring comes this long after the first. */
    val BACKUP_AFTER: Duration = Duration.ofMinutes(1)

    /** After a restart, a ring that is late by no more than this still sounds. Later than that, it is only reported. */
    val STILL_WORTH_RINGING: Duration = Duration.ofMinutes(30)

    /**
     * The moment at which a wall clock in [zone] shows [time] on [day].
     *
     * - An hour that is skipped in spring: the alarm rings as the clock jumps, so never later than asked.
     * - An hour that comes twice in autumn: it rings the first time, and only then.
     */
    fun moment(day: LocalDate, time: LocalTime, zone: ZoneId): Instant {
        val local = day.atTime(time)
        val gap = zone.rules.getTransition(local)?.takeIf { it.isGap }
        return gap?.instant ?: local.atZone(zone).withEarlierOffsetAtOverlap().toInstant()
    }

    /** The first ring after [now], or null when the alarm is off, over, or completely skipped. */
    fun next(alarm: Alarm, now: Instant, zone: ZoneId): Ring? {
        if (!alarm.enabled) return null
        alarm.date?.let { day ->
            val at = moment(day, alarm.time, zone)
            return if (at > now && day !in alarm.skipped) Ring(alarm.id, day, at) else null
        }
        // Starts a day early for safety. Each skipped date can cost one more week, so this always reaches the next
        // real day.
        val start = now.atZone(zone).toLocalDate().minusDays(1)
        for (offset in 0L..(alarm.skipped.size + 1) * 7L + 1) {
            val day = start.plusDays(offset)
            if (day.dayOfWeek !in alarm.days || day in alarm.skipped) continue
            val at = moment(day, alarm.time, zone)
            if (at > now) return Ring(alarm.id, day, at)
        }
        return null
    }

    /** Every ring after [from] up to and including [to]. Used to find what should have sounded while the phone was off. */
    fun between(alarm: Alarm, from: Instant, to: Instant, zone: ZoneId, limit: Int = 100): List<Ring> {
        val found = mutableListOf<Ring>()
        var at = from
        while (found.size < limit) {
            val ring = next(alarm, at, zone)?.takeIf { it.at <= to } ?: break
            found += ring
            at = ring.at
        }
        return found
    }

    /** A one-time alarm for the next time the clock shows [time]. */
    fun once(id: Long, time: LocalTime, now: Instant, zone: ZoneId): Alarm {
        val today = now.atZone(zone).toLocalDate()
        val day = if (moment(today, time, zone) > now) today else today.plusDays(1)
        return Alarm(id, time, date = day, since = now)
    }

    /** Skips the next ring only. A one-time alarm has nothing to come back to, so it is refused. */
    fun skipNext(alarm: Alarm, now: Instant, zone: ZoneId): Alarm {
        require(alarm.date == null) { "A one-time alarm is turned off, not skipped" }
        val ring = next(alarm, now, zone) ?: return alarm
        return alarm.copy(skipped = alarm.skipped + ring.day)
    }

    /** Forgets skipped dates that are over. Keeps yesterday, because another time zone may still be there. */
    fun tidy(alarm: Alarm, now: Instant, zone: ZoneId): Alarm {
        val oldest = now.atZone(zone).toLocalDate().minusDays(1)
        val kept = alarm.skipped.filterTo(mutableSetOf()) { it >= oldest }
        return if (kept.size == alarm.skipped.size) alarm else alarm.copy(skipped = kept)
    }
}
