// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.clock.schedule

import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.zip.CRC32

/**
 * The saved form: plain lines, a version in front and a checksum at the end. A file that was cut short or damaged is
 * refused, so the copy from before can be used. The checksum finds accidents. It is not protection against a person.
 */
object StateText {
    private const val HEAD = "goreecloud-clock 1"
    const val MAX_ALARMS = 200
    const val MAX_LENGTH = 1_000_000

    fun write(state: State): String {
        val body = buildString {
            appendLine(HEAD)
            appendLine("checked ${state.checkedUntil.toEpochMilli()}")
            for (a in state.alarms) appendLine(
                listOf<Any>(
                    "alarm", a.id, a.time.toSecondOfDay(), a.days.map { it.value }.sorted().list(), a.date?.toEpochDay() ?: "-", a.enabled.bit(),
                    a.skipped.map { it.toEpochDay() }.sorted().list(), a.backup.bit(), a.snoozeMinutes, a.snoozeLimit, a.sound?.let(::hide) ?: "-",
                    a.since.toEpochMilli(),
                ).joinToString(" "),
            )
            for (s in state.snoozes) appendLine("snooze ${s.alarmId} ${s.planned.toEpochMilli()} ${s.until.toEpochMilli()}")
            for (e in state.entries) appendLine("entry ${e.alarmId} ${e.planned.toEpochMilli()} ${e.outcome} ${e.sounded?.toEpochMilli() ?: "-"} ${e.byBackup.bit()} ${e.snoozes} ${e.reason}")
        }
        return body + "check ${sum(body)}\n"
    }

    /** Returns null for anything that is not complete and valid. */
    fun read(text: String): State? = try {
        parse(text)
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: DateTimeException) {
        null
    } catch (_: IndexOutOfBoundsException) {
        null
    } catch (_: ArithmeticException) {
        null
    }

    private fun parse(text: String): State? {
        if (text.length > MAX_LENGTH || !text.endsWith("\n")) return null
        val cut = text.lastIndexOf("check ")
        if (cut <= 0 || text.substring(cut) != "check ${sum(text.substring(0, cut))}\n") return null
        val lines = text.substring(0, cut).lines().filter { it.isNotEmpty() }
        if (lines.firstOrNull() != HEAD) return null
        val alarms = mutableListOf<Alarm>()
        val snoozes = mutableListOf<Snooze>()
        val entries = mutableListOf<Entry>()
        var checked = Instant.EPOCH
        for (line in lines.drop(1)) {
            val p = line.split(" ")
            when (p[0]) {
                "checked" -> checked = p[1].moment()
                "alarm" -> alarms += Alarm(
                    id = p[1].toLong(), time = LocalTime.ofSecondOfDay(p[2].toLong()),
                    days = p[3].items().mapTo(mutableSetOf()) { DayOfWeek.of(it.toInt()) },
                    date = p[4].orNull()?.let { LocalDate.ofEpochDay(it.toLong()) }, enabled = p[5].yes(),
                    skipped = p[6].items().mapTo(mutableSetOf()) { LocalDate.ofEpochDay(it.toLong()) }, backup = p[7].yes(),
                    snoozeMinutes = p[8].toInt(), snoozeLimit = p[9].toInt(), sound = p[10].orNull()?.let(::show), since = p[11].moment(),
                )
                "snooze" -> snoozes += Snooze(p[1].toLong(), p[2].moment(), p[3].moment())
                "entry" -> entries += Entry(p[1].toLong(), p[2].moment(), Outcome.valueOf(p[3]), p[4].orNull()?.moment(), p[5].yes(), p[6].toInt(), Reason.valueOf(p[7]))
                else -> return null
            }
        }
        return if (alarms.size > MAX_ALARMS) null else State(alarms, snoozes, entries, checked)
    }

    private fun sum(text: String) = CRC32().apply { update(text.toByteArray()) }.value.toString(16)
    private fun Collection<Any>.list() = if (isEmpty()) "-" else joinToString(",")
    private fun String.items() = if (this == "-") emptyList() else split(",")
    private fun String.orNull() = takeIf { it != "-" }
    private fun String.moment(): Instant = Instant.ofEpochMilli(toLong())
    private fun Boolean.bit() = if (this) 1 else 0
    private fun String.yes() = when (this) {
        "1" -> true
        "0" -> false
        else -> throw IllegalArgumentException("Neither yes nor no")
    }

    // A file address can hold spaces and line ends. Written as hex, it cannot break out of its line.
    private fun hide(text: String) = "x" + text.toByteArray().joinToString("") { "%02x".format(it) }
    private fun show(text: String): String {
        require(text.startsWith("x") && text.length % 2 == 1) { "Not a hidden text" }
        return String(text.drop(1).chunked(2).map { it.toInt(16).toByte() }.toByteArray())
    }
}
