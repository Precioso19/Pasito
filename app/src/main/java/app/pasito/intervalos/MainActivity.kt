package app.pasito.intervalos

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle

val Black = Color(0xFF090C0B)
val Panel = Color(0xFF141A17)
val White = Color(0xFFF1F5EF)
val Muted = Color(0xFFA6B4A9)
val Lime = Color(0xFFC8F76B)
val Mint = Color(0xFF70D7C3)
val Phase.color get() = when (this) {
    Phase.Ready -> Mint
    Phase.Warm -> Color(0xFFEFBA72)
    Phase.Run -> Lime
    Phase.Walk -> Mint
    Phase.Cool -> Color(0xFF9CAFF0)
}

private val colors = darkColorScheme(
    primary = Lime, onPrimary = Black, secondary = Mint, secondaryContainer = Color(0xFF29371F),
    onSecondaryContainer = Lime, background = Black, onBackground = White,
    surface = Panel, onSurface = White, onSurfaceVariant = Muted, outline = Color(0xFF617064)
)

private enum class Page(val label: String, val icon: ImageVector) {
    Home("Inicio", Icons.Default.Home),
    Edit("Plan", Icons.Default.Edit),
    History("Historial", Icons.Default.DateRange),
    Settings("Ajustes", Icons.Default.Settings),
    Active("Sesión", Icons.Default.PlayArrow)
}

class MainActivity : ComponentActivity() {
    private var opened by mutableIntStateOf(0)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == "sesion") opened++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as Pasito
        setContent {
            MaterialTheme(colorScheme = colors) {
                if (app.loaded) Screens(app) else Box(Modifier.fillMaxSize().background(Black), Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }
    }

    @Composable
    private fun Screens(app: Pasito) {
        var page by rememberSaveable {
            mutableStateOf(if (app.current == null) Page.Home else Page.Active)
        }
        val s = app.current
        val records by app.history.collectAsStateWithLifecycle(emptyList())
        val goHome = { page = Page.Home }
        BackHandler(page != Page.Home, goHome)
        LaunchedEffect(opened) { if (opened > 0 && app.current != null) page = Page.Active }
        LaunchedEffect(s?.id) { if (s == null && page == Page.Active) goHome() }

        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            if (!it) app.warning = "Las notificaciones están desactivadas. Puedes volver a la sesión desde Inicio."
            app.startOrResume()
            page = Page.Active
        }
        val start = {
            if (app.current == null && Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                app.startOrResume()
                page = Page.Active
            }
        }
        val snackbar = remember { SnackbarHostState() }
        LaunchedEffect(app.warning) {
            app.warning?.let { snackbar.showSnackbar(it); app.warning = null }
        }

        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (page != Page.Active && page != Page.Settings) {
                    NavigationBar(containerColor = Panel) {
                        for (item in listOf(Page.Home, Page.Edit, Page.History)) {
                            NavigationBarItem(page == item, { page = item },
                                icon = { Icon(item.icon, null) }, label = { Text(item.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedTextColor = Lime, unselectedTextColor = Muted,
                                    unselectedIconColor = Muted
                                ))
                        }
                    }
                }
            }
        ) { inner ->
            Column(Modifier.fillMaxSize().padding(inner).consumeWindowInsets(inner).imePadding()
                .padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.widthIn(max = 530.dp).fillMaxWidth().heightIn(min = 72.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (page == Page.Home) {
                        Image(painterResource(R.drawable.pasito), null, Modifier.size(33.dp))
                        Spacer(Modifier.width(10.dp))
                    } else if (page == Page.Active || page == Page.Settings) {
                        IconButton(onClick = goHome) { Icon(Icons.Default.KeyboardArrowDown, "Volver a Inicio") }
                    }
                    Text(if (page == Page.Home) "Pasito" else page.label,
                        Modifier.weight(1f), fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
                    if (page == Page.Home) IconButton({ page = Page.Settings }) {
                        Icon(Icons.Default.Settings, "Ajustes")
                    }
                }
                Box(Modifier.widthIn(max = 530.dp).fillMaxWidth()) {
                    when (page) {
                        Page.Home -> Home(app.prefs.plan, s, records.firstOrNull(),
                            edit = { page = Page.Edit }, history = { page = Page.History },
                            open = { if (s == null) start() else page = Page.Active })
                        Page.Edit -> EditPlan(app) {
                            app.update(app.prefs.copy(plan = it))
                            goHome()
                        }
                        Page.History -> History(records, app.prefs.weeklyGoal)
                        Page.Settings -> Settings(app)
                        Page.Active -> if (s != null) Active(app, s)
                    }
                }
            }
        }
    }
}

@Composable
fun ScrollPage(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
}

@Composable
fun Tile(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(26.dp)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
fun Caption(text: String, tint: Color = Muted) {
    Text(text, color = tint, fontSize = 13.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
}

@Composable
fun Action(label: String, enabled: Boolean = true, play: Boolean = false, click: () -> Unit) {
    Button(click, Modifier.fillMaxWidth().heightIn(min = 62.dp), enabled = enabled,
        shape = RoundedCornerShape(20.dp)) {
        if (play) Icon(Icons.Default.PlayArrow, null, Modifier.padding(end = 8.dp).size(25.dp))
        Text(label, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}
