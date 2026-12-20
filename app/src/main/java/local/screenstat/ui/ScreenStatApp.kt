package local.screenstat.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import local.screenstat.*

@Composable
internal fun ScreenStatApp(stats: Statistics, date: LocalDate, busy: Boolean, error: Boolean,
    showSystem: Boolean, manual: Map<String, Category>, select: (LocalDate) -> Unit, refresh: () -> Unit,
    settings: () -> Unit, toggleSystem: (Boolean) -> Unit, assign: (String, Category?) -> Unit, clear: () -> Unit) {
    val categories = remember(stats.catalog, manual) {
        stats.catalog.mapValues { (pkg, app) ->
            AppCategoryResolver.resolve(pkg, manual[pkg], app.androidCategory)
        }
    }
    var section by rememberSaveable { mutableStateOf(Section.HOME) }
    var details by rememberSaveable { mutableStateOf<String?>(null) }
    var detailDate by rememberSaveable { mutableLongStateOf(date.toEpochDay()) }
    var manage by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var info by rememberSaveable { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val store = remember { LimitStore.get(context) }
    val limits by store.state.collectAsState()
    val connected by store.connected.collectAsState()
    val backup by store.backup.collectAsState()
    val backupError by store.backupError.collectAsState()
    val failure by store.failure.collectAsState()
    var editLimit by rememberSaveable { mutableStateOf<String?>(null) }
    val control = LimitControl(limits, connected || backup, if (connected) failure else backupError) { editLimit = it }
    val holder = rememberSaveableStateHolder()
    val home = rememberLazyListState()
    val subpage = details != null || manage
    fun back() {
        when {
            details != null -> details = null
            manage -> manage = false
            else -> section = Section.HOME
        }
    }
    fun open(pkg: String, onDay: LocalDate) {
        holder.removeState("app:$pkg")
        detailDate = onDay.toEpochDay()
        details = pkg
    }
    BackHandler(subpage || section != Section.HOME) { back() }
    CompositionLocalProvider(LocalControl provides control) {
    Scaffold(containerColor = colors.background, bottomBar = {
        if (!subpage) Navigation(section) { section = it }
    }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets)
            .wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 720.dp).fillMaxWidth()) {
            val title = when {
                details != null -> "Приложение"
                manage -> "Категории"
                section == Section.HOME -> "ScreenStat"
                else -> section.title
            }
            Header(title, if (subpage) ::back else null,
                if (section != Section.SETTINGS && !subpage) refresh else null, busy)
            if (!subpage && section != Section.LIMITS && control.needsRecovery) {
                TextButton({ section = Section.LIMITS }, Modifier.fillMaxWidth()) {
                    Text("Блокировка не работает · Восстановить контроль", color = colors.error)
                }
            }
            if (error) Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Hint("Не удалось обновить данные. Последнее обновление · ${updatedLabel(stats.updated)}", Modifier.weight(1f))
                TextButton(refresh) { Text("Повторить") }
            }
            val route = details?.let { "app:$it" } ?: if (manage) "manage" else section.name
            Crossfade(route, Modifier.weight(1f), tween(210), label = "Раздел") { destination ->
                holder.SaveableStateProvider(destination) {
                    when (destination) {
                        Section.HOME.name -> Overview(stats, date, home, busy, showSystem, categories, select,
                            refresh, settings, { open(it, date) }, { info = true })
                        Section.HISTORY.name -> HistoryScreen(stats, categories, showSystem, ::open)
                        Section.LIMITS.name -> LimitsScreen(stats)
                        Section.SETTINGS.name -> SettingsScreen(stats, showSystem, toggleSystem, settings,
                            { manage = true }, { info = true }, clear)
                        "manage" -> ManageCategories(stats, categories) { editing = it }
                        else -> {
                            val pkg = destination.removePrefix("app:")
                            AppDetailsScreen(stats, pkg, LocalDate.ofEpochDay(detailDate), categories.of(pkg)) { editing = pkg }
                        }
                    }
                }
            }
        }
    }
    editLimit?.let { pkg ->
        LimitEditor(pkg, stats.catalog[pkg], store) { editLimit = null }
    }
    }
    if (info) InfoDialog { info = false }
    editing?.let { pkg ->
        val automatic = remember(pkg, stats.catalog) {
            AppCategoryResolver.resolve(pkg, androidCategory = stats.catalog[pkg]?.androidCategory
                ?: android.content.pm.ApplicationInfo.CATEGORY_UNDEFINED)
        }
        CategorySheet(stats.catalog[pkg]?.name ?: pkg, manual[pkg], automatic, { editing = null }) {
            assign(pkg, it)
            editing = null
        }
    }
}
