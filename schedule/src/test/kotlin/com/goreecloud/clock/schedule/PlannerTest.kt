// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.clock.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.random.Random

class PlannerTest {
    private val zone: ZoneId = ZoneId.of("America/Chicago")
    private val everyDay = DayOfWeek.entries.toSet()
    private fun at(text: String): Instant = LocalDateTime.parse(text).atZone(zone).toInstant()
    private val alarm = Alarm(1, LocalTime.of(6, 40), everyDay)
    private val monday = at("2026-12-28T06:40")
    private fun evening(alarm: Alarm = this.alarm) = Planner.plan(State(listOf(alarm)), at("2026-12-27T22:00"), zone).first

    @Test fun aRingAndItsBackupAreSetSeparately() {
        val plan = Planner.plan(State(listOf(alarm)), at("2026-12-27T22:00"), zone).second
        assertEquals(listOf(Planned(1, monday, monday, false), Planned(1, monday, monday.plusSeconds(60), true)), plan.rings)
        assertEquals(1, Planner.plan(State(listOf(alarm.copy(backup = false))), at("2026-12-27T22:00"), zone).second.rings.size)
    }

    @Test fun aRestartAtTheWrongMomentStillRings() {
        val (state, plan) = Planner.plan(evening(), at("2026-12-28T06:44"), zone, Reason.PHONE_WAS_OFF)
        assertEquals(listOf(monday), plan.late.map { it.at })
        assertNull("It isn't missed yet", state.entry(1, monday))
        // It stays open until it really sounded, also across another restart.
        assertEquals(listOf(monday), Planner.plan(state, at("2026-12-28T06:46"), zone).second.late.map { it.at })
        val sounded = state.record(1, monday) { it.copy(outcome = Outcome.SOUNDED, sounded = at("2026-12-28T06:46")) }
        val (after, quiet) = Planner.plan(sounded, at("2026-12-28T06:47"), zone)
        assertTrue(quiet.late.isEmpty())
        assertEquals(at("2026-12-28T06:47"), after.checkedUntil)
    }

    @Test fun tooLateIsReportedWithItsReason() {
        val (state, plan) = Planner.plan(evening(), at("2026-12-28T09:00"), zone, Reason.PHONE_WAS_OFF)
        assertTrue(plan.late.isEmpty())
        assertEquals(Entry(1, monday, Outcome.MISSED, reason = Reason.PHONE_WAS_OFF), state.entry(1, monday))
        assertEquals("Reported once", state.entries, Planner.plan(state, at("2026-12-28T10:00"), zone).first.entries)
    }

    @Test fun aWeekWithThePhoneOffListsEveryDay() {
        val state = Planner.plan(evening(), at("2027-01-03T12:00"), zone, Reason.PHONE_WAS_OFF).first
        assertEquals(7, state.entries.count { it.outcome == Outcome.MISSED })
    }

    @Test fun aNewAlarmHasMissedNothing() {
        val now = at("2026-12-28T08:00")
        val changed = evening().copy(alarms = listOf(alarm.copy(time = LocalTime.of(7, 0), since = now)))
        val (state, plan) = Planner.plan(changed, now, zone)
        assertTrue(state.entries.isEmpty() && plan.late.isEmpty())
        assertEquals(at("2026-12-29T07:00"), plan.rings.first().at)
    }

    @Test fun aRingThatWasHandledIsNotReported() {
        for (outcome in Outcome.entries - Outcome.PLANNED) {
            val handled = evening().record(1, monday) { it.copy(outcome = outcome) }
            val (state, plan) = Planner.plan(handled, at("2026-12-28T12:00"), zone)
            assertEquals(outcome, state.entry(1, monday)!!.outcome)
            assertTrue(plan.late.isEmpty())
        }
    }

    @Test fun settingTheClockBackLosesNothing() {
        val state = Planner.plan(evening(), at("2026-12-27T20:00"), zone, Reason.CLOCK_WAS_CHANGED).first
        assertTrue(state.entries.isEmpty())
        assertEquals(monday, Planner.plan(state, at("2026-12-27T21:00"), zone).second.rings.first().at)
    }

    @Test fun snoozeRingsAgainWithItsOwnBackup() {
        val snoozed = evening().copy(snoozes = listOf(Snooze(1, monday, at("2026-12-28T06:49")))).record(1, monday) { it.copy(outcome = Outcome.SNOOZED, snoozes = 1) }
        val plan = Planner.plan(snoozed, at("2026-12-28T06:40:30"), zone).second
        assertEquals(listOf(at("2026-12-28T06:49") to false, at("2026-12-28T06:50") to true), plan.rings.take(2).map { it.at to it.backup })
        assertTrue(plan.rings.take(2).all { it.planned == monday })
        // The phone was off when the snooze ended.
        val now = at("2026-12-28T06:55")
        assertEquals(now, Planner.plan(snoozed, now, zone).second.rings.first().at)
        val (late, latePlan) = Planner.plan(snoozed, at("2026-12-28T08:00"), zone, Reason.PHONE_WAS_OFF)
        assertEquals(Outcome.MISSED, late.entry(1, monday)!!.outcome)
        assertTrue(late.snoozes.isEmpty() && latePlan.rings.none { it.planned == monday })
    }

    @Test fun turningAnAlarmOffAlsoEndsItsSnooze() {
        val state = State(listOf(alarm.copy(enabled = false)), listOf(Snooze(1, monday, at("2026-12-28T06:49"))), checkedUntil = monday)
        val (after, plan) = Planner.plan(state, at("2026-12-28T06:41"), zone)
        assertTrue(after.snoozes.isEmpty() && plan.rings.isEmpty())
    }

