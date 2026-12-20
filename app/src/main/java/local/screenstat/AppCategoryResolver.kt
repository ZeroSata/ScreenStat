package local.screenstat

import android.content.pm.ApplicationInfo
import android.content.SharedPreferences
import androidx.core.content.edit
import local.screenstat.ui.Category

internal object AppCategoryResolver {
    fun resolve(
        packageName: String,
        manual: Category? = null,
        androidCategory: Int = ApplicationInfo.CATEGORY_UNDEFINED
    ): Category = manual ?: AppCategoryRegistry.entries[packageName] ?: when (androidCategory) {
        ApplicationInfo.CATEGORY_GAME -> Category.GAMES
        ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO -> Category.MEDIA
        ApplicationInfo.CATEGORY_IMAGE -> Category.PHOTO
        ApplicationInfo.CATEGORY_SOCIAL -> Category.SOCIAL
        ApplicationInfo.CATEGORY_MAPS -> Category.NAVIGATION
        ApplicationInfo.CATEGORY_PRODUCTIVITY -> Category.WORK
        else -> Category.OTHER
    }
}

// Version 0.4 wrote cat: keys only for explicit choices, including OTHER.
// Never persist the computed default: dictionary updates then apply without migration.
internal class CategoryOverrides(private val prefs: SharedPreferences) {
    fun load(): Map<String, Category> = buildMap {
        prefs.all.forEach { (key, value) ->
            if (key.startsWith("cat:")) {
                val category = Category.entries.firstOrNull { it.name == value }
                if (category != null) put(key.removePrefix("cat:"), category)
            }
        }
    }

    fun save(pkg: String, category: Category?) {
        prefs.edit {
            if (category == null) remove("cat:$pkg") else putString("cat:$pkg", category.name)
        }
    }
}
