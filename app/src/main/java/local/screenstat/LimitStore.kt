package local.screenstat

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.provider.Settings
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant
import java.time.ZoneId

internal fun Context.appIdentity(pkg: String): AppUsage = try {
    val info = packageManager.getApplicationInfo(pkg, 0)
    AppUsage(pkg, info.loadLabel(packageManager).toString(), info.loadIcon(packageManager).toBitmap(96, 96), 0)
} catch (_: Exception) {
    AppUsage(pkg, pkg, null, 0)
}

internal class SafeTargets(private val context: Context) {
    private val pm = context.packageManager

    @Suppress("DEPRECATION")
    private fun excluded(): Set<String> = buildSet {
        add(context.packageName)
        addAll(listOf("android", "com.android.phone", "com.android.settings", "com.android.systemui",
            "com.android.server.telecom", "com.android.emergency", "com.android.incallui",
            "com.android.dialer", "com.google.android.dialer", "com.android.contacts",
            "com.google.android.contacts", "com.samsung.android.dialer", "com.samsung.android.contacts",
            "com.android.packageinstaller", "com.google.android.packageinstaller",
            "com.android.permissioncontroller", "com.google.android.permissioncontroller",
            "com.google.android.apps.safetyhub", "com.android.managedprovisioning",
            "com.coloros.safecenter", "com.oplus.safecenter", "com.miui.securitycenter",
            "com.google.android.apps.wellbeing", "com.coloros.digitalwellbeing", "com.realme.wellbeing",
            "com.google.android.apps.kids.familylink", "com.google.android.apps.kids.familylinkhelper",
            "com.google.android.marvin.talkback"))
        context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let { add(it) }
        context.getSystemService(InputMethodManager::class.java)?.enabledInputMethodList?.forEach { add(it.packageName) }
        for (intent in listOf(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            Intent(Intent.ACTION_DIAL), Intent(Settings.ACTION_SETTINGS),
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
            Intent("android.intent.action.EMERGENCY_DIAL"))) {
            pm.queryIntentActivities(intent, PackageManager.MATCH_ALL).forEach { add(it.activityInfo.packageName) }
        }
    }

    private fun safe(pkg: String, denied: Set<String>) = pkg !in denied && !systemComponent(pkg) &&
        pkg.lowercase().split('.').none { part ->
            listOf("incall", "emergency", "dialer", "telecom", "telephony", "permissioncontroller",
                "systemui", "launcher", "settings", "keyguard", "sos").any { part.startsWith(it) }
        }

    fun allowed(pkg: String) = safe(pkg, excluded()) && pm.getLaunchIntentForPackage(pkg) != null

    @Suppress("DEPRECATION")
    fun list(): List<AppUsage> {
        val denied = excluded()
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .distinctBy { it.activityInfo.packageName }.mapNotNull { item ->
                val pkg = item.activityInfo.packageName
                if (!safe(pkg, denied)) return@mapNotNull null
                AppUsage(pkg, item.loadLabel(pm).toString().ifBlank { pkg }, null, 0)
            }.sortedBy { it.name.lowercase() }
    }
}

internal data class LimitState(
    val rules: Map<String, Limit> = emptyMap(),
    val access: Boolean = false,
    val error: Boolean = false,
    val loaded: Boolean = false
)

// All calls run off the UI thread. The same lock covers the OS sample and the Room transaction.
internal class LimitStore private constructor(private val context: android.app.Application) {
    private val database = History.open(context)
    private val dao = database.limits()
    private val reader = UsageReader(context)
    val state = MutableStateFlow(LimitState())
    val connected = MutableStateFlow(false)
    val backup = MutableStateFlow(false)
    val backupError = MutableStateFlow<String?>(null)
    val enforcing get() = connected.value || backup.value
    val failure = MutableStateFlow<String?>(null)
    val revision = MutableStateFlow(0L)
    private var running: Session? = null

    private data class Reading(val day: Long, val totals: Map<String, Long>?, val elapsed: Long,
                               val foreground: String? = null)

