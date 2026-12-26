// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.clock.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.TUESDAY
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.random.Random

private val CHICAGO: ZoneId = ZoneId.of("America/Chicago")
private val EVERY_DAY = DayOfWeek.entries.toSet()
private fun at(text: String, zone: ZoneId = CHICAGO): Instant = LocalDateTime.parse(text).atZone(zone).toInstant()

class ScheduleTest {
    private val zones = listOf(
        "America/Chicago", "America/St_Johns", "America/Sao_Paulo", "Europe/Berlin", "Africa/Casablanca", "Asia/Kolkata", "Asia/Kathmandu",
        "Australia/Lord_Howe", "Pacific/Chatham", "Pacific/Kiritimati", "UTC",
    ).map(ZoneId::of)

    /** Finds the moment without the code under test: looks at a clock on the wall every minute of that day. */
    private fun byLooking(day: LocalDate, time: LocalTime, zone: ZoneId): Instant {
        var look = day.atStartOfDay(zone).toInstant()
        while (true) {
            val wall = look.atZone(zone)
            if (wall.toLocalDate() == day && !wall.toLocalTime().isBefore(time)) return look
            look = look.plusSeconds(60)
            check(look.atZone(zone).toLocalDate() <= day) { "The clock never showed $time on $day in $zone" }
        }
    }

    @Test fun everyMomentMatchesAClockOnTheWall() {
        val dice = Random(20261226)
        var compared = 0
        for (zone in zones) {
            // Every day on which this zone changes its clock, the days around it, and some ordinary days.
            val changes = generateSequence(zone.rules.nextTransition(at("2025-12-31T00:00", zone))) { zone.rules.nextTransition(it.instant) }
                .takeWhile { it.instant < at("2030-01-01T00:00", zone) }.map { it.dateTimeBefore.toLocalDate() }.toList()
            val days = changes.flatMap { listOf(it.minusDays(1), it, it.plusDays(1)) } + List(12) { LocalDate.of(2026, 1, 1).plusDays(dice.nextLong(1500)) } + LocalDate.of(2028, 2, 29)
            for (day in days.toSet()) for (minute in listOf(0, 1, 90, 119, 120, 150, 179, 180, 400, 1439) + List(3) { dice.nextInt(1440) }) {
                val time = LocalTime.ofSecondOfDay(minute * 60L)
                // At midnight a clock can already show a later time, and then the earliest later moment is right.
                assertEquals("$day $time $zone", byLooking(day, time, zone), Schedule.moment(day, time, zone))
                compared++
            }
        }
        println("Compared $compared moments in ${zones.size} time zones")
        assertTrue(compared > 3000)
    }

    @Test fun springAndAutumnInChicago() {
        val alarm = Alarm(1, LocalTime.of(2, 30), EVERY_DAY)
        // March 14, 2027: 2:00 becomes 3:00. There is no 2:30.
        assertEquals(at("2027-03-14T03:00"), Schedule.next(alarm, at("2027-03-14T00:00"), CHICAGO)!!.at)
        // November 7, 2027: 1:30 comes twice. It rings once, the first time.
        val early = alarm.copy(time = LocalTime.of(1, 30))
        val first = Schedule.next(early, at("2027-11-07T00:00"), CHICAGO)!!
        assertEquals("2027-11-07T06:30:00Z", first.at.toString())
        assertEquals("2027-11-08T07:30:00Z", Schedule.next(early, first.at, CHICAGO)!!.at.toString())
    }

