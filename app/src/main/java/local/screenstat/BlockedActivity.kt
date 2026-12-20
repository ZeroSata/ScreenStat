package local.screenstat

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import local.screenstat.ui.*
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.ZoneId

class BlockedActivity : ComponentActivity() {
    companion object {
        internal var visible: String? = null
            private set
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        showLimit(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        showLimit(intent)
    }

    private fun showLimit(source: Intent) {
        val pkg = source.getStringExtra("pkg") ?: return finish()
        val store = LimitStore.get(this)
        val limit = store.state.value.rules[pkg]
        if (limit == null || !limit.spend.locked || limit.spend.day != LocalDate.now().toEpochDay() ||
            !store.enforcing || !unlocked()) return finish()
        val app = appIdentity(pkg)
        if (BuildConfig.DEBUG) {
            val due = source.getLongExtra("due", -1)
            if (due >= 0) window.decorView.postOnAnimation {
                val latency = android.os.SystemClock.elapsedRealtime() - due
                android.util.Log.i("ScreenStatLimit", "block frame delay (ms) = $latency")
            }
        }
        setContent {
            ScreenStatTheme {
                val connected by store.connected.collectAsState()
                val backup by store.backup.collectAsState()
                val status by store.state.collectAsState()
                var remaining by remember(pkg) { mutableLongStateOf(untilMidnight()) }
                LaunchedEffect(connected, backup, status, pkg) {
                    while ((connected || backup) && status.access && status.rules[pkg]?.spend?.locked == true &&
                        LocalDate.now().toEpochDay() == limit.spend.day) {
                        remaining = untilMidnight()
                        delay(((remaining - 1) % MINUTE + 1).coerceAtLeast(1))
                    }
                    finish()
                }
                BackHandler { home() }
                Surface(Modifier.fillMaxSize(), color = colors.background) {
                    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically)) {
                        AppIcon(app, 72)
                        Text(app.name, style = type.titleLarge, textAlign = TextAlign.Center)
                        Icon(Icons.Default.Lock, null, tint = colors.primary)
                        Text("Дневной лимит исчерпан", style = type.headlineSmall, textAlign = TextAlign.Center)
                        Text("${durationLabel(limit.spend.used!!)} из ${durationLabel(limit.rule.budget)}")
                        Hint("До 00:00 осталось ${durationLabel(remaining)}")
                        Button(::home, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("На главный экран") }
                    }
                }
            }
        }
    }

    private fun untilMidnight(): Long {
        val now = System.currentTimeMillis()
        return nextMidnight(now, ZoneId.systemDefault()) - now
    }

    private fun home() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    override fun onResume() {
        super.onResume()
        visible = intent.getStringExtra("pkg")
    }

    override fun onPause() {
        visible = null
        super.onPause()
    }
}
