package com.novaos.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.media.tv.TvContract
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.novaos.launcher.ui.startOrNotify
import java.text.Collator

data class InstalledApp(val label: String, val packageName: String, val icon: ImageBitmap?)

private fun launchers(context: Context): List<ResolveInfo> {
    val pm = context.packageManager
    return listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)
        .flatMap { pm.queryLaunchers(it) }
        .distinctBy { it.activityInfo.packageName } // first wins, so the leanback entry
        .filter { it.activityInfo.packageName != context.packageName }
}

/** Package -> label of the apps on "All apps", hidden ones included: what a cleanup clears. */
internal fun launchableApps(context: Context): Map<String, String> =
    launchers(context).associate { it.activityInfo.packageName to it.loadLabel(context.packageManager).toString() }

/**
 * Launchable apps except NovaOS itself and apps a cleanup could not clear (they may hold the last guest's data),
 * sorted by label for the context's locale. Slow: call off the main thread.
 */
fun loadInstalledApps(context: Context): List<InstalledApp> {
    val pm = context.packageManager
    val collator = Collator.getInstance(context.resources.configuration.locales[0])
    val hidden = PrefsCleanupStore(context).load().failed.keys
    return launchers(context)
        .filter { it.activityInfo.packageName !in hidden }
        .map {
            InstalledApp(
                label = it.loadLabel(pm).toString(),
                packageName = it.activityInfo.packageName,
                icon = runCatching { it.activityInfo.loadIcon(pm).toImageBitmap() }.getOrNull(),
            )
        }
        .sortedWith(compareBy(collator) { it.label })
}

/**
 * Opens the TV's own live-TV app (tuner and operator channels, Android TV input framework); null if it has none.
 * The feature check matters: without a TV provider any app that views content:// links answers the intent.
 */
internal fun liveTvIntent(context: Context): Intent? =
    if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_LIVE_TV)) Intent(Intent.ACTION_VIEW, TvContract.Channels.CONTENT_URI)
    else null

fun launchApp(context: Context, packageName: String) {
    val pm = context.packageManager
    context.startOrNotify(
        *listOfNotNull(pm.getLeanbackLaunchIntentForPackage(packageName), pm.getLaunchIntentForPackage(packageName)).toTypedArray(),
    )
}

@Suppress("DEPRECATION")
private fun PackageManager.queryLaunchers(category: String): List<ResolveInfo> {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
    return if (Build.VERSION.SDK_INT >= 33) {
        queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
    } else {
        queryIntentActivities(intent, 0)
    }
}

private fun Drawable.toImageBitmap(): ImageBitmap {
    // Adaptive icons and some vectors report no intrinsic size.
    val w = intrinsicWidth.takeIf { it > 0 } ?: 96
    val h = intrinsicHeight.takeIf { it > 0 } ?: 96
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    setBounds(0, 0, w, h)
    draw(Canvas(bitmap))
    return bitmap.asImageBitmap()
}
