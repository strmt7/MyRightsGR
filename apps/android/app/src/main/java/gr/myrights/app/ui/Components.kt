package gr.myrights.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import gr.myrights.app.ui.theme.Glass
import gr.myrights.app.ui.theme.Pine
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

internal val colors @Composable get() = MaterialTheme.colorScheme
internal val fonts @Composable get() = MaterialTheme.typography
internal val pageInsets = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 26.dp)

// Keep full-size text and reclaim horizontal room from decorative details.
internal val needsTextSpace: Boolean
    @Composable get() {
        val width = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width
        return with(LocalDensity.current) { width.toDp() / fontScale < 285.dp }
    }

@Composable
internal fun Heading(title: String, subtitle: String? = null) {
    Text(title, style = fonts.headlineLarge, modifier = Modifier.semantics { heading() })
    if (subtitle != null) {
        Spacer(Modifier.height(6.dp))
        Text(subtitle, style = fonts.bodyLarge, color = colors.onSurfaceVariant)
    }
}

@Composable
internal fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = colors.surface) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
internal fun Token(icon: ImageVector, tint: Color = colors.primary, fill: Color = colors.secondaryContainer) {
    Box(Modifier.size(42.dp).background(fill, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(23.dp), tint = tint)
    }
}

@Composable
internal fun Primary(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = enabled, shape = MaterialTheme.shapes.medium) {
        Text(label, Modifier.weight(1f, fill = false), textAlign = TextAlign.Center)
        if (!needsTextSpace) {
            Spacer(Modifier.width(10.dp))
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(20.dp))
        }
    }
}

@Composable
internal fun DetailLine(icon: ImageVector, title: String, body: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (!needsTextSpace) Token(icon)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = fonts.titleMedium)
            Text(body, style = fonts.bodyMedium, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
internal fun Notice(text: String, urgent: Boolean = false) {
    Surface(
        color = if (urgent) colors.errorContainer else colors.tertiaryContainer,
        contentColor = if (urgent) colors.onErrorContainer else colors.onTertiaryContainer,
        shape = MaterialTheme.shapes.small
    ) {
        Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(if (urgent) Icons.Outlined.PhoneInTalk else Icons.Outlined.Info, null, Modifier.size(20.dp))
            Text(text, style = fonts.bodySmall)
        }
    }
}

@Composable
internal fun PageDialog(title: String, greek: Boolean, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        val darkIcons = colors.background.luminance() > 0.5f
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { window ->
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = darkIcons
                    isAppearanceLightNavigationBars = darkIcons
                }
            }
        }
        Surface(Modifier.fillMaxSize(), color = colors.background) {
            Box(Modifier.safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 680.dp).fillMaxHeight()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(close) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, if (greek) "Πίσω" else "Back") }
                        Text(title, style = fonts.titleMedium, modifier = Modifier.semantics { heading() })
                    }
                    content()
                }
            }
        }
    }
}

@Composable
internal fun BrandBar(greek: Boolean, language: (String) -> Unit, emergency: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp).heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
        Mark(Modifier.size(34.dp))
        Spacer(Modifier.width(7.dp))
        val name = if (greek) "Δικαιώματα" else "MyRightsGR"
        BoxWithConstraints(Modifier.weight(1f)) {
            if (maxWidth >= 122.dp * LocalDensity.current.fontScale) {
                Text(name, style = fonts.titleLarge, fontSize = 19.sp)
            }
        }
        TextButton(onClick = { language(if (greek) "en" else "el") }, contentPadding = PaddingValues(8.dp),
            modifier = Modifier.semantics { contentDescription = if (greek) "English" else "Ελληνικά" }) {
            Icon(Icons.Outlined.Language, null, Modifier.size(18.dp))
            Spacer(Modifier.width(5.dp))
            Text(if (greek) "EN" else "EL", style = fonts.labelMedium)
        }
        Spacer(Modifier.width(6.dp))
        Surface(onClick = emergency, color = colors.errorContainer, contentColor = colors.onErrorContainer, shape = CircleShape,
            modifier = Modifier.semantics { contentDescription = if (greek) "Έκτακτη ανάγκη 112" else "Emergency 112" }) {
            Row(Modifier.padding(horizontal = 13.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.PhoneInTalk, null, Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("112", style = fonts.labelLarge)
            }
        }
    }
}

