package local.screenstat.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import local.screenstat.*
import local.screenstat.R

internal enum class Section(val title: String, val icon: ImageVector) {
    HOME("Обзор", Icons.Default.Home),
    HISTORY("История", Icons.Default.DateRange),
    LIMITS("Лимиты", Icons.Default.Lock),
    SETTINGS("Настройки", Icons.Default.Settings)
}

@Composable
internal fun Navigation(section: Section, change: (Section) -> Unit) {
    NavigationBar(containerColor = colors.surface, tonalElevation = 0.dp) {
        Section.entries.forEach { item ->
            NavigationBarItem(selected = item == section, onClick = { change(item) },
                icon = { Icon(item.icon, null) }, label = { Text(item.title, style = type.labelSmall.copy(letterSpacing = 0.sp)) },
                colors = NavigationBarItemDefaults.colors(selectedIconColor = colors.secondary,
                    selectedTextColor = colors.secondary, indicatorColor = colors.primaryContainer,
                    unselectedIconColor = colors.onSurfaceVariant, unselectedTextColor = colors.onSurfaceVariant))
        }
    }
}

@Composable
internal fun Header(title: String, back: (() -> Unit)? = null, refresh: (() -> Unit)? = null, busy: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).heightIn(min = 60.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (back != null) {
            IconButton(back) { Icon(Icons.AutoMirrored.Default.ArrowBack, "Назад") }
        } else {
            Spacer(Modifier.width(8.dp))
            if (title == "ScreenStat") {
                Image(painterResource(R.drawable.ic_screenstat), null, Modifier.size(32.dp))
                Spacer(Modifier.width(8.dp))
            }
        }
        Text(title, Modifier.weight(1f), style = type.headlineSmall)
        if (refresh != null) IconButton(refresh, enabled = !busy) {
            if (busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            else Icon(Icons.Default.Refresh, "Обновить", tint = colors.onSurfaceVariant)
        }
    }
}

internal fun Map<String, Category>.of(pkg: String) = get(pkg) ?: Category.OTHER

internal fun LazyListScope.breakdown(
    apps: List<AppUsage>, categories: Map<String, Category>, grouped: Boolean,
    showSystem: Boolean, expanded: MutableState<Category?>, today: Boolean = false, open: (String) -> Unit
) {
    val total = apps.sumOf { it.ms }
    if (grouped) {
        val groups = apps.groupBy { categories.of(it.pkg) }.entries.sortedByDescending { group -> group.value.sumOf { it.ms } }
        groups.forEach { (category, members) ->
            val active = expanded.value == category
            item(key = "group:$category") {
                Column(Modifier.animateItem(placementSpec = tween(200))) {
                    CategoryItem(category, members, total, active) {
                        expanded.value = if (active) null else category
                    }
                }
            }
            if (active) {
                items(members.filter { showSystem || !systemComponent(it.pkg) }, key = { "member:${it.pkg}" }) { app ->
                    Column(Modifier.animateItem(tween(180), tween(210), tween(160)).padding(start = 16.dp)) {
                        UsageItem(app, total, category, open, today)
                    }
                }
                if (!showSystem && members.any { systemComponent(it.pkg) }) item {
                    Hint("Системные компоненты скрыты")
                }
            }
        }
    } else {
        items(apps.filter { showSystem || !systemComponent(it.pkg) }, key = { it.pkg }) { app ->
            UsageItem(app, total, categories.of(app.pkg), open, today)
        }
        if (!showSystem && apps.any { systemComponent(it.pkg) }) item {
            Hint("Системные компоненты скрыты, их время учтено в сумме.")
        }
    }
}
