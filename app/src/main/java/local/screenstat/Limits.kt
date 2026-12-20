package local.screenstat

import androidx.room.*
import java.time.Instant
import java.time.ZoneId

internal const val MINUTE = 60_000L

@Entity(tableName = "limit_rules")
internal data class LimitRule(@PrimaryKey val pkg: String, val budget: Long, val alerts: Boolean = false)

@Entity(tableName = "limit_spend", primaryKeys = ["pkg", "day"])
internal data class DaySpend(
    val pkg: String, val day: Long, val used: Long?, val locked: Boolean = false, val sent: Int = 0
)

internal data class Limit(val rule: LimitRule, val spend: DaySpend) {
    val left get() = spend.used?.let { (rule.budget - it).coerceAtLeast(0) }

    // Exactly one deadline, including during uninterrupted video playback.
    fun nextCheck(midnightIn: Long): Long? {
        val remaining = left ?: return null
        val warning = if (rule.alerts) thresholds.firstOrNull { it < remaining } ?: 0L else 0L
        return minOf(remaining - warning, midnightIn).coerceAtLeast(0)
    }
}

internal data class Session(val pkg: String, val day: Long, val base: Long, val elapsed: Long) {
    fun floor(now: Long, date: Long): Long? =
        if (date == day) base + (now - elapsed).coerceAtLeast(0) else null
}

internal fun nextMidnight(now: Long, zone: ZoneId): Long =
    Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(1)
        .atStartOfDay(zone).toInstant().toEpochMilli()

internal enum class Decision { SAVED, LOCKED, CONFIRM, UNAVAILABLE, INVALID }

internal val thresholds = listOf(15L, 5L, 1L, 0L).map { it * MINUTE }

// A late OS snapshot may increase the observed total but cannot undo a lock.
internal fun reconcile(previous: DaySpend, rule: LimitRule?, observed: Long?): DaySpend {
    val used = listOfNotNull(previous.used, observed).maxOrNull()
    return previous.copy(used = used, locked = previous.locked ||
        (rule != null && used != null && used >= rule.budget))
}

@Dao
internal abstract class LimitDao {
    @Query("SELECT * FROM limit_rules")
    abstract fun rules(): List<LimitRule>

    @Query("SELECT * FROM limit_rules WHERE pkg = :pkg")
    abstract fun rule(pkg: String): LimitRule?

    @Query("SELECT * FROM limit_spend WHERE pkg = :pkg AND day = :day")
    abstract fun spend(pkg: String, day: Long): DaySpend?

    @Query("DELETE FROM limit_spend WHERE day != :day")
    abstract fun expire(day: Long)

    @Query("DELETE FROM limit_rules WHERE pkg = :pkg")
    abstract fun deleteRule(pkg: String)

    @Upsert
    abstract fun saveRule(rule: LimitRule)

    @Upsert
    abstract fun saveSpend(spend: DaySpend)

    @Transaction
    open fun observe(pkg: String, day: Long, observed: Long?): DaySpend {
        val old = spend(pkg, day)
        val current = reconcile(old ?: DaySpend(pkg, day, null), rule(pkg), observed)
        if (old != current) saveSpend(current)
        return current
    }

    @Transaction
    open fun change(pkg: String, day: Long, observed: Long?, next: LimitRule?, confirmed: Boolean): Decision {
        val current = observe(pkg, day, observed)
        if (current.locked) return Decision.LOCKED
        if (next == null) {
            deleteRule(pkg)
            return Decision.SAVED
        }
        if (next.pkg != pkg || next.budget !in MINUTE..1440 * MINUTE) return Decision.INVALID
        val updated = reconcile(current, next, null)
        if (updated.locked && !confirmed) return Decision.CONFIRM
        saveRule(next)
        // Do not catch up on alerts already passed when the rule was created.
        val left = next.budget - (updated.used ?: 0L)
        var mask = updated.sent
        thresholds.forEachIndexed { index, threshold ->
            if (left <= threshold) mask = mask or (1 shl index)
        }
        saveSpend(updated.copy(sent = mask))
        return Decision.SAVED
    }

    @Transaction
    open fun claimAlert(pkg: String, day: Long): Long? {
        val rule = rule(pkg) ?: return null
        if (!rule.alerts) return null
        val old = spend(pkg, day) ?: return null
        val left = rule.budget - (old.used ?: return null)
        val index = thresholds.indexOfLast { left <= it }
        if (index < 0 || old.sent and (1 shl index) != 0) return null
        saveSpend(old.copy(sent = old.sent or ((1 shl (index + 1)) - 1)))
        return thresholds[index].takeIf { left > it - 10_000 || it == 0L }
    }
}