private data class Destination(val icon: ImageVector, val el: String, val en: String)
private val destinations = listOf(
    Destination(Icons.Outlined.Home, "Αρχική", "Home"),
    Destination(Icons.Outlined.Folder, "Φάκελοι", "Cases"),
    Destination(Icons.Outlined.AccountBalance, "Φορείς", "Directory"),
    Destination(Icons.Outlined.Settings, "Ρυθμίσεις", "Settings")
)

@Composable
private fun DockItem(index: Int, active: Boolean, greek: Boolean, compact: Boolean, select: (Int) -> Unit, modifier: Modifier) {
    val dest = destinations[index]
    val label = if (greek) dest.el else dest.en
    val tint = if (active) colors.primary else colors.onSurfaceVariant
    val fill = colors.primaryContainer
    val progress = animateFloatAsState(if (active) 1f else 0f, spring(stiffness = 540f, dampingRatio = 0.85f), label = "tab lift")
    Column(
        modifier.graphicsLayer().heightIn(min = 48.dp).clip(MaterialTheme.shapes.medium).selectable(active, role = Role.Tab, onClick = { select(index) })
            .padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(52.dp, 32.dp).drawBehind {
            val amount = progress.value.coerceIn(0f, 1f)
            if (amount > 0f) drawRoundRect(fill, alpha = amount, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2))
        }, contentAlignment = Alignment.Center) {
            Icon(dest.icon, if (compact) label else null, Modifier.size(23.dp).graphicsLayer {
                scaleX = 1f + progress.value * .08f
                scaleY = scaleX
            }, tint)
        }
        if (!compact) Text(label, color = tint, style = fonts.labelSmall, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun Frame(
    greek: Boolean, tab: Int, select: (Int) -> Unit, onboarding: Boolean,
    language: (String) -> Unit, emergency: () -> Unit, accept: () -> Unit, page: @Composable (Int) -> Unit
) {
    val focus = LocalFocusManager.current
    val holder = rememberSaveableStateHolder()
    val move: (Int) -> Unit = { focus.clearFocus(); select(it) }
    val window = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    val rail = !onboarding && with(LocalDensity.current) { window.width.toDp() >= 600.dp }
    val sky = colors.secondaryContainer
    val base = colors.background
    Box(Modifier.fillMaxSize().background(base).drawWithCache {
        val depth = 282.dp.toPx()
        val wash = Brush.verticalGradient(listOf(sky, base), endY = depth)
        onDrawBehind { drawRect(wash, size = size.copy(height = depth)) }
    }.safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter) {
        Row(Modifier.widthIn(max = if (rail) 930.dp else 680.dp).fillMaxSize()) {
            if (rail) Surface(Modifier.padding(12.dp).width(92.dp).align(Alignment.CenterVertically), shape = MaterialTheme.shapes.extraLarge) {
                Column(Modifier.selectableGroup().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                    destinations.indices.forEach { DockItem(it, tab == it, greek, LocalDensity.current.fontScale > 1.4f, move, Modifier.fillMaxWidth()) }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                BrandBar(greek, language, emergency)
                // Keep navigation motion local to the dock. A full-screen transition would
                // redraw the whole document for each frame, even when it is off-screen.
                Box(Modifier.weight(1f).fillMaxWidth().graphicsLayer()) {
                    if (onboarding) Welcome(greek, accept) else holder.SaveableStateProvider(tab) { page(tab) }
                }
                if (!onboarding && !rail && !WindowInsets.isImeVisible) {
                    Surface(Modifier.graphicsLayer().padding(start = 14.dp, end = 14.dp, bottom = 10.dp, top = 4.dp).fillMaxWidth(),
                        shadowElevation = 1.dp, shape = MaterialTheme.shapes.extraLarge) {
                        BoxWithConstraints {
                            val compact = maxWidth < 252.dp * LocalDensity.current.fontScale
                            Row(Modifier.fillMaxWidth().selectableGroup().padding(6.dp)) {
                                destinations.indices.forEach { DockItem(it, tab == it, greek, compact, move, Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}
