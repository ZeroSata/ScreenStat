package local.screenstat

import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import local.screenstat.ui.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp")
class DisplayTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val date = LocalDate.now()
    private val longName = "Очень длинное название приложения для проверки переноса текста и доступности"
    private val pkg = "org.telegram.messenger"

    private fun render(access: Boolean = true, initial: LocalDate = date, clear: () -> Unit = {}) {
        val records = listOf(0L, 1L, 89L).associate { offset ->
            val day = date.minusDays(offset)
            val meta = SavedDay(day.toEpochDay(), ZoneId.systemDefault().id, System.currentTimeMillis(), false, true)
            day to DailyRecord(meta, mapOf(pkg to if (offset == 1L) 0L else 3720000L))
        }
        val stats = Statistics(date, records, mapOf(pkg to AppUsage(pkg, longName, null, 0)), access)
        compose.runOnUiThread {
            compose.activity.setContent {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, 1.4f)) {
                    var selected by remember { mutableStateOf(initial) }
                    var category by remember { mutableStateOf<Category?>(null) }
                    ScreenStatTheme {
                        ScreenStatApp(stats, selected, false, false, true, category?.let { mapOf(pkg to it) }.orEmpty(),
                            { selected = it }, {}, {}, {}, { _, value -> category = value }, clear)
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w360dp-h800dp-night")
    fun backgroundHelpExpandsWithoutHidingTheSwitch() {
        compose.runOnUiThread {
            compose.activity.setContent {
                ScreenStatTheme {
                    androidx.compose.foundation.lazy.LazyColumn { item { BackgroundSetup() } }
                }
            }
        }
        compose.onNodeWithText("Сведения о ScreenStat").assertDoesNotExist()
        val help = compose.onNodeWithText("Как настроить работу в фоне")
        help.performScrollTo().performClick()
        compose.onNodeWithText("Сведения о ScreenStat").performScrollTo().assertIsDisplayed()
        help.performScrollTo().performClick()
        compose.onNodeWithText("Сведения о ScreenStat").assertDoesNotExist()
        compose.onNodeWithText("Постоянное уведомление").performScrollTo().assertIsDisplayed()
    }

    @Test fun compactLimitShowsRemainingTimeWithoutAnotherProgressBar() {
        val limit = Limit(LimitRule(pkg, 60 * MINUTE), DaySpend(pkg, date.toEpochDay(), 35 * MINUTE))
        compose.runOnUiThread {
            compose.activity.setContent { ScreenStatTheme { LimitProgress(limit, compact = true) } }
        }
        compose.onNodeWithText("Осталось 25 мин из 1 ч 0 мин").assertIsDisplayed()
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(
            androidx.compose.ui.semantics.SemanticsProperties.ProgressBarRangeInfo)).assertCountEquals(0)
    }

    @Test fun historyValuesStayAlignedWithWrappedLabels() {
        render()
        compose.onNodeWithText("История").performClick()
        val average = compose.onNodeWithText("31 мин")
        average.performScrollTo().assertIsDisplayed()
        val top = average.fetchSemanticsNode().boundsInRoot.top
        val totals = compose.onAllNodesWithText("1 ч 2 мин").fetchSemanticsNodes()
        check(totals.any { kotlin.math.abs(it.boundsInRoot.top - top) <= 1f })
    }

    @Test fun longNameAndCategoryAtLargeFont() {
        render()
        compose.onNodeWithText(longName).performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription("Изменить категорию").performClick()
        compose.onNodeWithText("Браузеры").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Назад").performClick()
        compose.onNodeWithText("Браузеры").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("1 ч 2 мин").assertCountEquals(2)
    }

    @Test fun zeroAndMissingDay() {
        render()
        compose.onNodeWithContentDescription("Следующий день").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Предыдущий день").performClick()
        compose.onAllNodesWithText("0 мин").assertCountEquals(2)
        compose.onNodeWithContentDescription("Предыдущий день").performClick()
        compose.onNodeWithText("За этот день нет данных").assertExists()
    }

    @Test fun resetRestoresAutomaticCategoryAcrossDates() {
        render()
        compose.onNodeWithText(longName).performScrollTo().performClick()
        compose.onNodeWithContentDescription("Изменить категорию").performClick()
        compose.onNodeWithText("Другое").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Назад").performClick()
        compose.onNodeWithText("Другое").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Предыдущий день").performScrollTo().performClick()
        compose.onNodeWithText("Другое").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Изменить категорию").performClick()
        compose.onNodeWithText("Определять автоматически").performClick()
        compose.onNodeWithContentDescription("Назад").performClick()
        compose.onNodeWithText("Общение").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("0 мин").assertCountEquals(2)
    }

    @Test fun legacyManualPreferenceSurvivesReloadUntilExplicitReset() {
        val prefs = compose.activity.getSharedPreferences("legacy-test", 0)
        prefs.edit().putString("cat:$pkg", "OTHER").putBoolean("system", false).apply()
        val store = CategoryOverrides(prefs)
        check(store.load()[pkg] == Category.OTHER)
        store.save(pkg, Category.WORK)
        check(CategoryOverrides(prefs).load()[pkg] == Category.WORK)
        store.save(pkg, null)
        check(!prefs.contains("cat:$pkg") && !prefs.getBoolean("system", true))
        check(AppCategoryResolver.resolve(pkg, CategoryOverrides(prefs).load()[pkg]) == Category.CHAT)
    }

    @Test fun savedDataWithRevokedPermission() {
        render(access = false)
        compose.onNodeWithText("Доступ отключён").assertExists()
        compose.onNodeWithText("Открыть настройки").assertExists()
        compose.onNodeWithText("Время в приложениях").performScrollTo().assertIsDisplayed()
    }

    @Test fun earliestDayIsIncludedAndPreviousDayDisabled() {
        render(initial = date.minusDays(89))
        compose.onNodeWithContentDescription("Предыдущий день").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Следующий день").assertIsEnabled()
        compose.onAllNodesWithText("1 ч 2 мин").assertCountEquals(2)
    }

    @Test fun clearNeedsExplicitConfirmation() {
        var clears = 0
        render { clears++ }
        compose.onNodeWithText("Настройки").performClick()
        compose.onNodeWithText("Очистить историю").performScrollTo().performClick()
        compose.onNodeWithText("Отмена").performClick()
        compose.runOnIdle { check(clears == 0) }
        compose.onNodeWithText("Очистить историю").performClick()
        compose.onNodeWithText("Очистить").performClick()
        compose.runOnIdle { check(clears == 1) }
    }

    @Test fun historyKeepsPeriodAndShowsUnknownDates() {
        render()
        compose.onNodeWithText("История").performClick()
        compose.onNodeWithText("90 дней").performClick()
        compose.onNodeWithText("Дней с записями · 3 из 90", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Обзор").performClick()
        compose.onNodeWithText("История").performClick()
        compose.onNodeWithText("90 дней").assertIsSelected()
    }
}
