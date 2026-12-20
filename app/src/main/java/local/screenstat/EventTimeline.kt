package local.screenstat

internal enum class Change { RESUME, PAUSE, OFF, ON, LOCK, UNLOCK, SHUTDOWN, BOOT }

internal data class DayUsage(val totals: List<Pair<String, Long>>, val incomplete: Boolean,
    val foreground: String? = null)

// Events before start seed state only. The caller supplies events in time order.
internal class EventTimeline(private val start: Long, private val end: Long) {
    private val active = mutableMapOf<String, MutableSet<String>>()
    private val totals = mutableMapOf<String, Long>()
    private var interactive = true
    private var unlocked = true
    private var cursor = start
    private var incomplete = false
    private var hasContext = false

    private fun advance(time: Long, discard: Boolean = false) {
        val until = time.coerceIn(start, end)
        if (until < cursor) {
            incomplete = true
            return
        }
        if (!discard && interactive && unlocked && until > cursor) {
            for (pkg in active.keys) {
                totals[pkg] = totals.getOrDefault(pkg, 0L) + (until - cursor)
            }
        }
        cursor = until
    }

    fun accept(time: Long, change: Change, pkg: String = "", activity: String = "") {
        if (time >= end) return
        if (time < start) hasContext = true
        // An unexpected boot gives no trustworthy end for the preceding open session.
        val interrupted = change == Change.BOOT && active.isNotEmpty()
        if (interrupted && time >= start) incomplete = true
        advance(time, interrupted)
        when (change) {
            Change.RESUME -> active.getOrPut(pkg) { mutableSetOf() }.add(activity)
            Change.PAUSE -> {
                val activities = active[pkg]
                if (activities?.remove(activity) != true && time >= start && !hasContext) {
                    incomplete = true
                }
                if (activities?.isEmpty() == true) active.remove(pkg)
            }
            Change.OFF -> interactive = false
            Change.ON -> interactive = true
            Change.LOCK -> unlocked = false
            Change.UNLOCK -> unlocked = true
            Change.SHUTDOWN, Change.BOOT -> {
                active.clear()
                interactive = change == Change.BOOT
                unlocked = true
                if (time >= start) incomplete = true
            }
        }
    }

    fun finish(): DayUsage {
        advance(end)
        return DayUsage(totals.toList().sortedByDescending { it.second }, incomplete || !hasContext,
            if (interactive && unlocked) active.keys.lastOrNull() else null)
    }
}