    private fun sample(needed: Boolean): Reading {
        val now = System.currentTimeMillis()
        val elapsed = SystemClock.elapsedRealtime()
        val zone = ZoneId.systemDefault()
        val day = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toEpochDay()
        dao.expire(day)
        if (!reader.allowed()) return Reading(day, null, elapsed)
        if (!needed) return Reading(day, emptyMap(), elapsed)
        val snapshot = reader.queryDay(dayWindow(now, zone, 0))
        val totals = snapshot?.totals?.toMap()?.toMutableMap()
        if (totals != null && database.dao().snapshot(day)?.zone == zone.id) {
            for (row in database.dao().rows(day)) totals[row.pkg] = maxOf(totals[row.pkg] ?: 0L, row.ms)
        }
        return Reading(day, totals, elapsed, snapshot?.foreground)
    }

    private fun used(pkg: String, reading: Reading): Long? {
        val floor = running?.takeIf { it.pkg == pkg }?.floor(reading.elapsed, reading.day)
        return listOfNotNull(reading.totals?.get(pkg), floor).maxOrNull()
    }

    private fun publish(reading: Reading) {
        val limits = dao.rules().associate { rule ->
            rule.pkg to Limit(rule, dao.observe(rule.pkg, reading.day, used(rule.pkg, reading)))
        }
        state.value = LimitState(limits, reading.totals != null, loaded = true)
    }

    @Synchronized fun refresh(): String? {
        return try {
            val reading = sample(dao.rules().isNotEmpty())
            publish(reading)
            reading.foreground
        } catch (_: RuntimeException) {
            state.value = state.value.copy(error = true, loaded = true)
            null
        }
    }

    @Synchronized fun preview(pkg: String): Long? {
        val reading = sample(true)
        publish(reading)
        return listOfNotNull(used(pkg, reading), dao.spend(pkg, reading.day)?.used).maxOrNull()
    }

    @Synchronized fun edit(pkg: String, next: LimitRule?, confirmed: Boolean): Decision {
        if (next != null && !SafeTargets(context).allowed(pkg)) return Decision.INVALID
        val reading = sample(true)
        if (reading.totals == null) {
            publish(reading)
            return Decision.UNAVAILABLE
        }
        val result = dao.change(pkg, reading.day, used(pkg, reading), next, confirmed)
        publish(reading)
        revision.value++
        return result
    }

    @Synchronized fun stop(elapsed: Long) {
        val session = running ?: return
        running = null
        val today = java.time.LocalDate.now().toEpochDay()
        session.floor(elapsed, today)?.let { dao.observe(session.pkg, today, it) }
    }

    @Synchronized fun check(pkg: String, started: Long): Limit? {
        val rule = dao.rule(pkg) ?: return null
        // Reopening an exhausted app must not depend on a second full UsageEvents query.
        val today = java.time.LocalDate.now().toEpochDay()
        val saved = dao.spend(pkg, today)
        if (saved?.locked == true && reader.allowed()) {
            running = null
            val limit = Limit(rule, saved)
            state.value = state.value.copy(rules = state.value.rules + (pkg to limit), access = true, error = false)
            return limit
        }
        val reading = sample(true)
        if (reading.totals == null) {
            running = null
            publish(reading)
            return null
        }
        val old = running?.takeIf { it.pkg == pkg && it.day == reading.day }
        val elapsed = (reading.elapsed - started).coerceAtLeast(0)
        val minUsed = if (old == null) {
            // A sample taken after the switch may already contain the current session.
            // Never add elapsed time on top of that sample.
            val now = System.currentTimeMillis()
            val sinceMidnight = now - dayWindow(now, ZoneId.systemDefault(), 0).start
            minOf(sinceMidnight, elapsed)
        } else old.floor(reading.elapsed, reading.day)!!
        val spend = dao.observe(pkg, reading.day, maxOf(minUsed, reading.totals[pkg] ?: 0L))
        running = if (spend.locked) null else Session(pkg, reading.day, spend.used!!, reading.elapsed)
        val result = Limit(rule, spend)
        state.value = state.value.copy(rules = state.value.rules + (pkg to result), access = true, error = false)
        return result
    }

    @Synchronized fun claim(pkg: String, day: Long) = dao.claimAlert(pkg, day)

    companion object {
        @Volatile private var instance: LimitStore? = null
        fun get(context: Context): LimitStore = instance ?: synchronized(this) {
            instance ?: LimitStore(context.applicationContext as android.app.Application).also { instance = it }
        }
    }
}
