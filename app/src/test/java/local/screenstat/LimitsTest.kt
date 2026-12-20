package local.screenstat

import android.content.Context
import androidx.room.Room
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors

class LimitClockTest {
    @Test fun backupPanelLeavesSettingsAndOtherAppsAlone() {
        val guard = ForegroundGuard("limited")
        guard.accept("limited", false)
        assertFalse(guard.matches)
        guard.accept("limited", true)
        guard.accept("com.android.settings", true)
        assertFalse(guard.matches)
        guard.accept("com.android.settings", false)
        assertFalse(guard.matches)
        guard.accept("limited", true)
        guard.accept("previous", false)
        assertTrue(guard.matches)
        guard.accept("other", true)
        assertFalse(guard.matches)
    }

    @Test fun backupOnlyRunsForLostBindingWithAllPermissions() {
        assertTrue(backupAllowed(false, true, true, true))
        assertFalse(backupAllowed(true, true, true, true))
        assertFalse(backupAllowed(false, false, true, true))
        assertFalse(backupAllowed(false, true, false, true))
        assertFalse(backupAllowed(false, true, true, false))
    }

    @Test fun backupChecksAtRemainingTimeOrLocalMidnight() {
        val rule = LimitRule("app", MINUTE)
        val limit = Limit(rule, DaySpend("app", 10, MINUTE - 1200))
        assertEquals(1300L, backupDeadline(100, limit, 2000))
        assertEquals(900L, backupDeadline(100, limit, 900))
        assertEquals(2000L, backupDeadline(100, null, 2000))
        assertEquals(2000L, backupDeadline(100, limit.copy(spend = limit.spend.copy(locked = true)), 2000))
    }

    @Test fun monitorNeverClaimsProtectionForAnUnboundService() {
        val limit = Limit(LimitRule("app", MINUTE), DaySpend("app", 10, MINUTE, locked = true))
        val state = LimitState(mapOf("app" to limit), access = true, loaded = true)
        assertEquals(MonitorStatus.DISCONNECTED, monitorStatus(state, false, null))
        assertEquals(MonitorStatus.ACTIVE, monitorStatus(state, true, null))
        assertEquals(MonitorStatus.UNAVAILABLE, monitorStatus(state.copy(access = false), true, null))
        assertEquals(MonitorStatus.UNAVAILABLE, monitorStatus(state, true, "error"))
        assertEquals(MonitorStatus.WAITING, monitorStatus(LimitState(), true, null))
        assertEquals(MonitorStatus.EMPTY, monitorStatus(state.copy(rules = emptyMap()), true, null))
    }

    @Test fun startupCheckOnlyRunsOnBootAndUpgrade() {
        assertTrue(LimitStartup.handles(android.content.Intent.ACTION_BOOT_COMPLETED))
        assertTrue(LimitStartup.handles(android.content.Intent.ACTION_MY_PACKAGE_REPLACED))
        assertFalse(LimitStartup.handles(android.content.Intent.ACTION_SCREEN_ON))
        assertFalse(LimitStartup.handles(null))
    }

    @Test fun persistedLockDoesNotMeanServiceIsConnected() {
        val limit = Limit(LimitRule("app", MINUTE), DaySpend("app", 10, MINUTE, locked = true))
        val state = LimitState(mapOf("app" to limit), access = true, loaded = true)
        fun status(connected: Boolean, snapshot: LimitState = state) =
            local.screenstat.ui.LimitControl(snapshot, connected, null) {}
        assertTrue(status(false).needsRecovery)
        assertFalse(status(false).enforcing)
        assertTrue(status(true).enforcing)
        assertFalse(status(true).needsRecovery)
        assertTrue(status(true, state.copy(access = false)).needsRecovery)
        assertFalse(status(false, state.copy(rules = emptyMap())).needsRecovery)
    }

    @Test fun uninterruptedSessionNeedsOnlyOneWakeupWithoutAlerts() {
        val rule = LimitRule("app", 60 * MINUTE)
        val spend = DaySpend("app", 10, 50 * MINUTE)
        val next = Limit(rule, spend).nextCheck(12 * 60 * MINUTE)!!
        assertEquals(10 * MINUTE, next)
        val session = Session("app", 10, spend.used!!, 1000)
        assertFalse(reconcile(spend, rule, session.floor(1000 + next - 1, 10)).locked)
        assertTrue(reconcile(spend, rule, session.floor(1000 + next, 10)).locked)
        assertEquals(2000L, Limit(rule, spend).nextCheck(2000L))
    }

