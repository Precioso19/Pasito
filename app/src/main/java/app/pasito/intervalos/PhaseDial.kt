package app.pasito.intervalos

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class DialStyle(val from: Color, val to: Color, val icon: Int)

private val Phase.dial get() = when (this) {
    Phase.Ready -> DialStyle(Mint, Lime, R.drawable.ready)
    Phase.Warm -> DialStyle(Color(0xFFFFE367), Color(0xFFFF9A49), R.drawable.warming)
    Phase.Run -> DialStyle(Color(0xFF44F4D3), Lime, R.drawable.running)
    Phase.Walk -> DialStyle(Color(0xFF5FA8FF), Mint, R.drawable.walking)
    Phase.Cool -> DialStyle(Color(0xFF72B6FF), Color(0xFFC097FF), R.drawable.cooling)
}

val Session.fractionLeft: Float get() =
    if (preparing) prepMs / 5000f else 1f - inStep / (step.seconds * 1000f)

// Curvas estáticas. Construirlas una sola vez por tamaño, sin redibujar un mapa en cada pulso.
@Composable
fun Contours(color: Color, modifier: Modifier) {
    Spacer(modifier.drawWithCache {
        val w = size.width
        val h = size.height
        val lines = List(6) { n ->
            val shift = n * .043f
            Path().apply {
                moveTo(-.08f * w, (.16f + shift) * h)
                cubicTo(.2f*w, (-.09f+shift)*h, .24f*w, (.34f+shift)*h, .63f*w, (.1f+shift)*h)
                cubicTo(.8f*w, shift*h, .67f*w, (-.1f+shift)*h, 1.13f*w, (-.21f+shift)*h)
                moveTo(-.1f*w, (.66f+shift)*h)
                cubicTo(.17f*w, (.5f+shift)*h, .13f*w, (.87f+shift)*h, .41f*w, (.76f+shift)*h)
                cubicTo(.7f*w, (.65f+shift)*h, .73f*w, (1.08f+shift)*h, 1.13f*w, (.48f+shift)*h)
            }
        }
        val pen = Stroke(.8.dp.toPx())
        onDrawBehind {
            lines.forEachIndexed { i, path ->
                drawPath(path, color.copy(alpha = .14f + (i % 3) * .065f), style = pen)
            }
        }
    })
}

@Composable
fun PhaseDial(session: Session, modifier: Modifier = Modifier) {
    val phase = session.step.phase
    val style = phase.dial
    val from by animateColorAsState(style.from, tween(420), label = "Inicio de color")
    val to by animateColorAsState(style.to, tween(420), label = "Fin de color")
    // Al saltar o cambiar de fase se inicia el nuevo arco sin recorrer el anterior hacia atrás.
    val fraction = key(session.index, phase) {
        animateFloatAsState(session.fractionLeft,
            if (session.running) tween(245, easing = LinearEasing) else snap(), label = "Tiempo restante")
    }

    BoxWithConstraints(modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val width = size.minDimension * .057f
            val radius = size.minDimension * .46f
            val sweep = fraction.value.coerceIn(0f, 1f) * 360f
            val radians = (sweep - 90f) * PI / 180
            val tip = center + Offset(cos(radians).toFloat(), sin(radians).toFloat()) * radius
            drawCircle(Black, radius)
            drawCircle(from.copy(alpha = .12f), radius, style = Stroke(width))
            val area = Size(radius * 2, radius * 2)
            val origin = center - Offset(radius, radius)
            val gradient = Brush.sweepGradient(0f to from, (sweep / 360f).coerceAtLeast(.001f) to to, center = center)
            // Desde las doce en sentido antihorario, con el extremo brillante sobre el tiempo que queda.
            val end = Offset(size.width - tip.x, tip.y)
            scale(-1f, 1f) {
                rotate(-90f) {
                    for (extra in 1..4) {
                        drawArc(gradient, 0f, sweep, false, origin, area,
                            alpha = .035f, style = Stroke(width * (1f + extra * .42f), cap = StrokeCap.Round))
                    }
                    drawArc(gradient, 0f, sweep, false, origin, area, style = Stroke(width))
                }
            }
            drawCircle(from, width / 2, center - Offset(0f, radius))
            drawCircle(to, width / 2, end)
            drawCircle(Brush.radialGradient(listOf(to.copy(alpha = .9f), Color.Transparent), end, width * 2),
                width * 2, end)
            drawCircle(White, width * .41f, end)
        }
        val density = LocalDensity.current
        val iconSize = maxWidth * .18f
        val digits = with(density) { (maxWidth * if (session.remaining >= 3600) .166f else .246f).toSp() }
        val label = with(density) { (maxWidth * .092f).toSp() }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(phase.title, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                fontSize = label, lineHeight = label * 1.2f, color = to, fontWeight = FontWeight.ExtraBold)
            Text(clock(session.remaining), Modifier.clearAndSetSemantics {
                contentDescription = "Quedan ${durationWords(session.remaining)}"
            }, fontSize = digits, lineHeight = digits * 1.12f, maxLines = 1,
                fontWeight = FontWeight.ExtraBold, letterSpacing = (-.035).em)
            Icon(painterResource(style.icon), null, Modifier.size(iconSize), tint = to)
        }
    }
}
