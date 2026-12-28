package gr.myrights.app.ui

import gr.myrights.app.R
import androidx.compose.ui.res.stringResource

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
internal val pageGutter
    @Composable get() = with(LocalDensity.current) {
        if (androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width.toDp() < 360.dp) 16.dp else 20.dp
    }

internal val pageInsets
    @Composable get() = PaddingValues(start = pageGutter, end = pageGutter, top = 12.dp, bottom = 24.dp)

// Animate the incoming surface only. Rapid navigation cannot leave outgoing
// actions clickable or keep two copies of a dialog alive.
@Composable
internal fun Modifier.pageEntrance(destination: Any): Modifier {
    if (LocalOptions.current.reduceMotion) return this
    val progress = remember(destination) { Animatable(0f) }
    LaunchedEffect(progress) { progress.animateTo(1f, tween(170, easing = LinearOutSlowInEasing)) }
    return graphicsLayer {
        alpha = .6f + .4f * progress.value
        translationY = 8.dp.toPx() * (1f - progress.value)
    }
}

@Composable
internal fun DisclosureArrow(expanded: Boolean, modifier: Modifier = Modifier) {
    val rotation = animateFloatAsState(if (expanded) 180f else 0f,
        if (LocalOptions.current.reduceMotion) snap() else tween(155, easing = FastOutSlowInEasing),
        label = "Disclosure arrow")
    Icon(Icons.Outlined.ExpandMore, null, modifier.graphicsLayer { rotationZ = rotation.value })
}

@Composable
internal fun Disclosure(expanded: Boolean, content: @Composable () -> Unit) {
    val reduced = LocalOptions.current.reduceMotion
    AnimatedVisibility(expanded,
        enter = if (reduced) EnterTransition.None else expandVertically(
            tween(175, easing = LinearOutSlowInEasing), expandFrom = Alignment.Top) + fadeIn(tween(130)),
        exit = if (reduced) ExitTransition.None else shrinkVertically(
            tween(130, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Top) + fadeOut(tween(85))
    ) { content() }
}

// Keep full-size text and reclaim horizontal room from decorative details.
internal val needsTextSpace: Boolean
    @Composable get() {
        val width = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width
        return with(LocalDensity.current) { width.toDp() / fontScale < 285.dp }
    }

@Composable
internal fun Heading(title: String, subtitle: String? = null) {
    val type = if (needsTextSpace || title.length > 22) fonts.headlineMedium else fonts.headlineLarge
    Text(title, style = type.copy(lineBreak = androidx.compose.ui.text.style.LineBreak.Heading),
        modifier = Modifier.fillMaxWidth().semantics { heading() })
    if (subtitle != null) {
        Spacer(Modifier.height(6.dp))
        Text(subtitle, style = fonts.bodyLarge, color = colors.onSurfaceVariant)
    }
}

@Composable
internal fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = colors.surface) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

internal val tokenSize = 40.dp

@Composable
internal fun Token(icon: ImageVector, tint: Color = colors.primary, fill: Color = colors.secondaryContainer) {
    Box(Modifier.size(tokenSize).background(fill, MaterialTheme.shapes.small), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(23.dp), tint = tint)
    }
}

@Composable
internal fun Primary(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = enabled, shape = MaterialTheme.shapes.medium) {
        Text(label, Modifier.weight(1f), textAlign = TextAlign.Start)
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
internal fun PageDialog(
    title: String, greek: Boolean, close: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit
) {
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
                Column(Modifier.widthIn(max = 680.dp).fillMaxWidth().fillMaxHeight().pageEntrance(Unit)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(close) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, if (greek) "Πίσω" else tr("Back")) }
                        Text(title, style = if (needsTextSpace) fonts.titleMedium else fonts.titleLarge, modifier = Modifier.weight(1f).semantics { heading() })
                        actions()
                    }
                    content()
                }
            }
        }
    }
}

@Composable
internal fun BrandBar(greek: Boolean, language: (String) -> Unit, emergency: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = pageGutter).heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
        Mark(Modifier.size(40.dp))
        Spacer(Modifier.width(8.dp))
        val name = if (greek) "Δικαιώματα" else "MyRightsGR"
        BoxWithConstraints(Modifier.weight(1f)) {
            if (maxWidth >= 122.dp * LocalDensity.current.fontScale) {
                Text(name, style = fonts.titleLarge, fontSize = 19.sp)
            }
        }
        LanguageMenu(language)
        Spacer(Modifier.width(6.dp))
        Surface(onClick = emergency, color = colors.errorContainer, contentColor = colors.onErrorContainer, shape = CircleShape,
            modifier = Modifier.semantics { contentDescription = if (greek) "Έκτακτη ανάγκη 112" else tr("Emergency 112") }) {
            Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.PhoneInTalk, null, Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("112", style = fonts.labelLarge)
            }
        }
    }
}

