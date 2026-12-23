package app.pasito.intervalos

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun Active(app: Pasito, s: Session) {
    if (!s.finished) {
        SessionControls(app, s)
        return
    }
    var discard by rememberSaveable { mutableStateOf(false) }
    ScrollPage {
        var effort by rememberSaveable(s.id) { mutableIntStateOf(0) }
        Tile {
            Caption(if (s.status == Status.Complete) "SESIÓN COMPLETA" else "SESIÓN PARCIAL", Lime)
            Text(clock(s.elapsed), fontSize = 46.sp, fontWeight = FontWeight.Bold)
            Text("Tiempo activo de ${clock(s.plan.total())} previstos.", color = Muted)
            if (s.skipped) Text("El tiempo de las fases saltadas no se suma al total.", color = Muted)
            if (s.runMs != null && s.walkMs != null)
                Text("Carrera ${timeMs(s.runMs)} · Caminata ${timeMs(s.walkMs)}", color = Mint)
            HorizontalDivider()
            Text("¿Cómo te sentiste?", fontWeight = FontWeight.Bold)
            Text(listOf("Esfuerzo opcional", "Muy suave", "Suave", "Moderado", "Intenso", "Muy intenso")[effort], color = Muted)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (level in 1..5) {
                    FilterChip(selected = level == effort,
                        onClick = { effort = if (effort == level) 0 else level },
                        label = { Text("$level") })
                }
            }
        }
        Action("Guardar sesión", !app.saving) { app.resolve(true, effort.takeIf { it > 0 }) }
        TextButton({ discard = true }, Modifier.fillMaxWidth(), enabled = !app.saving) { Text("Descartar") }
        if (discard) AlertDialog(
            onDismissRequest = { discard = false },
            title = { Text("¿Descartar la sesión?") },
            text = { Text("Se perderá el registro de este entrenamiento.") },
            confirmButton = { TextButton({ discard = false; app.resolve(false) }) { Text("Descartar") } },
            dismissButton = { TextButton({ discard = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun SessionControls(app: Pasito, s: Session) {
    val step = s.step
    val steps = s.plan.steps()
    val next = steps.getOrNull(if (s.preparing) 0 else s.index + 1)
    val block = when {
        s.preparing -> "Preparación"
        step.block > 0 -> "Bloque ${step.block} de ${s.plan.blocks}"
        else -> "Fase ${s.index + 1} de ${steps.size}"
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val gap = if (maxHeight < 700.dp) 10.dp else 15.dp
        val diameter = (maxHeight - 330.dp - gap * 5).coerceIn(248.dp, minOf(380.dp, maxWidth).coerceAtLeast(248.dp))
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(gap)) {
            if (s.status == Status.Interrupted)
                Text("Sesión interrumpida. Puedes reanudar desde el último punto guardado.", color = Lime)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Contours(if (step.phase == Phase.Run) Mint else step.phase.color, Modifier.matchParentSize())
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val chip = RoundedCornerShape(50)
                    Text(if (s.running) block else "En pausa · $block",
                        Modifier.background(Color(0xFF14241D), chip).border(1.dp, Muted.copy(alpha = .35f), chip)
                            .padding(horizontal = 17.dp, vertical = 5.dp),
                        color = if (s.running) White else Lime, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(7.dp))
                    PhaseDial(s, Modifier.width(diameter))
                }
            }
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Metric("Tiempo activo", clock(s.elapsed), White, Modifier.weight(1f), true)
                Metric("Después", if (next == null) "Fin" else "${next.phase.title} · ${clock(next.seconds)}",
                    next?.phase?.color ?: Lime, Modifier.weight(1.15f), false)
            }
            if (app.prefs.voice && app.voiceUnavailable)
                Text("Voz en español no disponible. El cronómetro sigue funcionando.", color = Muted)
            if (s.running) Action("Pausar") { app.pause() }
            else Action("Reanudar", play = true) { app.startOrResume() }
            OutlinedButton({ app.skip() }, Modifier.fillMaxWidth().heightIn(min = 56.dp),
                border = BorderStroke(2.dp, Lime)) {
                Text(if (s.preparing) "Empezar ya" else "Saltar fase",
                    fontSize = 19.sp, fontWeight = FontWeight.Bold, color = White)
            }
            TextButton({ app.finish() }, Modifier.fillMaxWidth()) {
                Text("Terminar sesión", color = Muted, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun Metric(title: String, value: String, tint: Color, modifier: Modifier, large: Boolean) {
    val shape = RoundedCornerShape(20.dp)
    Column(modifier.fillMaxHeight().background(Panel, shape).border(1.dp, Color(0xFF354A41), shape)
        .padding(horizontal = 12.dp, vertical = 10.dp).semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.SpaceBetween) {
        Text(title, color = Muted, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        Text(value, fontWeight = FontWeight.ExtraBold, fontSize = if (large && value.length < 7) 27.sp else 16.sp,
            color = tint, lineHeight = 27.sp)
    }
}

private val dateFormat = DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm", Locale("es"))

@Composable
fun History(records: List<Workout>, goal: Int) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
        item { WeekSummary(records, goal) }
        if (records.isEmpty()) item {
            Tile {
                Caption("SIN SESIONES")
                Text("Inicia un entrenamiento y guárdalo al terminar para ver aquí tu progreso.")
            }
        } else {
            item {
                Tile {
                    Caption("DURACIÓN RECIENTE")
                    val recent = records.take(7).reversed()
                    val max = recent.maxOf { it.activeMs }.coerceAtLeast(1)
                    Row(Modifier.fillMaxWidth().height(104.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Bottom) {
                        for (r in recent) {
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.widthIn(max = 38.dp).fillMaxWidth()
                                    .height((4 + 74f * r.activeMs / max).dp)
                                    .background(if (r.status == Status.Complete) Lime else Mint,
                                        RoundedCornerShape(6.dp)))
                                Text(Instant.ofEpochMilli(r.started).atZone(ZoneId.systemDefault())
                                    .dayOfMonth.toString(), fontSize = 12.sp)
                            }
                        }
                    }
                    Text(if (recent.size == 1) "Última sesión" else "Últimas ${recent.size} · de la más antigua a la más reciente", fontSize = 13.sp, color = Muted)
                }
            }
            items(records, key = { it.id }) { RecordCard(it) }
        }
    }
}

@Composable
fun RecordCard(r: Workout) {
    var details by rememberSaveable(r.id) { mutableStateOf(false) }
    val complete = r.status == Status.Complete
    Tile {
        Caption(if (complete) "COMPLETA" else "PARCIAL", if (complete) Lime else Mint)
        Text(dateFormat.format(Instant.ofEpochMilli(r.started).atZone(ZoneId.systemDefault())), color = Muted)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(clock((r.activeMs / 1000).toInt()), Modifier.weight(1f),
                fontWeight = FontWeight.Bold, fontSize = 24.sp)
            TextButton({ details = !details }) { Text(if (details) "Ocultar" else "Ver plan") }
        }
        if (details) {
            HorizontalDivider()
            r.effort?.let { Text("Esfuerzo · $it de 5") }
            if (r.runMs != null && r.walkMs != null)
                Text("Carrera ${timeMs(r.runMs)} · Caminata ${timeMs(r.walkMs)}", color = Mint)
            Text("Plan previsto · ${clock(r.plan.total())}")
            PlanSummary(r.plan)
        }
    }
}
