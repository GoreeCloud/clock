// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.clock.schedule

import java.time.Instant
import java.time.ZoneId

/** How a ring went. The app chooses the words that people see. */
enum class Outcome {
    /** Planned, and nothing else is known yet. */
    PLANNED,

    /** Android confirmed that the sound was playing. */
    SOUNDED,
    SNOOZED,
    STOPPED,

    /** It sounded until the time was up, and nobody reacted. */
    UNANSWERED,
    MISSED,
}

/** Why a ring was late, silent or missed. [UNKNOWN] is an honest answer and is never replaced by a guess. */
enum class Reason { NONE, FIRST_RING_SILENT, SOUND_FILE_MISSING, VOLUME_WAS_ZERO, DO_NOT_DISTURB, BLOCKED_BY_ANDROID, PHONE_WAS_OFF, CLOCK_WAS_CHANGED, UNKNOWN }

data class Entry(
    val alarmId: Long,
    val planned: Instant,
    val outcome: Outcome = Outcome.PLANNED,
    val sounded: Instant? = null,
    val byBackup: Boolean = false,
    val snoozes: Int = 0,
    val reason: Reason = Reason.NONE,
)

data class Snooze(val alarmId: Long, val planned: Instant, val until: Instant)

/**
 * Everything the engine needs to ring, in one value. It is saved as a whole, so a crash leaves either the old or the
 * new state and never half of one.
 */
data class State(
    val alarms: List<Alarm> = emptyList(),
    val snoozes: List<Snooze> = emptyList(),
    val entries: List<Entry> = emptyList(),
    /** Up to here, every ring has been accounted for. */
    val checkedUntil: Instant = Instant.EPOCH,
) {
    init {
        require(alarms.map { it.id }.toSet().size == alarms.size) { "Two alarms have the same number" }
    }

    fun entry(alarmId: Long, planned: Instant): Entry? = entries.find { it.alarmId == alarmId && it.planned == planned }

    /** Changes one entry, or adds it when it is new. */
    fun record(alarmId: Long, planned: Instant, change: (Entry) -> Entry): State {
        val old = entry(alarmId, planned)
        val new = change(old ?: Entry(alarmId, planned))
        return copy(entries = if (old == null) entries + new else entries.map { if (it === old) new else it })
    }

    fun withoutSnooze(alarmId: Long) = copy(snoozes = snoozes.filterNot { it.alarmId == alarmId })
}

data class Planned(val alarmId: Long, val planned: Instant, val at: Instant, val backup: Boolean)

/** What Android has to be asked for. [late] rings were due while the phone could not ring, and are still worth it. */
data class Plan(val rings: List<Planned>, val late: List<Ring>)

object Planner {
    /** Entries older than this many days are removed. */
    const val KEEP_DAYS = 90L

    /**
     * Accounts for the time since the last look, and says what to set now. [why] is the best known reason for a ring
     * that did not happen.
     */
    fun plan(state: State, now: Instant, zone: ZoneId, why: Reason = Reason.UNKNOWN): Pair<State, Plan> {
        var next = state
        val worthIt = now.minus(Schedule.STILL_WORTH_RINGING)
        fun missed(alarmId: Long, planned: Instant) {
            next = next.record(alarmId, planned) { it.copy(outcome = Outcome.MISSED, reason = why) }
        }

        val open = mutableListOf<Ring>()
        // On the very first look there is no past.
        if (state.checkedUntil != Instant.EPOCH) for (alarm in state.alarms) {
            // The clock may have been set back. Then there is nothing to account for.
            for (ring in Schedule.between(alarm, maxOf(state.checkedUntil, alarm.since), now, zone)) {
                val known = next.entry(alarm.id, ring.at)
                if (known != null && known.outcome != Outcome.PLANNED) continue
                if (ring.at >= worthIt) open += ring else missed(alarm.id, ring.at)
            }
        }
        // Only the newest late ring of an alarm sounds. An older one within the half hour would only repeat it.
        val late = open.groupBy { it.alarmId }.map { (_, rings) -> rings.maxBy { it.at } }
        for (ring in open - late.toSet()) missed(ring.alarmId, ring.at)

        val snoozes = next.snoozes.filter { snooze ->
            val wanted = next.alarms.any { it.id == snooze.alarmId && it.enabled }
            if (wanted && snooze.until < worthIt) missed(snooze.alarmId, snooze.planned)
            wanted && snooze.until >= worthIt
        }

        val alarms = next.alarms.map { Schedule.tidy(it, now, zone) }
        val rings = mutableListOf<Planned>()
        fun add(alarm: Alarm, planned: Instant, at: Instant) {
            rings += Planned(alarm.id, planned, at, backup = false)
            if (alarm.backup) rings += Planned(alarm.id, planned, at.plus(Schedule.BACKUP_AFTER), backup = true)
        }
        for (alarm in alarms) Schedule.next(alarm, now, zone)?.let { add(alarm, it.at, it.at) }
        for (snooze in snoozes) add(alarms.first { it.id == snooze.alarmId }, snooze.planned, maxOf(snooze.until, now))

        // A late ring stays open until it sounds, so the next look starts just before it.
        val checked = late.minOfOrNull { it.at.minusMillis(1) } ?: now
        val oldest = now.minusSeconds(KEEP_DAYS * 24 * 3600)
        return next.copy(alarms = alarms, snoozes = snoozes, entries = next.entries.filter { it.planned >= oldest }, checkedUntil = checked) to
            Plan(rings.sortedBy { it.at }, late)
    }
}