@Composable
private fun compactDock(space: androidx.compose.ui.unit.Dp): Boolean {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val style = fonts.labelSmall
    val labels = destinationLabels.map { stringResource(it) }
    val longest = remember(measurer, labels, style, LocalDensity.current) {
        labels.maxOf { measurer.measure(it, style, softWrap = false).size.width }
    }
    return with(LocalDensity.current) { space.roundToPx() < longest + 4.dp.roundToPx() }
}

private val destinationLabels = listOf(R.string.home, R.string.cases, R.string.services, R.string.settings)
private val destinations = listOf(Icons.Outlined.Home, Icons.Outlined.Folder,
    Icons.Outlined.AccountBalance, Icons.Outlined.Settings)

@Composable
private fun DockItem(index: Int, active: Boolean, compact: Boolean, select: (Int) -> Unit, modifier: Modifier) {
    val dest = destinations[index]
    val label = stringResource(destinationLabels[index])
    val tint = if (active) colors.primary else colors.onSurfaceVariant
    val fill = colors.primaryContainer
    val progress = animateFloatAsState(if (active) 1f else 0f, if (LocalOptions.current.reduceMotion) snap() else spring(stiffness = 540f, dampingRatio = 0.85f), label = "tab lift")
    Column(
        modifier.graphicsLayer().heightIn(min = 48.dp).clip(MaterialTheme.shapes.medium).selectable(active, role = Role.Tab, onClick = { select(index) })
            .padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(52.dp, 32.dp).drawBehind {
            val amount = progress.value.coerceIn(0f, 1f)
            if (amount > 0f) drawRoundRect(fill, alpha = amount, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2))
        }, contentAlignment = Alignment.Center) {
            Icon(dest, if (compact) label else null, Modifier.size(24.dp).graphicsLayer {
                // Both resting states render at native resolution.
                val t = progress.value.coerceIn(0f, 1f)
                scaleX = 1f + .32f * t * (1f - t)
                scaleY = scaleX
            }, tint)
        }
        if (!compact) Text(label, Modifier.fillMaxWidth(), color = tint, style = fonts.labelSmall,
            textAlign = TextAlign.Center)
    }
}

@Composable
internal fun Frame(
    greek: Boolean, tab: Int, select: (Int) -> Unit, onboarding: Boolean,
    language: (String) -> Unit, emergency: () -> Unit, accept: () -> Unit, draft: Boolean, page: @Composable (Int) -> Unit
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
            if (rail) Surface(Modifier.padding(12.dp).width(92.dp).align(Alignment.CenterVertically),
                border = BorderStroke(1.dp, colors.outlineVariant), shape = MaterialTheme.shapes.extraLarge) {
                val compactRail = compactDock(92.dp)
                Column(Modifier.selectableGroup().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                    destinations.indices.forEach { DockItem(it, tab == it, compactRail, move, Modifier.fillMaxWidth()) }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                BrandBar(greek, language, emergency)
                Box(Modifier.weight(1f).fillMaxWidth().pageEntrance(tab)) {
                    if (onboarding) Welcome(greek, draft, accept) else holder.SaveableStateProvider(tab) { page(tab) }
                }
                if (!onboarding && !rail && !WindowInsets.isImeVisible) {
                    Surface(Modifier.graphicsLayer().padding(start = pageGutter, end = pageGutter, bottom = 12.dp, top = 4.dp).fillMaxWidth(),
                        border = BorderStroke(1.dp, colors.outlineVariant), shape = MaterialTheme.shapes.extraLarge) {
                        BottomDock(tab, move)
                    }
                }
            }
        }
    }
}

@Composable
internal fun BottomDock(tab: Int, move: (Int) -> Unit) {
    BoxWithConstraints {
        val compact = compactDock((maxWidth - 12.dp) / destinations.size)
        Row(Modifier.fillMaxWidth().selectableGroup().padding(6.dp)) {
            destinations.indices.forEach { DockItem(it, tab == it, compact, move, Modifier.weight(1f)) }
        }
    }
}
