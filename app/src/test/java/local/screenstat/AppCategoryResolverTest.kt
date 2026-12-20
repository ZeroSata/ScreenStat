package local.screenstat

import android.content.pm.ApplicationInfo
import local.screenstat.ui.Category
import org.junit.Assert.*
import org.junit.Test

class AppCategoryResolverTest {
    @Test fun versionedRegistryHasAtLeast150ExactPackages() {
        assertTrue(AppCategoryRegistry.VERSION >= 1)
        assertTrue(AppCategoryRegistry.entries.size >= 150)
        assertTrue(AppCategoryRegistry.entries.keys.all { it.isNotBlank() && it == it.trim() })
        assertEquals(Category.entries.toSet() - Category.OTHER, AppCategoryRegistry.entries.values.toSet())
    }

    @Test fun registryBeatsAndroidMetadata() {
        val expected = mapOf(
            "com.google.android.youtube" to Category.MEDIA,
            "org.telegram.messenger" to Category.CHAT,
            "com.android.chrome" to Category.WEB,
            "com.zhiliaoapp.musically" to Category.SOCIAL,
            "com.ss.android.ugc.trill" to Category.SOCIAL,
            "ru.ozon.app.android" to Category.SHOPPING,
            "ru.yandex.yandexmaps" to Category.NAVIGATION,
            "com.google.android.apps.photos" to Category.PHOTO,
            "com.android.settings" to Category.SYSTEM
        )
        expected.forEach { (pkg, category) ->
            assertEquals(category, AppCategoryResolver.resolve(pkg, androidCategory = ApplicationInfo.CATEGORY_GAME))
        }
    }

    @Test fun systemCategoryForUnlistedPackages() {
        mapOf(
            ApplicationInfo.CATEGORY_GAME to Category.GAMES,
            ApplicationInfo.CATEGORY_AUDIO to Category.MEDIA,
            ApplicationInfo.CATEGORY_VIDEO to Category.MEDIA,
            ApplicationInfo.CATEGORY_IMAGE to Category.PHOTO,
            ApplicationInfo.CATEGORY_SOCIAL to Category.SOCIAL,
            ApplicationInfo.CATEGORY_MAPS to Category.NAVIGATION,
            ApplicationInfo.CATEGORY_PRODUCTIVITY to Category.WORK,
            ApplicationInfo.CATEGORY_NEWS to Category.OTHER,
            ApplicationInfo.CATEGORY_UNDEFINED to Category.OTHER
        ).forEach { (code, expected) ->
            assertEquals(expected, AppCategoryResolver.resolve("test.unlisted", androidCategory = code))
        }
    }

    @Test fun exactOnlyNoNameOrPrefixHeuristics() {
        listOf("YouTube", "org.telegram.messenger.clone", "com.android.unknown", "COM.ANDROID.CHROME").forEach {
            assertEquals(Category.OTHER, AppCategoryResolver.resolve(it))
        }
    }

    @Test fun manualOverridesDictionaryAndAndroidIncludingOther() {
        assertEquals(Category.OTHER, AppCategoryResolver.resolve("org.telegram.messenger", Category.OTHER))
        assertEquals(Category.WORK, AppCategoryResolver.resolve("com.android.chrome", Category.WORK, ApplicationInfo.CATEGORY_GAME))
        assertEquals(Category.CHAT, AppCategoryResolver.resolve("test.app", Category.CHAT, ApplicationInfo.CATEGORY_GAME))
    }
}