    @Test fun oldEntriesAreForgottenAfterNinetyDays() {
        val now = at("2026-12-27T22:00")
        val old = Entry(1, now.minusSeconds(91L * 86_400), Outcome.STOPPED)
        val new = Entry(1, now.minusSeconds(89L * 86_400), Outcome.STOPPED)
        assertEquals(listOf(new), Planner.plan(State(listOf(alarm), entries = listOf(old, new)), now, zone).first.entries)
    }

    /** A phone that is switched off, restarted and set at random never loses a ring without a word about it. */
    @Test fun noRingEverDisappears() {
        val dice = Random(42)
        var rang = 0
        var missed = 0
        repeat(300) {
            val alarms = List(dice.nextInt(1, 4)) { n -> Alarm(n + 1L, LocalTime.ofSecondOfDay(dice.nextLong(1440) * 60), everyDay.shuffled(dice).take(dice.nextInt(1, 8)).toSet()) }
            var now = at("2027-03-01T00:00").plusSeconds(dice.nextLong(86_400))
            val start = now
            var (state, plan) = Planner.plan(State(alarms), now, zone)
            repeat(40) {
                // Sleeps through some time. A phone that is on wakes at the next ring, a phone that is off does not.
                val on = dice.nextInt(3) > 0
                val wake = plan.rings.firstOrNull()?.at
                now = if (on && wake != null) wake else now.plusSeconds(dice.nextLong(60, 200_000))
                if (on && wake != null) {
                    val ring = plan.rings.first()
                    state = state.record(ring.alarmId, ring.planned) { it.copy(outcome = Outcome.SOUNDED, sounded = now, byBackup = ring.backup) }
                }
                Planner.plan(state, now, zone, Reason.PHONE_WAS_OFF).let { state = it.first; plan = it.second }
                for (ring in plan.late) state = state.record(ring.alarmId, ring.at) { it.copy(outcome = Outcome.SOUNDED, sounded = now) }
            }
            Planner.plan(state, now, zone, Reason.PHONE_WAS_OFF).let { state = it.first }
            val kept = now.minusSeconds(Planner.KEEP_DAYS * 86_400)
            for (alarm in alarms) for (ring in Schedule.between(alarm, maxOf(start, kept), now, zone, limit = 10_000)) {
                val entry = state.entry(alarm.id, ring.at)
                assertNotNull("$ring has no entry", entry)
                when (entry!!.outcome) {
                    Outcome.SOUNDED -> rang++
                    Outcome.MISSED -> missed++
                    else -> throw AssertionError("$entry")
                }
            }
        }
        println("$rang rings sounded, $missed were reported as missed, none disappeared")
        assertTrue(rang > 1000 && missed > 1000)
    }

    @Test fun savedAndReadBack() {
        val full = State(
            listOf(
                alarm.copy(skipped = setOf(LocalDate.of(2027, 1, 1), LocalDate.of(2026, 12, 31)), sound = "content://media/a b\ncheck 1", since = monday),
                Alarm(9, LocalTime.of(23, 59, 59), date = LocalDate.of(2028, 2, 29), enabled = false, backup = false, snoozeMinutes = 5, snoozeLimit = 0),
            ),
            listOf(Snooze(1, monday, monday.plusSeconds(540))),
            Outcome.entries.zip(Reason.entries) { o, r -> Entry(1, monday.plusSeconds(o.ordinal * 60L), o, monday, true, 2, r) }, monday,
        )
        assertEquals(full, StateText.read(StateText.write(full)))
        assertEquals(State(), StateText.read(StateText.write(State())))
    }

    @Test fun damagedFilesAreRefused() {
        val text = StateText.write(evening().record(1, monday) { it.copy(outcome = Outcome.STOPPED) })
        for (length in 0 until text.length) assertNull("Cut at $length", StateText.read(text.take(length)))
        val dice = Random(1)
        repeat(3000) {
            val spot = dice.nextInt(text.length)
            val other = "0123456789 -\nax".random(dice)
            if (text[spot] != other) assertNull("Changed at $spot", StateText.read(text.substring(0, spot) + other + text.substring(spot + 1)))
        }
        for (junk in listOf("", "\n", "check \n", "check 0\n", "goreecloud-clock 1\n", "x".repeat(StateText.MAX_LENGTH + 1))) assertNull(StateText.read(junk))
    }

    /** The checksum is right here, but the content makes no sense. */
    @Test fun nonsenseWithARightChecksumIsRefused() {
        fun signed(vararg lines: String): String {
            val body = (listOf("goreecloud-clock 1") + lines).joinToString("\n", postfix = "\n")
            return body + "check " + java.util.zip.CRC32().apply { update(body.toByteArray()) }.value.toString(16) + "\n"
        }
        val good = "alarm 1 24000 1,2 - 1 - 1 9 3 - 0"
        assertNotNull(StateText.read(signed("checked 5", good)))
        for (bad in listOf(
            "alarm 1 99999 1,2 - 1 - 1 9 3 - 0", "alarm 1 24000 8 - 1 - 1 9 3 - 0", "alarm 1 24000 - - 1 - 1 9 3 - 0", "alarm 1 24000 1 - 2 - 1 9 3 - 0",
            "alarm 1 24000 1", "alarm x", "alarm", "hello", "checked", "checked 99999999999999999999", "entry 1 5 LOUD - 0 0 NONE", "alarm 1 24000 1,2 - 1 - 1 9 3 xzz 0",
        )) assertNull(bad, StateText.read(signed(bad)))
        assertNull("Two with the same number", StateText.read(signed(good, good)))
        assertNull("Too many", StateText.read(signed(*Array(StateText.MAX_ALARMS + 1) { good.replaceFirst("1", "${it + 1}") })))
        assertNull(StateText.read(signed(good).replace("clock 1", "clock 2")))
    }
}
