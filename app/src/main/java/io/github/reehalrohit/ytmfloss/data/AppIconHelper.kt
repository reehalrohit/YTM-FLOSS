package io.github.reehalrohit.ytmfloss.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

enum class AppIconStyle(
    val id: String,
    val label: String,
    val description: String,
    val aliasClassName: String
) {
    DEFAULT(
        id = "default",
        label = "Classic",
        description = "Crimson circle on dark charcoal",
        aliasClassName = "io.github.reehalrohit.ytmfloss.MainActivityDefault"
    ),
    AMOLED(
        id = "amoled",
        label = "AMOLED",
        description = "Pure black with crimson note",
        aliasClassName = "io.github.reehalrohit.ytmfloss.MainActivityAmoled"
    ),
    MINIMAL(
        id = "minimal",
        label = "Minimal",
        description = "Clean white with dark note",
        aliasClassName = "io.github.reehalrohit.ytmfloss.MainActivityMinimal"
    )
}

/**
 * Switches launcher icons safely via `<activity-alias>` components without disabling `MainActivity`,
 * so deep links, MediaSession PendingIntents, and widgets continue working seamlessly.
 */
object AppIconHelper {
    fun currentIcon(context: Context): AppIconStyle {
        val pm = context.packageManager
        val pkg = context.packageName
        return AppIconStyle.entries.firstOrNull { style ->
            val state = pm.getComponentEnabledSetting(ComponentName(pkg, style.aliasClassName))
            state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && style == AppIconStyle.DEFAULT)
        } ?: AppIconStyle.DEFAULT
    }

    fun applyIcon(context: Context, target: AppIconStyle) {
        val pm = context.packageManager
        val pkg = context.packageName
        AppIconStyle.entries.forEach { style ->
            val newState = if (style == target) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            pm.setComponentEnabledSetting(
                ComponentName(pkg, style.aliasClassName),
                newState,
                PackageManager.DONT_KILL_APP
            )
        }
    }
}