    @Test fun schedulingGoesDirectlyToTheNextWarning() {
        val rule = LimitRule("app", 60 * MINUTE, alerts = true)
        val spend = DaySpend("app", 10, 0)
        assertEquals(45 * MINUTE, Limit(rule, spend).nextCheck(60 * MINUTE))
        assertEquals(10 * MINUTE, Limit(rule, spend.copy(used = 45 * MINUTE)).nextCheck(60 * MINUTE))
        assertEquals(MINUTE, Limit(rule, spend.copy(used = 59 * MINUTE)).nextCheck(60 * MINUTE))
    }

    @Test fun pauseAndLockStopCountingBeforeTheNextSession() {
        val time = EventTimeline(0, 1000)
        time.accept(0, Change.RESUME, "app")
        time.accept(100, Change.OFF)
        time.accept(110, Change.LOCK)
        time.accept(300, Change.ON)
        time.accept(500, Change.UNLOCK)
        time.accept(600, Change.PAUSE, "app")
        time.accept(600, Change.RESUME, "other")
        val day = time.finish()
        assertEquals(200L, day.totals.toMap()["app"])
        assertEquals("other", day.foreground)
    }

    @Test fun remainingBudget() {
        val limit = Limit(LimitRule("app", 135 * MINUTE), DaySpend("app", 10, 35 * MINUTE))
        assertEquals(100 * MINUTE, limit.left)
        assertNull(limit.copy(spend = DaySpend("app", 10, null)).left)
    }

    @Test fun dstBoundariesUseLocalCalendar() {
        val zone = ZoneId.of("Europe/Berlin")
        for ((date, length) in listOf("2026-03-29" to 23L, "2026-10-25" to 25L)) {
            val start = LocalDate.parse(date).atStartOfDay(zone).toInstant().toEpochMilli()
            assertEquals(length * 3600000, nextMidnight(start, zone) - start)
        }
    }

