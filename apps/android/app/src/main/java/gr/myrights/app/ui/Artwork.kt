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
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import gr.myrights.app.ui.theme.Glass
import gr.myrights.app.ui.theme.Pine
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform

// Shared 100-unit geometry with the launcher and themed icon.
private val portico = androidx.compose.ui.graphics.vector.PathParser()
    .parsePathString("M5,24 Q5,21 9,19 L46,3 Q50,1 54,3 L91,19 Q95,21 95,24 L95,29 L5,29Z M13,36H29V67H13Z M42,36H58V67H42Z M71,36H87V67H71Z").toPath()
private val voice = androidx.compose.ui.graphics.vector.PathParser()
    .parsePathString("M5,74H95V80 Q95,85 90,85H65L48,98 Q45,100 45,96V85H10 Q5,85 5,80Z").toPath()

private fun DrawScope.emblem(x: Float, y: Float, width: Float, ink: Color, accent: Color) = withTransform({
    translate(x, y)
    scale(width / 100f, width / 100f, Offset.Zero)
}) {
    drawPath(portico, ink)
    drawPath(voice, accent)
}

@Composable
internal fun Mark(modifier: Modifier) {
    Canvas(modifier) {
        val width = size.minDimension
        // Crop of the fly end, nine equal bands. Keep the portico clear of the stripes.
        val band = width / 9f
        val edge = width * .27f
        drawRoundRect(Color(0xFFF8FCFF), cornerRadius = CornerRadius(width * .22f))
        val outline = Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(
                androidx.compose.ui.geometry.Rect(Offset.Zero, size), CornerRadius(width * .22f)))
        }
        clipPath(outline) {
            for (i in 0..8 step 2) {
                drawRect(Color(0xFFA8D6F4), Offset(0f, i * band), Size(width, band))
                drawRect(Color(0xFF0667AC), Offset(width - edge, i * band), Size(edge, band))
            }
            drawCircle(Color(0xFFF8FCFF), width * .405f, Offset(width * .44f, width / 2))
            emblem(width * .08f, width * .12f, width * .72f, Pine, Color(0xFF087CA6))
        }
    }
}

@Composable
internal fun Illustration(folder: Boolean = false) {
    val halo = colors.primary
    Canvas(Modifier.fillMaxWidth().height(if (folder) 174.dp else 192.dp)) {
        val scale = minOf(size.width / 330f, size.height / 190f)
        withTransform({
            translate((size.width - 330f * scale) / 2f, (size.height - 190f * scale) / 2f)
            scale(scale, scale, Offset.Zero)
        }) {
            val center = Offset(165f, 95f)
            drawCircle(halo.copy(.06f), 91f, center)
            drawCircle(halo.copy(.11f), 77f, center)
            withTransform({ rotate(-14f, center) }) {
                drawOval(halo.copy(.24f), Offset(21f, 46f), Size(288f, 98f), style = Stroke(1.2f))
                drawCircle(halo, 4f, Offset(21f, 95f))
                drawCircle(Color(0xFFE7A852), 5f, Offset(287f, 69f))
            }
            for ((x, y) in listOf(68f to 58f, 269f to 137f, 248f to 26f)) {
                drawPath(Path().apply {
                    moveTo(x, y - 10); quadraticTo(x, y, x + 8, y)
                    quadraticTo(x, y, x, y + 10); quadraticTo(x, y, x - 8, y)
                    quadraticTo(x, y, x, y - 10)
                }, halo.copy(.7f))
            }
            drawOval(Pine.copy(.12f), Offset(98f, 158f), Size(142f, 14f))
            withTransform({ rotate(-10f, center) }) {
                drawRoundRect(Color(0xFF59C9AE), Offset(94f, 35f), Size(112f, 116f), CornerRadius(14f))
            }
            withTransform({ rotate(7f, center) }) {
                drawRoundRect(Color(0xFFB2ECDD), Offset(119f, 20f), Size(103f, 130f), CornerRadius(14f))
                drawRoundRect(Color.White, Offset(115f, 15f), Size(103f, 130f), CornerRadius(14f))
                drawCircle(Color(0xFF00A486), 11f, Offset(141f, 42f))
                drawLine(Pine, Offset(161f, 42f), Offset(193f, 42f), 6f, StrokeCap.Round)
                for (i in 0..3) drawLine(Color(0xFFB4D7CF), Offset(134f, 68f + i * 15),
                    Offset(if (i == 3) 170f else 197f, 68f + i * 15), 5f, StrokeCap.Round)
            }
            if (folder) {
                drawPath(Path().apply {
                    moveTo(94f, 146f); lineTo(80f, 82f); quadraticTo(77f, 69f, 91f, 69f)
                    lineTo(127f, 69f); lineTo(143f, 82f); lineTo(221f, 82f)
                    quadraticTo(234f, 82f, 234f, 94f); lineTo(238f, 146f)
                    quadraticTo(238f, 159f, 223f, 159f); lineTo(110f, 159f); quadraticTo(96f, 159f, 94f, 146f)
                }, Brush.linearGradient(listOf(Color(0xFF008675), Pine), Offset(119f, 58f), Offset(160f, 176f)))
                drawLine(Glass, Offset(112f, 106f), Offset(144f, 106f), 5f, StrokeCap.Round)
            }
            val badge = if (folder) Offset(221f, 136f) else Offset(210f, 117f)
            val diameter = if (folder) 86f else 118f
            drawCircle(Color(0xFFD9F9EF), diameter / 2f, badge)
            val side = diameter * .73f
            emblem(badge.x - side / 2f, badge.y - side / 2f, side, Pine, Color(0xFF087CA6))
        }
    }
}

@Composable
internal fun ProBanner(greek: Boolean, active: Boolean, click: (() -> Unit)? = null) {
    val modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
        .background(Brush.linearGradient(listOf(Pine, Color(0xFF08675F))))
    Box(if (click == null) modifier else modifier.clickable(role = Role.Button, onClick = click)) {
        Canvas(Modifier.matchParentSize()) {
            repeat(8) {
                drawCircle(Glass.copy(alpha = .15f), (50 + it * 12).dp.toPx(), Offset(size.width, 0f), style = Stroke(1.dp.toPx()))
            }
        }
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (greek) "Δικαιώματα Pro" else "MyRightsGR Pro", style = fonts.titleLarge, color = Color.White)
                Text(
                    if (active) (if (greek) "Ενεργό" else tr("Unlocked"))
                    else if (greek) "Εφάπαξ αγορά μέσω Google Play" else tr("One-time purchase on Google Play"),
                    style = fonts.bodyMedium, color = Glass
                )
            }
            if (!needsTextSpace) Token(if (click == null) Icons.Outlined.AutoAwesome else Icons.AutoMirrored.Rounded.ArrowForward, Pine, Glass)
        }
    }
}
