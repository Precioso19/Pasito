package app.pasito.intervalos

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*

@Composable
fun Home(plan: Plan, s: Session?, last: Workout?, edit: () -> Unit, history: () -> Unit, open: () -> Unit) {
    ScrollPage {
        if (s != null) {
            Tile {
                Caption(when {
                    s.finished -> "SESIÓN SIN GUARDAR"
                    s.running -> "EN CURSO"
                    else -> "EN PAUSA"
                }, Lime)
                Text(if (s.finished) clock(s.elapsed) else "${s.step.phase.title} · ${clock(s.remaining)}",
                    fontWeight = FontWeight.Bold, fontSize = 30.sp)
                Action(if (s.finished) "Ver resultado" else "Volver a la sesión", click = open)
            }
        }
        Tile {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Caption(if (s == null) "TU ENTRENAMIENTO" else "PRÓXIMO PLAN", Lime)
                    Text(clock(plan.total()), fontSize = if (plan.total() < 3600) 54.sp else 39.sp,
                        fontWeight = FontWeight.ExtraBold, letterSpacing = (-2).sp)
                }
                FilledTonalIconButton(edit) { Icon(Icons.Default.Edit, "Editar plan") }
            }
            Timeline(plan)
            PlanSummary(plan)
        }
        if (s == null) Action("Iniciar entrenamiento", play = true, click = open)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Última sesión", Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            TextButton(history) { Text("Ver historial") }
        }
        if (last == null) Text("Cuando guardes tu primera sesión, aparecerá aquí.", color = Muted)
        else RecordCard(last)
    }
}

@Composable
fun Timeline(plan: Plan) {
    Row(Modifier.fillMaxWidth().height(12.dp).padding(vertical = 1.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (step in plan.steps()) {
            Box(Modifier.weight(step.seconds.toFloat()).fillMaxHeight()
                .background(step.phase.color, RoundedCornerShape(4.dp)))
        }
    }
}

@Composable
fun PlanSummary(plan: Plan) {
    for (step in plan.steps().filter { it.block <= 1 }) {
        Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(step.phase.color, CircleShape))
            Spacer(Modifier.width(12.dp))
            Text(step.phase.title, Modifier.weight(1f), fontSize = 17.sp)
            if (step.block > 0) Text("${plan.blocks} ×  ", color = Muted)
            Text(clock(step.seconds), fontWeight = FontWeight.Bold, fontSize = 17.sp)
        }
    }
}

private fun Plan.fields(): List<String> = arrayListOf("$warm", "$run", "$walk", "$blocks", "$cool")

@Composable
fun EditPlan(plan: Plan, hasSession: Boolean, save: (Plan) -> Unit) {
    var fields by rememberSaveable(plan) { mutableStateOf(plan.fields()) }
    val labels = listOf("Calentar", "Correr", "Caminar", "Bloques", "Enfriar")
    val ranges = listOf(0..1800, 1..3600, 1..3600, 1..30, 0..1800)
    val values = fields.map { it.toIntOrNull() ?: -1 }
    val valid = values.indices.all { values[it] in ranges[it] }
    val preview = if (valid) Plan(values[0], values[1], values[2], values[3], values[4]) else null
    ScrollPage {
        if (hasSession) Text("Los cambios se aplicarán al próximo entrenamiento.", color = Lime)
        Text("Cada bloque incluye correr y caminar. Usa 0 para omitir el calentamiento o el enfriamiento.", color = Muted)
        for (i in fields.indices) {
            val blocks = i == 3
            val range = ranges[i]
            val n = values[i]
            val unit = if (blocks) "" else " s"
            val label = labels[i]
            fun change(text: String) {
                if (text.length <= 4 && text.all(Char::isDigit))
                    fields = ArrayList(fields).apply { set(i, text) }
            }
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(fields[i], ::change, Modifier.weight(1f),
                        singleLine = true, label = { Text(label) },
                        suffix = { Text(unit) }, isError = n !in range,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(16.dp))
                    for (sign in listOf(-1, 1)) {
                        val delta = sign * if (blocks) 1 else 30
                        IconButton(onClick = { change((n + delta).coerceIn(range).toString()) },
                            modifier = Modifier.semantics {
                                contentDescription = "$label, " +
                                    (if (sign < 0) "restar " else "sumar ") +
                                    (if (blocks) "un bloque" else "30 segundos")
                            }) { Text(if (sign < 0) "−" else "+", fontSize = 24.sp, color = Lime) }
                    }
                }
                when {
                    n !in range -> Text("Introduce de ${range.first} a ${range.last}$unit", color = MaterialTheme.colorScheme.error)
                    !blocks -> Text(if (n == 0) "Omitir" else clock(n), color = Muted, fontSize = 13.sp)
                }
            }
        }
        if (preview != null) Tile {
            Caption("DURACIÓN TOTAL")
            Text(clock(preview.total()), fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Timeline(preview)
            PlanSummary(preview)
        }
        Action("Guardar plan", enabled = valid) { preview?.let(save) }
        TextButton({ fields = Plan(5, 10, 5, 2, 5).fields() }, Modifier.fillMaxWidth()) {
            Text("Cargar prueba de 40 segundos")
        }
        TextButton({ fields = Plan().fields() }, Modifier.fillMaxWidth()) {
            Text("Restaurar plan de 35 min 30 s")
        }
    }
}

@Composable
fun Settings(app: Pasito) = ScrollPage {
    Tile {
        val prefs = app.prefs
        Setting("Avisos de voz", prefs.voice) { app.update(prefs.copy(voice = it)) }
        Text("Usa una voz en español instalada en Android. Revisa el volumen multimedia.", color = Muted)
        HorizontalDivider()
        Setting("Vibración", prefs.vibration) { app.update(prefs.copy(vibration = it)) }
        Text("Un pulso al empezar, reanudar y cambiar de fase.", color = Muted)
    }
    Text("El plan y las sesiones se guardan en este dispositivo. No se requiere una cuenta ni acceso a Internet.", color = Muted)
}

@Composable
private fun Setting(label: String, value: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 18.sp)
        Switch(value, change, Modifier.semantics { contentDescription = label })
    }
}