    @Test fun monotonicFloorNeverAddsTheSameSessionTwice() {
        val session = Session("app", 10, 5000, 1000)
        val current = DaySpend("app", 10, 7500)
        assertEquals(8000L, reconcile(current, null, session.floor(4000, 10)).used)
        assertEquals(7500L, reconcile(current, null, session.floor(2000, 10)).used)
        assertNull(session.floor(5000, 11))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LimitsTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private lateinit var db: History
    private val dao get() = db.limits()
    private val hour = 60 * MINUTE
    private val rule = LimitRule("app", hour, true)

    @Before fun init() {
        db = Room.inMemoryDatabaseBuilder(context, History::class.java).allowMainThreadQueries().build()
    }
    @After fun close() = db.close()

    @Test fun migrationPreservesRealVersionOneSchemaAndUsage() {
        val name = "migration-test.db"
        val schema = java.io.File("schemas/local.screenstat.History/1.json").bufferedReader().use {
            JSONObject(it.readText()).getJSONObject("database")
        }
        context.openOrCreateDatabase(name, 0, null).use { sql ->
            val entities = schema.getJSONArray("entities")
            repeat(entities.length()) {
                val entity = entities.getJSONObject(it)
                sql.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", entity.getString("tableName")))
            }
            val setup = schema.getJSONArray("setupQueries")
            repeat(setup.length()) { sql.execSQL(setup.getString(it)) }
            sql.execSQL("INSERT INTO days(day,zone,updated,incomplete,closed) VALUES(10,'UTC',500,0,1)")
            sql.execSQL("INSERT INTO durations(day,pkg,ms) VALUES(10,'app',12345)")
            sql.execSQL("INSERT INTO apps(pkg,name) VALUES('app','Example')")
            sql.version = 1
        }
        fun reopen(block: (History) -> Unit) {
            val instance = Room.databaseBuilder(context, History::class.java, name).allowMainThreadQueries().build()
            try { block(instance) } finally { instance.close() }
        }
        reopen {
            assertEquals(12345L, it.dao().rows(10).single().ms)
            assertEquals("Example", it.dao().label("app"))
            assertTrue(it.limits().rules().isEmpty())
            it.limits().change("app", 10, hour, rule, true)
            it.dao().clearDays()
        }
        reopen {
            assertTrue(it.dao().rows(10).isEmpty())
            assertTrue(it.limits().spend("app", 10)!!.locked)
            assertEquals(rule, it.limits().rule("app"))
        }
    }

    @Test fun priorUsageAndDeleteBeforeLimit() {
        assertEquals(Decision.SAVED, dao.change("app", 1, hour - 1000, rule, false))
        assertEquals(Decision.SAVED, dao.change("app", 1, hour - 1000, null, false))
        assertNull(dao.rule("app"))
        dao.change("app", 1, 0, rule, false)
        assertEquals(hour - 1000, dao.spend("app", 1)!!.used)
    }

    @Test fun alreadyExhaustedNewRuleRequiresConfirmationAndCannotBeRecreated() {
        assertEquals(Decision.CONFIRM, dao.change("app", 1, hour + 500, rule, false))
        assertNull(dao.rule("app"))
        assertEquals(Decision.SAVED, dao.change("app", 1, hour + 500, rule, true))
        assertEquals(Decision.LOCKED, dao.change("app", 1, 0, rule.copy(budget = hour * 2), true))
        assertEquals(hour + 500, dao.spend("app", 1)!!.used)
        assertEquals(Decision.SAVED, dao.change("other", 1, 0, rule.copy(pkg = "other"), false))
        assertFalse(dao.spend("other", 1)!!.locked)
    }

    @Test fun exhaustedAtSaveCannotBeReplacedOrDeletedEvenByConfirmation() {
        dao.change("app", 1, hour - 1000, rule, false)
        assertEquals(Decision.LOCKED, dao.change("app", 1, hour, rule.copy(budget = hour * 2), true))
        assertEquals(Decision.LOCKED, dao.change("app", 1, 0, null, true))
        assertEquals(hour, dao.spend("app", 1)!!.used)
        assertEquals(rule, dao.rule("app"))
        dao.expire(2)
        assertNull(dao.spend("app", 1))
        assertFalse(dao.observe("app", 2, null).locked)
        assertEquals(rule, dao.rule("app"))
    }

    @Test fun confirmationAndCancellationAreDistinct() {
        dao.change("app", 1, 35 * MINUTE, rule, false)
        val lower = rule.copy(budget = 30 * MINUTE)
        assertEquals(Decision.CONFIRM, dao.change("app", 1, null, lower, false))
        assertEquals(rule, dao.rule("app"))
        assertFalse(dao.spend("app", 1)!!.locked)
        assertEquals(Decision.SAVED, dao.change("app", 1, null, lower, true))
        assertTrue(dao.spend("app", 1)!!.locked)
        assertEquals(Decision.INVALID, dao.change("other", 1, 0, LimitRule("other", 0), false))
    }

    @Test fun concurrentEditAndExhaustionRemainLocked() {
        dao.change("app", 1, 0, rule, false)
        val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(3)
        try {
            val tasks = listOf(
                pool.submit { start.await(); dao.observe("app", 1, hour) },
                pool.submit { start.await(); dao.change("app", 1, hour, rule.copy(budget = hour * 2), true) },
                pool.submit { start.await(); dao.change("app", 1, hour, null, false) })
            start.countDown()
            tasks.forEach { it.get(10, java.util.concurrent.TimeUnit.SECONDS) }
            assertTrue(dao.spend("app", 1)!!.locked)
            assertEquals(rule, dao.rule("app"))
        } finally { pool.shutdownNow() }
    }

    @Test fun warningsSkipMissedThresholdsAndAreNotRepeated() {
        dao.change("app", 1, hour - 10 * MINUTE, rule, false)
        assertNull(dao.claimAlert("app", 1))
        dao.observe("app", 1, hour - 5 * MINUTE)
        assertEquals(5 * MINUTE, dao.claimAlert("app", 1))
        assertNull(dao.claimAlert("app", 1))
        dao.observe("app", 1, hour)
        assertEquals(0L, dao.claimAlert("app", 1))
        assertNull(dao.claimAlert("app", 1))
    }
}
