package app.pasito.intervalos

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle

val presets = listOf(
    "Primeros pasos" to Plan(run = 60, walk = 120, blocks = 6),
    "Principiante" to Plan(run = 180, walk = 120, blocks = 5),
    "Intermedio" to Plan(run = 300, walk = 120, blocks = 4),
    "Siete minutos" to Plan()
)

@Composable
fun Library(app: Pasito, close: () -> Unit, choose: (SavedPlan) -> Unit) {
    val plans by app.plans.collectAsStateWithLifecycle(emptyList())
    var removing by remember { mutableStateOf<SavedPlan?>(null) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Elegir plan") },
        text = {
            LazyColumn {
                item { Caption("PLANES INICIALES", Lime) }
                items(presets) { (name, plan) ->
                    TextButton({ choose(SavedPlan("", name, plan)) }, Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(name, color = White, fontWeight = FontWeight.Bold)
                            Text("${plan.blocks} bloques · ${clock(plan.total())}", color = Muted)
                        }
                    }
                }
                item { Caption("MIS PLANES", Lime) }
                if (plans.isEmpty()) item { Text("Ponle nombre al plan para guardarlo aquí.") }
                items(plans, key = { it.id }) { item ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton({ choose(item) }, Modifier.weight(1f)) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(item.name, color = White)
                                Text(clock(item.plan.total()), color = Muted)
                            }
                        }
                        IconButton({ choose(item.copy(id = "", name = "Copia de ${item.name}".take(40))) }) {
                            Icon(Icons.Default.Add, "Duplicar ${item.name}")
                        }
                        IconButton({ removing = item }) {
                            Icon(Icons.Default.Delete, "Eliminar ${item.name}")
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(close) { Text("Cerrar") } }
    )
    removing?.let { item ->
        AlertDialog(onDismissRequest = { removing = null },
            title = { Text("¿Eliminar ${item.name}?") },
            text = { Text("Las sesiones guardadas y el plan activo se conservarán.") },
            confirmButton = { TextButton({ app.deletePlan(item); removing = null }) { Text("Eliminar") } },
            dismissButton = { TextButton({ removing = null }) { Text("Cancelar") } })
    }
}

@Composable
fun BackupPanel(app: Pasito) {
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        if (it != null) app.transfer(it, false)
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) app.transfer(it, true)
    }
    var confirm by remember { mutableStateOf(false) }
    val enabled = app.current == null && !app.transferring
    Tile {
        Caption("COPIA DE SEGURIDAD", Lime)
        Text("Guarda el historial, tus planes y los ajustes en un archivo JSON sin cifrar. Elige una carpeta privada.", color = Muted)
        if (app.current != null) Text("Primero termina y guarda o descarta la sesión.")
        if (app.transferring) LinearProgressIndicator(Modifier.fillMaxWidth())
        Button({ save.launch("Pasito-${java.time.LocalDate.now()}.json") },
            Modifier.fillMaxWidth(), enabled = enabled) { Text("Exportar copia") }
        OutlinedButton({ confirm = true }, Modifier.fillMaxWidth(), enabled = enabled) { Text("Importar copia") }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("Importar copia") },
        text = { Text("Se añadirán sesiones y planes sin duplicar identificadores. El plan actual y los ajustes se sustituirán por los de la copia.") },
        confirmButton = { TextButton({
            confirm = false
            load.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
        }) { Text("Elegir archivo") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancelar") } })
    app.backupResult?.let { result ->
        AlertDialog(onDismissRequest = { app.backupResult = null }, title = { Text("Copia de seguridad") },
            text = { Text(result) },
            confirmButton = { TextButton({ app.backupResult = null }) { Text("Entendido") } })
    }
}

// Antes de la 0.2.1 solo se guardaban las duraciones del plan en uso.
fun Preferences.selection(plans: List<SavedPlan>): SavedPlan? {
    val matches = plans.filter { it.plan == plan }
    return if (activePlanId != null) matches.find { it.id == activePlanId } else matches.singleOrNull()
}

fun planTitle(plan: Plan, selected: SavedPlan?) = selected?.name
    ?: presets.find { it.second == plan }?.first
    ?: if (plan == Plan(5, 10, 5, 2, 5)) "Prueba de 40 segundos" else "Mi entrenamiento"
