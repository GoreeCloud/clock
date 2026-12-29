// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.clock

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.goreecloud.clock.ring.Checks
import com.goreecloud.clock.ring.Engine
import com.goreecloud.clock.ring.Problem
import com.goreecloud.clock.ring.RingService
import com.goreecloud.clock.ring.Slot
import com.goreecloud.clock.ring.Sound
import com.goreecloud.clock.schedule.Alarm
import com.goreecloud.clock.schedule.Entry
import com.goreecloud.clock.schedule.Outcome
import com.goreecloud.clock.schedule.Reason
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Real alarms on a test phone. Each test starts with an empty app. A skipped test also counts as passed for Android, so
 * each one writes "finished" at its end, and ci/ring.sh looks for that.
 */
@RunWith(AndroidJUnit4::class)
class EngineTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val engine = Engine(context)
    private val everyDay = DayOfWeek.entries.toSet()
    private val gentle = InstrumentationRegistry.getArguments().getString("gentle") == "true"

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes().decodeToString() }.trim()

    private fun say(text: String) = Log.i("ClockTest", text)
    private fun finished(name: String) = say("finished $name")

    private fun ringIn(seconds: Long, change: (Alarm) -> Alarm = { it }): Instant {
        val at = LocalDateTime.now().plusSeconds(seconds).truncatedTo(ChronoUnit.SECONDS)
        engine.set(change(Alarm(1, LocalTime.of(at.hour, at.minute, at.second), everyDay)))
        return at.atZone(ZoneId.systemDefault()).toInstant()
    }

    private fun waitFor(what: String, seconds: Long, test: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + seconds * 1000
        while (SystemClock.elapsedRealtime() < end) {
            if (test()) return
            SystemClock.sleep(100)
        }
        throw AssertionError("$what did not happen in $seconds seconds. State: ${engine.state()}")
    }

    private fun entry(at: Instant): Entry? = engine.state().entry(1, at)
    private fun waitForSound(at: Instant, seconds: Long): Entry {
        waitFor("The sound", seconds) { entry(at)?.outcome == Outcome.SOUNDED }
        return entry(at)!!.also { say("planned ${it.planned}, sounded ${Duration.between(it.planned, it.sounded).toMillis()} ms later, $it") }
    }

    /** Presses the button in the notification, as a person would. */
    private fun press(button: Int) {
        val notifications = context.getSystemService(NotificationManager::class.java)
        waitFor("The notification", 5) { notifications.activeNotifications.isNotEmpty() }
        val action = notifications.activeNotifications.first().notification.actions.first { it.title == context.getString(button) }
        action.actionIntent.send()
    }

    private fun isSounding() = context.getSystemService(AudioManager::class.java).activePlaybackConfigurations.any { it.audioAttributes.usage == android.media.AudioAttributes.USAGE_ALARM }

    /**
     * Starting a test stops the app first, and Android then removes the alarms of a stopped app. On a busy phone that
     * comes seconds later and would remove the alarms of the test. So this waits until it is over.
     */
    @Before fun settle() {
        when {
            Build.VERSION.SDK_INT >= 34 -> shell("timeout 120 am wait-for-broadcast-barrier")
            Build.VERSION.SDK_INT >= 31 -> shell("timeout 120 am wait-for-broadcast-idle")
            else -> SystemClock.sleep(15_000)
        }
    }

    /** Also after a test that failed, so that it cannot spoil the next one. */
    @After fun wakeUp() {
        if (gentle) return
        shell("dumpsys deviceidle unforce")
        shell("dumpsys battery reset")
    }

    @Test fun onTimeWhileThePhoneSleeps() {
        shell("input keyevent KEYCODE_SLEEP")
        // On a person's own phone, only the screen goes off. Deep sleep is forced on test phones only.
        if (!gentle) {
            shell("dumpsys battery unplug")
            // Plain Android images come with deep sleep switched off.
            shell("dumpsys deviceidle enable deep")
            val answer = shell("dumpsys deviceidle force-idle deep")
            assertEquals("The phone does not sleep deeply: $answer", "IDLE", shell("dumpsys deviceidle get deep"))
        }
        val at = ringIn(20)
        assertTrue(engine.isNextRingSet())
        val entry = waitForSound(at, 30)
        assertTrue("It was late: $entry", Duration.between(at, entry.sounded) in Duration.ZERO..Duration.ofSeconds(2))
        assertFalse(entry.byBackup)
        assertEquals(Reason.NONE, entry.reason)
        assertTrue(isSounding())
        press(R.string.stop)
        waitFor("Stopping", 5) { entry(at)?.outcome == Outcome.STOPPED && !isSounding() }
        // The backup of this ring is gone: well after its time, there is still silence.
        SystemClock.sleep(65_000)
        assertFalse(isSounding())
        assertEquals(1, engine.state().entries.size)
        assertTrue("Tomorrow's ring is set", engine.isNextRingSet())
        finished("onTimeWhileThePhoneSleeps")
    }

    @Test fun theBackupRingsWhenTheFirstIsSilent() {
        Sound.silentForTest = true
        val at = ringIn(5)
        SystemClock.sleep(15_000)
        assertEquals("Nothing was heard, so nothing is called sounded", Outcome.PLANNED, entry(at)?.outcome)
        Sound.silentForTest = false
        val entry = waitForSound(at, 70)
        assertTrue(entry.byBackup)
        assertEquals(Reason.FIRST_RING_SILENT, entry.reason)
        val late = Duration.between(at, entry.sounded).toMillis()
        assertTrue("$late ms", late in 60_000..63_000)
        press(R.string.stop)
        waitFor("Stopping", 5) { !isSounding() }
        finished("theBackupRingsWhenTheFirstIsSilent")
    }

    @Test fun aLostBackupIsReplaced() {
        Sound.silentStartObservedForTest = false
        Sound.silentForTest = true
        val at = try {
            val planned = ringIn(5)
            // begin() saves an entry before the player is prepared. Do not release the forced silence yet.
            waitFor("The first sound was prepared but suppressed", 15) { Sound.silentStartObservedForTest }
            assertEquals(Outcome.PLANNED, entry(planned)?.outcome)
            assertFalse(isSounding())
            // As if Android had lost it. Check that it really is gone before letting Clock try again.
            val backup = engine.place(1, Slot.BACKUP, planned, PendingIntent.FLAG_NO_CREATE)!!
            context.getSystemService(AlarmManager::class.java).cancel(backup)
            backup.cancel()
            assertTrue("Android still holds the backup", engine.place(1, Slot.BACKUP, planned, PendingIntent.FLAG_NO_CREATE) == null)
            say("First sound suppressed; Android backup cancelled")
            planned
        } finally {
            Sound.silentForTest = false
            Sound.silentStartObservedForTest = false
        }
        val entry = waitForSound(at, 75)
        assertTrue(entry.byBackup)
        assertEquals(Reason.FIRST_RING_SILENT, entry.reason)
        val late = Duration.between(at, entry.sounded).toMillis()
        assertTrue("$late ms", late in 61_000..65_000)
        press(R.string.stop)
        waitFor("Stopping", 5) { !isSounding() }
        finished("aLostBackupIsReplaced")
    }

    @Test fun aMissingSoundFileIsReplaced() {
        val at = ringIn(5) { it.copy(sound = "content://com.goreecloud.nowhere/gone") }
        assertTrue(Problem.SOUND_FILE_MISSING in Checks(context).problems())
        val entry = waitForSound(at, 15)
        assertEquals(Reason.SOUND_FILE_MISSING, entry.reason)
        assertFalse(entry.byBackup)
        assertTrue(Duration.between(at, entry.sounded) < Duration.ofSeconds(6))
        press(R.string.stop)
        waitFor("Stopping", 5) { !isSounding() }
        finished("aMissingSoundFileIsReplaced")
    }

    @Test fun snoozeRingsAgain() {
        val at = ringIn(5) { it.copy(snoozeMinutes = 1, snoozeLimit = 1) }
        waitForSound(at, 15)
        press(R.string.snooze)
        waitFor("The snooze", 5) { entry(at)?.outcome == Outcome.SNOOZED && !isSounding() }
        val until = engine.state().snoozes.single().until
        waitFor("The second ring", 70) { entry(at)?.outcome == Outcome.SOUNDED && isSounding() }
        val late = Duration.between(until, Instant.now()).toMillis()
        say("snooze ended $until, heard $late ms later")
        assertTrue("$late ms", late in 0..3_000)
        assertEquals(1, entry(at)!!.snoozes)
        // It may be snoozed once. Asking again stops it.
        press(R.string.snooze)
        waitFor("The end", 5) { entry(at)?.outcome == Outcome.STOPPED && !isSounding() }
        finished("snoozeRingsAgain")
    }

    @Test fun nobodyAnswers() {
        RingService.ringForMillis = 6_000
        val at = ringIn(5) { it.copy(snoozeLimit = 0) }
        waitForSound(at, 15)
        waitFor("Giving up", 15) { entry(at)?.outcome == Outcome.UNANSWERED && !isSounding() }
        finished("nobodyAnswers")
    }

    /** Android refuses some of these ways without a word, depending on its version. So whoever calls this looks at the result. */
    private fun setVolume(level: Int) {
        if (Build.VERSION.SDK_INT < 31) context.getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_ALARM, level, 0)
        shell("cmd audio set-volume 4 $level")
        if (!gentle) shell("su 0 cmd media_session volume --stream 4 --set $level")
    }

    @Test fun volumeAtZeroIsRaisedAndPutBack() {
        val audio = context.getSystemService(AudioManager::class.java)
        // Most phones do not go below 1. Android ignores a lower number without a word, so ask for the lowest one it has.
        val lowest = audio.getStreamMinVolume(AudioManager.STREAM_ALARM)
        val before = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        setVolume(lowest)
        waitFor("The lowest volume", 5) { audio.getStreamVolume(AudioManager.STREAM_ALARM) == lowest }
        say("lowest alarm volume on this phone: $lowest" + if (lowest > 0) ", so raising it from zero is not proven here" else "")
        val at = ringIn(6)
        assertEquals(lowest == 0, Problem.VOLUME_IS_ZERO in Checks(context).problems())
        val entry = waitForSound(at, 15)
        assertTrue(audio.getStreamVolume(AudioManager.STREAM_ALARM) > 0)
        assertEquals(if (lowest == 0) Reason.VOLUME_WAS_ZERO else Reason.NONE, entry.reason)
        press(R.string.stop)
        waitFor("The old volume", 5) { !isSounding() && audio.getStreamVolume(AudioManager.STREAM_ALARM) == lowest }
        setVolume(before)
        waitFor("The volume from before the test", 5) { audio.getStreamVolume(AudioManager.STREAM_ALARM) == before }
        finished("volumeAtZeroIsRaisedAndPutBack")
    }

    /** Total silence, which not even alarms get through. Android 10 has no command for it, so there the app is allowed to ask. */
    private fun silence(on: Boolean) {
        if (Build.VERSION.SDK_INT >= 30) {
            shell("cmd notification set_dnd ${if (on) "none" else "off"}")
        } else {
            shell("cmd notification allow_dnd ${context.packageName}")
            val filter = if (on) NotificationManager.INTERRUPTION_FILTER_NONE else NotificationManager.INTERRUPTION_FILTER_ALL
            context.getSystemService(NotificationManager::class.java).setInterruptionFilter(filter)
        }
    }

    @Test fun totalSilenceIsNotCalledRinging() {
        silence(true)
        try {
            waitFor("Total silence", 10) { Problem.DO_NOT_DISTURB_IS_SILENT in Checks(context).problems() }
            val at = ringIn(4)
            waitFor("The honest answer", 80) { entry(at)?.outcome == Outcome.MISSED }
            assertEquals(Reason.DO_NOT_DISTURB, entry(at)!!.reason)
        } finally {
            silence(false)
        }
        press(R.string.stop)
        finished("totalSilenceIsNotCalledRinging")
    }

    @Test fun twoAlarmsAtOnceAndADeletedOne() {
        val at = ringIn(8)
        val first = engine.state().alarms.single()
        engine.set(first.copy(id = 2))
        engine.set(first.copy(id = 3))
        engine.delete(3)
        waitForSound(at, 20)
        waitFor("The second alarm", 5) { engine.state().entry(2, at)?.outcome == Outcome.SOUNDED }
        press(R.string.stop)
        waitFor("Both stopping", 5) { listOf(1L, 2L).all { engine.state().entry(it, at)?.outcome == Outcome.STOPPED } && !isSounding() }
        assertEquals(null, engine.state().entry(3, at))
        finished("twoAlarmsAtOnceAndADeletedOne")
    }

    @Test fun theChecksFindNothingWrong() {
        ringIn(3_600)
        assertEquals("Only the battery limits of a new app", emptySet<Problem>(), Checks(context).problems() - Problem.BATTERY_LIMITED)
        finished("theChecksFindNothingWrong")
    }

    /** After this, ci/ring.sh restarts the phone or kills the app, and reads the saved state from outside. */
    @Test fun setForLater() {
        val at = ringIn(InstrumentationRegistry.getArguments().getString("seconds")!!.toLong())
        say("set for $at")
        finished("setForLater")
    }
}
