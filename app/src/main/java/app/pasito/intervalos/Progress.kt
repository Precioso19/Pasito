package app.pasito.intervalos

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

fun Workout.date(): LocalDate = Instant.ofEpochMilli(started).atZone(ZoneId.systemDefault()).toLocalDate()

data class Week(val sessions: Int, val active: Long, val previous: Long, val run: Long, val walk: Long, val missing: Boolean)

fun weekly(records: List<Workout>, today: LocalDate): Week {
    val monday = today.with(DayOfWeek.MONDAY)
    val week = records.filter { it.date() in monday..today }
    val last = records.filter { it.date() in monday.minusWeeks(1)..monday.minusDays(1) }
    return Week(week.count { it.activeMs > 0 }, week.sumOf { it.activeMs }, last.sumOf { it.activeMs },
        week.sumOf { it.runMs ?: 0L }, week.sumOf { it.walkMs ?: 0L }, week.any { it.runMs == null })
}

fun timeMs(ms: Long) = clock((ms / 1000).toInt())

@Composable
fun WeekSummary(records: List<Workout>, goal: Int) {
    val today = LocalDate.now()
    val week = remember(records, today) { weekly(records, today) }
    var calendar by remember { mutableStateOf(false) }
    Tile {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Caption("ESTA SEMANA", Lime)
                Text("${week.sessions} de $goal sesiones", fontSize = 21.sp, fontWeight = FontWeight.Bold)
            }
            IconButton({ calendar = true }) { Icon(Icons.Default.DateRange, "Calendario", tint = Lime) }
        }
        LinearProgressIndicator(progress = { (week.sessions.toFloat() / goal).coerceAtMost(1f) },
            modifier = Modifier.fillMaxWidth())
        Text("Activo · ${timeMs(week.active)}")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Correr\n${timeMs(week.run)}", color = Lime)
            Text("Caminar\n${timeMs(week.walk)}", color = Mint)
        }
        if (week.missing) Text("El desglose excluye sesiones antiguas sin datos por fase.", color = Muted)
        val delta = week.active - week.previous
        val change = when {
            delta > 0 -> "más"
            delta < 0 -> "menos"
            else -> ""
        }
        Text(if (delta == 0L) "Mismo tiempo que la semana pasada"
            else "${timeMs(abs(delta))} $change que la semana pasada", color = Muted, fontSize = 14.sp)
    }
    if (calendar) Calendar(records, today) { calendar = false }
}

@Composable
private fun Calendar(records: List<Workout>, today: LocalDate, close: () -> Unit) {
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    val days = remember(records) { records.groupBy { it.date() } }
    val label = month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale("es")))
    AlertDialog(onDismissRequest = close,
        title = { Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ month = month.minusMonths(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Anterior") }
            Text(label, Modifier.weight(1f), fontSize = 18.sp)
            IconButton({ month = month.plusMonths(1) }, enabled = month < YearMonth.from(today)) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Siguiente")
            }
        } },
        text = {
            Column {
                val offset = month.atDay(1).dayOfWeek.value - 1
                Row { for (c in "LMXJVSD") Box(Modifier.weight(1f), Alignment.Center) { Text("$c") } }
                repeat((month.lengthOfMonth() + offset + 6) / 7) { row ->
                    Row {
                        repeat(7) { col ->
                            val n = row * 7 + col - offset + 1
                            Box(Modifier.weight(1f).aspectRatio(1f), Alignment.Center) {
                                if (n in 1..month.lengthOfMonth()) {
                                    val count = days[month.atDay(n)]?.size ?: 0
                                    Box(Modifier.fillMaxSize().padding(1.dp)
                                        .background(if (count > 0) Lime else Color.Transparent, CircleShape)
                                        .clearAndSetSemantics { contentDescription = "Día $n, $count sesiones" },
                                        Alignment.Center) {
                                        Text("$n", color = if (count > 0) Black else White)
                                    }
                                }
                            }
                        }
                    }
                }
                Text("En verde, días con sesiones guardadas.", Modifier.padding(top = 14.dp))
            }
        }, confirmButton = { TextButton(close) { Text("Cerrar") } })
}
