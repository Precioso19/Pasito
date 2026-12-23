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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle

val Outfit = FontFamily(
    Font(R.font.outfit_400),
    Font(R.font.outfit_600, FontWeight.SemiBold),
    Font(R.font.outfit_800, FontWeight.ExtraBold)
)

val Black = Color(0xFF030605)
val Panel = Color(0xFF101815)
val White = Color(0xFFF1F5EF)
val Muted = Color(0xFFB2BFB8)
val Lime = Color(0xFFCCFA64)
val Mint = Color(0xFF64E4CC)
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

private enum class Page(val label: String, val icon: Int = 0) {
    Home("Inicio", R.drawable.inicio),
    Edit("Plan", R.drawable.plan),
    History("Historial", R.drawable.historial),
    Settings("Ajustes"),
    Active("Sesión")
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
            val typography = remember {
                val base = Typography()
                base.copy(
                    bodyLarge = base.bodyLarge.copy(fontFamily = Outfit),
                    bodyMedium = base.bodyMedium.copy(fontFamily = Outfit),
                    labelLarge = base.labelLarge.copy(fontFamily = Outfit, fontWeight = FontWeight.SemiBold),
                    labelMedium = base.labelMedium.copy(fontFamily = Outfit),
                    headlineSmall = base.headlineSmall.copy(fontFamily = Outfit, fontWeight = FontWeight.SemiBold)
                )
            }
            MaterialTheme(colorScheme = colors, typography = typography) {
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
        val s by remember { snapshotFlow { app.current } }
            .collectAsStateWithLifecycle(initialValue = remember { app.current }, minActiveState = androidx.lifecycle.Lifecycle.State.RESUMED)
        val plans by app.plans.collectAsStateWithLifecycle(emptyList())
        val selection = remember(app.prefs, plans) { app.prefs.selection(plans) }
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
                    NavigationBar(containerColor = Black, tonalElevation = 0.dp,
                        modifier = Modifier.drawBehind {
                            drawLine(Muted.copy(alpha = .16f), androidx.compose.ui.geometry.Offset.Zero,
                                androidx.compose.ui.geometry.Offset(size.width, 0f))
                        }) {
                        for (item in listOf(Page.Home, Page.Edit, Page.History)) {
                            NavigationBarItem(page == item, { page = item },
                                icon = { Icon(painterResource(item.icon), null, Modifier.size(25.dp)) }, label = { Text(item.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedTextColor = Lime, selectedIconColor = Lime, indicatorColor = Color.Transparent,
                                    unselectedTextColor = Muted,
                                    unselectedIconColor = Muted
                                ))
                        }
                    }
                }
            }
        ) { inner ->
            Column(Modifier.fillMaxSize().padding(inner).consumeWindowInsets(inner).imePadding()
                .padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.widthIn(max = 530.dp).fillMaxWidth().heightIn(min = if (page == Page.Active) 58.dp else 76.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (page == Page.Home) {
                        Icon(painterResource(R.drawable.speed), null, Modifier.size(42.dp), tint = Lime)
                        Spacer(Modifier.width(7.dp))
                    } else if (page == Page.Active || page == Page.Settings) {
                        IconButton(onClick = goHome) {
                            Icon(Icons.Default.KeyboardArrowDown, "Volver a Inicio", Modifier.size(32.dp))
                        }
                    }
                    Text(if (page == Page.Home) "Pasito" else page.label,
                        Modifier.weight(1f), fontSize = if (page == Page.Home) 29.sp else 24.sp,
                        fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp,
                        fontStyle = if (page == Page.Home) FontStyle.Italic else FontStyle.Normal,
                        textAlign = if (page == Page.Active) TextAlign.Center else TextAlign.Start)
                    if (page == Page.Active) Spacer(Modifier.width(48.dp))
                    if (page == Page.Home) IconButton({ page = Page.Settings }) {
                        Icon(Icons.Default.Settings, "Ajustes", Modifier.size(28.dp))
                    }
                }
                Box(Modifier.widthIn(max = 530.dp).fillMaxWidth()) {
                    when (page) {
                        Page.Home -> Home(app.prefs, selection, s, records,
                            edit = { page = Page.Edit }, history = { page = Page.History },
                            open = { if (s == null) start() else page = Page.Active })
                        Page.Edit -> EditPlan(app, selection) { plan, id ->
                            app.update(app.prefs.copy(plan = plan, activePlanId = id))
                            goHome()
                        }
                        Page.History -> History(records, app.prefs.weeklyGoal)
                        Page.Settings -> Settings(app)
                        Page.Active -> s?.let { Active(app, it) }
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
fun Tile(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().background(Panel, RoundedCornerShape(22.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
fun Caption(text: String, tint: Color = Muted) {
    Text(text, color = tint, fontSize = 13.sp, letterSpacing = 1.1.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
fun Action(label: String, enabled: Boolean = true, play: Boolean = false, click: () -> Unit) {
    Button(click, Modifier.fillMaxWidth().heightIn(min = 62.dp), enabled = enabled,
        shape = RoundedCornerShape(50)) {
        if (play || label == "Pausar") {
            Icon(painterResource(if (play) R.drawable.play else R.drawable.pause_bars),
                null, Modifier.padding(end = 9.dp).size(24.dp))
        }
        Text(label, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
    }
}