    @Test fun neverInThePastAndNeverLost() {
        val dice = Random(7)
        repeat(4000) {
            val zone = zones.random(dice)
            val now = Instant.ofEpochSecond(dice.nextLong(1_798_000_000, 1_930_000_000))
            val days = EVERY_DAY.shuffled(dice).take(dice.nextInt(1, 8)).toSet()
            val today = now.atZone(zone).toLocalDate()
            val skipped = List(dice.nextInt(0, 12)) { today.plusDays(dice.nextLong(-3, 40)) }.toSet()
            val alarm = Alarm(1, LocalTime.ofSecondOfDay(dice.nextLong(86_400)), days, skipped = skipped)
            val ring = Schedule.next(alarm, now, zone)!!
            assertTrue(ring.at > now)
            assertTrue(ring.day.dayOfWeek in days && ring.day !in skipped)
            // No earlier day would have been right.
            var day = today.minusDays(1)
            while (day < ring.day) {
                if (day.dayOfWeek in days && day !in skipped) assertFalse(Schedule.moment(day, alarm.time, zone) > now)
                day = day.plusDays(1)
            }
            // Asking again from any point before the ring gives the same ring.
            val between = now.plusMillis(dice.nextLong(Duration.between(now, ring.at).toMillis()))
            assertEquals(ring, Schedule.next(alarm, between, zone))
        }
    }

    @Test fun aYearHasOneRingForEachDay() {
        for (zone in zones) {
            val from = at("2027-01-01T00:00", zone)
            val rings = Schedule.between(Alarm(1, LocalTime.of(2, 15), EVERY_DAY), from, at("2028-01-01T00:00", zone), zone, limit = 1000)
            assertEquals("$zone", 365, rings.size)
            assertEquals(365, rings.map { it.day }.toSet().size)
        }
    }

    @Test fun skippingComesBackByItself() {
        val alarm = Alarm(1, LocalTime.of(6, 40), setOf(MONDAY, TUESDAY))
        val now = at("2026-12-26T05:20")
        val skipped = Schedule.skipNext(alarm, now, CHICAGO)
        assertEquals(LocalDate.of(2026, 12, 29), Schedule.next(skipped, now, CHICAGO)!!.day)
        assertEquals(LocalDate.of(2027, 1, 4), Schedule.next(skipped, at("2026-12-30T00:00"), CHICAGO)!!.day)
        assertEquals(emptySet<LocalDate>(), Schedule.tidy(skipped, at("2026-12-30T12:00"), CHICAGO).skipped)
        assertEquals(skipped, Schedule.tidy(skipped, at("2026-12-29T12:00"), CHICAGO))
        assertThrows(IllegalArgumentException::class.java) { Schedule.skipNext(Alarm(1, LocalTime.NOON, date = LocalDate.of(2027, 1, 1)), now, CHICAGO) }
    }

    @Test fun oneTimeAlarmRingsOnceAndNeverMoves() {
        val evening = at("2026-12-26T22:00")
        val alarm = Schedule.once(1, LocalTime.of(6, 40), evening, CHICAGO)
        assertEquals(LocalDate.of(2026, 12, 27), alarm.date)
        assertEquals(at("2026-12-27T06:40"), Schedule.next(alarm, evening, CHICAGO)!!.at)
        assertNull(Schedule.next(alarm, at("2026-12-27T06:40"), CHICAGO))
        assertEquals(LocalDate.of(2026, 12, 26), Schedule.once(1, LocalTime.of(22, 1), evening, CHICAGO).date)
        assertEquals("The same minute means tomorrow", LocalDate.of(2026, 12, 27), Schedule.once(1, LocalTime.of(22, 0), evening, CHICAGO).date)
    }

    @Test fun offMeansOff() = assertNull(Schedule.next(Alarm(1, LocalTime.NOON, setOf(SUNDAY), enabled = false), at("2026-12-26T00:00"), CHICAGO))

    @Test fun impossibleAlarmsAreRefused() {
        val noon = LocalTime.NOON
        val wrong = listOf<() -> Alarm>(
            { Alarm(1, noon) }, { Alarm(1, noon, EVERY_DAY, LocalDate.of(2027, 1, 1)) }, { Alarm(0, noon, EVERY_DAY) },
            { Alarm(1, noon, EVERY_DAY, snoozeMinutes = 0) }, { Alarm(1, noon, EVERY_DAY, snoozeLimit = -1) }, { Alarm(1, noon.plusNanos(1), EVERY_DAY) },
        )
        for (make in wrong) assertTrue(runCatching { make() }.exceptionOrNull() is IllegalArgumentException)
    }
}
