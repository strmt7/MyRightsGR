package gr.myrights.app.ui

import android.app.Activity
import android.app.Application
import androidx.compose.runtime.Composable

internal const val deliveryEnabled = false
internal fun installDelivery(@Suppress("UNUSED_PARAMETER") app: Application) = Unit
internal fun restoreDelivery(@Suppress("UNUSED_PARAMETER") app: Application) = Unit
internal fun attachDelivery(@Suppress("UNUSED_PARAMETER") activity: Activity) = Unit

@Composable
internal fun rememberPlayGazette(): GazetteState = GazetteState.Disabled

@Composable
internal fun DownloadSettings(@Suppress("UNUSED_PARAMETER") manage: () -> Unit) = Unit
