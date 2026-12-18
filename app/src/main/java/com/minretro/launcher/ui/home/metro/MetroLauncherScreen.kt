package com.minretro.launcher.ui.home.metro

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minretro.launcher.R
import com.minretro.launcher.ui.theme.MetroFontFamily
import com.minretro.launcher.ui.theme.MetroText
import com.minretro.launcher.ui.theme.LcdMetroColors
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime

private val CLOCK_FORMATTER = DateTimeFormatter.ofPattern("HH:mm")

private enum class MetroScreen { Home, All, Settings }

private data class GatePuzzle(val n1: Int, val n2: Int) {
    val answer: Int get() = n1 + n2
}

private sealed interface AllAppsEntry {
    data class Header(val letter: String) : AllAppsEntry
    data class App(val app: MetroAppInfo) : AllAppsEntry
}

/** Builds two three-digit numbers made from six different digits, with a four-digit sum. */
private fun makePuzzle(): GatePuzzle {
    while (true) {
        val digits = (0..9).shuffled()
        val n1 = digits[0] * 100 + digits[1] * 10 + digits[2]
        val n2 = digits[3] * 100 + digits[4] * 10 + digits[5]
        if (digits[0] != 0 && digits[3] != 0 && n1 + n2 >= 1000) {
            return GatePuzzle(n1, n2)
        }
    }
}

/**
 * The LCD Metro design: a clock, text-only Home tiles, an A-Z app list, Launcher Settings, and an
 * arithmetic gate in front of puzzle apps. It reads only the app list and the saved sets.
 */
@Composable
fun MetroLauncherScreen(
    viewModel: MetroViewModel
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var screen by rememberSaveable { mutableStateOf(MetroScreen.Home) }
    var toast by remember { mutableStateOf<String?>(null) }
    val settingsSearchState = remember { TextFieldState() }

    var gateApp by remember { mutableStateOf<MetroAppInfo?>(null) }
    var gatePuzzle by remember { mutableStateOf(GatePuzzle(0, 0)) }
    var gateInput by rememberSaveable { mutableStateOf("") }
    var gateMessage by rememberSaveable { mutableStateOf("") }

    fun cancelGate() {
        gateApp = null
        gateInput = ""
        gateMessage = ""
    }

    fun goBack() {
        when {
            gateApp != null -> cancelGate()
            screen != MetroScreen.Home -> screen = MetroScreen.Home
        }
    }

    fun launch(app: MetroAppInfo) {
        toast = context.getString(
            R.string.opening_app,
            app.name.replaceFirstChar { it.uppercase() }
        )
        viewModel.launch(app)
    }

    fun submitGate() {
        if (gateInput.length != 4) {
            gateMessage = context.getString(R.string.gate_enter_four_digits)
            return
        }
        if (gateInput.toInt() != gatePuzzle.answer) {
            gateInput = ""
            gateMessage = context.getString(R.string.gate_try_again)
            return
        }
        val app = gateApp
        cancelGate()
        if (app != null) launch(app)
    }

    fun gateDigit(digit: String) {
        if (gateInput.length >= 4) return
        gateInput += digit
        gateMessage = ""
        if (gateInput.length == 4) submitGate()
    }

    fun gateDelete() {
        gateInput = gateInput.dropLast(1)
        gateMessage = ""
    }

    fun openApp(app: MetroAppInfo) {
        val puzzleApps = state.puzzleAppIds ?: state.allApps.map { it.id }.toSet()
        if (app.id !in puzzleApps) {
            launch(app)
            return
        }
        gateApp = app
        gatePuzzle = makePuzzle()
        gateInput = ""
        gateMessage = ""
    }

    BackHandler(enabled = gateApp != null || screen != MetroScreen.Home) {
        goBack()
    }

    LaunchedEffect(toast) {
        if (toast == null) return@LaunchedEffect
        delay(1500)
        toast = null
    }

    val homeApps = state.homeApps
    val allApps = state.allApps
    val puzzleApps = state.puzzleAppIds ?: state.allApps.map { it.id }.toSet()

    val topInsets = WindowInsets.statusBars
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LcdMetroColors.Background)
            .windowInsetsPadding(topInsets.union(WindowInsets.navigationBars))
    ) {
        Box(modifier = Modifier.weight(1f)) {
            when (screen) {
                MetroScreen.Home -> MetroHomeScreen(
                    homeApps = homeApps,
                    onAppClick = { openApp(it) },
                    onAllAppsClick = { screen = MetroScreen.All }
                )

                MetroScreen.All -> MetroAllAppsScreen(
                    apps = state.filteredApps,
                    searchState = viewModel.searchState,
                    onAppClick = { openApp(it) },
                    onSettingsClick = { screen = MetroScreen.Settings }
                )

                MetroScreen.Settings -> MetroSettingsScreen(
                    apps = allApps,
                    searchState = settingsSearchState,
                    homeApps = state.homeAppIds,
                    puzzleApps = puzzleApps,
                    onTogglePuzzle = { viewModel.togglePuzzle(it) },
                    onToggleHome = { viewModel.toggleHome(it) },
                    onDone = { goBack() }
                )
            }

            toast?.let { message ->
                MetroToast(message = message, modifier = Modifier.align(Alignment.BottomCenter))
            }

            gateApp?.let { app ->
                MetroGate(
                    appName = app.name,
                    puzzle = gatePuzzle,
                    input = gateInput,
                    message = gateMessage,
                    onDigit = { gateDigit(it) },
                    onDelete = { gateDelete() },
                    onSubmit = { submitGate() },
                    onCancel = { cancelGate() }
                )
            }
        }

    }
}

@Composable
private fun rememberCurrentMetroTime(): LocalDateTime {
    val context = LocalContext.current
    var time by remember { mutableStateOf(LocalDateTime.now()) }
    LifecycleResumeEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                time = LocalDateTime.now()
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(Intent.ACTION_TIME_TICK),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onPauseOrDispose { context.unregisterReceiver(receiver) }
    }
    return time
}

@Composable
private fun MetroHomeScreen(
    homeApps: List<MetroAppInfo>,
    onAppClick: (MetroAppInfo) -> Unit,
    onAllAppsClick: () -> Unit
) {
    val formatter = CLOCK_FORMATTER
    val now = rememberCurrentMetroTime()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            MetroText(
                text = formatter.format(now),
                color = LcdMetroColors.Ink,
                fontSize = 60.sp,
                lineHeight = 60.sp,
                fontWeight = FontWeight.W600,
                fontFamily = MetroFontFamily,
                letterSpacing = 0.04.em
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center
        ) {
            if (homeApps.isEmpty()) {
                MetroText(
                    text = stringResource(R.string.no_apps_home),
                    color = LcdMetroColors.Muted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = MetroFontFamily,
                    letterSpacing = 0.08.em,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp)
                )
            } else {
                homeApps.forEach { app ->
                    MetroHomeTile(app = app, onClick = { onAppClick(app) })
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }

        MetroNextButton(
            text = stringResource(R.string.all_apps),
            height = 58.dp,
            fontSize = 15.sp,
            onClick = onAllAppsClick
        )
    }
}

@Composable
private fun MetroHomeTile(app: MetroAppInfo, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .metroPress(LcdMetroColors.Tile, LcdMetroColors.TilePressed, onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        MetroLabel(
            text = app.name.uppercase(),
            size = 18.sp,
            color = LcdMetroColors.OnTile,
            letterSpacing = 0.08.em
        )
    }
}

@Composable
private fun MetroAllAppsScreen(
    apps: List<MetroAppInfo>,
    searchState: TextFieldState,
    onAppClick: (MetroAppInfo) -> Unit,
    onSettingsClick: () -> Unit
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val grouped = remember(apps) {
        val byLetter = apps.groupBy {
            it.name.firstOrNull()?.uppercaseChar()?.toString() ?: "#"
        }
        val entries = mutableListOf<AllAppsEntry>()
        val firstIndex = mutableMapOf<String, Int>()
        byLetter.keys.sorted().forEach { letter ->
            firstIndex[letter] = entries.size
            entries.add(AllAppsEntry.Header(letter))
            byLetter.getValue(letter)
                .sortedBy { it.name.lowercase() }
                .forEach { entries.add(AllAppsEntry.App(it)) }
        }
        entries to firstIndex
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)
    ) {
        MetroSearchField(searchState = searchState)

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(top = 12.dp)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Top
            ) {
                items(
                    items = grouped.first,
                    key = { entry ->
                        when (entry) {
                            is AllAppsEntry.Header -> "header-${entry.letter}"
                            is AllAppsEntry.App -> entry.app.id
                        }
                    }
                ) { entry ->
                    when (entry) {
                        is AllAppsEntry.Header -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp, bottom = 4.dp, end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MetroText(
                                    text = entry.letter,
                                    color = LcdMetroColors.Ink,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = MetroFontFamily
                                )
                                Box(
                                    modifier = Modifier
                                        .height(1.5.dp)
                                        .weight(1f)
                                        .padding(start = 8.dp)
                                        .background(LcdMetroColors.Rule)
                                )
                            }
                        }

                        is AllAppsEntry.App -> MetroText(
                            text = entry.app.name.uppercase(),
                            color = LcdMetroColors.Ink,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.W600,
                            fontFamily = MetroFontFamily,
                            letterSpacing = 0.02.em,
                            maxLines = 1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onAppClick(entry.app) }
                                .padding(vertical = 10.dp, horizontal = 8.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .width(24.dp)
                    .fillMaxHeight()
                    .padding(vertical = 2.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                for (letter in 'A'..'Z') {
                    val index = grouped.second[letter.toString()]
                    MetroText(
                        text = letter.toString(),
                        color = if (index != null) LcdMetroColors.Ink else LcdMetroColors.Rule,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = MetroFontFamily,
                        modifier = if (index != null) {
                            Modifier.clickable {
                                scope.launch { listState.scrollToItem(index) }
                            }
                        } else {
                            Modifier
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(LcdMetroColors.Rule)
        )
        MetroNextButton(
            text = "LAUNCHER SETTINGS",
            height = 48.dp,
            fontSize = 13.sp,
            onClick = onSettingsClick
        )
    }
}

@Composable
private fun MetroSettingsScreen(
    apps: List<MetroAppInfo>,
    searchState: TextFieldState,
    homeApps: Set<String>,
    puzzleApps: Set<String>,
    onTogglePuzzle: (MetroAppInfo) -> Unit,
    onToggleHome: (MetroAppInfo) -> Unit,
    onDone: () -> Unit
) {
    val query = searchState.text.toString().trim()
    val visibleApps = if (query.isEmpty()) {
        apps
    } else {
        apps.filter { it.name.contains(query, ignoreCase = true) }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MetroLabel(
                text = stringResource(R.string.launcher_settings),
                size = 15.sp,
                letterSpacing = 0.12.em
            )
            Box(
                modifier = Modifier
                    .background(LcdMetroColors.Tile)
                    .clickable(onClick = onDone)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                MetroLabel(text = stringResource(R.string.done), size = 12.sp, color = LcdMetroColors.OnTile)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        MetroSearchField(searchState = searchState)
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MetroText(
                text = stringResource(R.string.app_column),
                color = LcdMetroColors.Muted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = MetroFontFamily,
                letterSpacing = 0.08.em,
                modifier = Modifier.weight(1f)
            )
            SettingHeader(text = stringResource(R.string.puzzle_column))
            SettingHeader(text = stringResource(R.string.home_column))
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(end = 8.dp)
        ) {
            items(items = visibleApps, key = { it.id }) { app ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MetroText(
                        text = app.name.uppercase(),
                        color = LcdMetroColors.Ink,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = MetroFontFamily,
                        letterSpacing = 0.02.em,
                        maxLines = 1,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    SettingToggle(
                        on = app.id in puzzleApps,
                        onClick = { onTogglePuzzle(app) }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    SettingToggle(
                        on = app.id in homeApps,
                        onClick = { onToggleHome(app) }
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(LcdMetroColors.Rule)
                )
            }
        }
    }
}

@Composable
private fun SettingHeader(text: String) {
    MetroText(
        text = text,
        color = LcdMetroColors.Muted,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = MetroFontFamily,
        letterSpacing = 0.08.em,
        textAlign = TextAlign.Center,
        modifier = Modifier.width(54.dp)
    )
}

@Composable
private fun SettingToggle(on: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .width(54.dp)
            .height(30.dp)
            .background(if (on) LcdMetroColors.Tile else LcdMetroColors.Rule)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        MetroText(
            text = stringResource(if (on) R.string.toggle_on else R.string.toggle_off),
            color = if (on) LcdMetroColors.OnTile else LcdMetroColors.Ink,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = MetroFontFamily
        )
    }
}

@Composable
private fun MetroGate(
    appName: String,
    puzzle: GatePuzzle,
    input: String,
    message: String,
    onDigit: (String) -> Unit,
    onDelete: () -> Unit,
    onSubmit: () -> Unit,
    onCancel: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LcdMetroColors.Background)
            .focusable()
            .focusRequester(focusRequester)
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.Zero -> onDigit("0")
                    Key.One -> onDigit("1")
                    Key.Two -> onDigit("2")
                    Key.Three -> onDigit("3")
                    Key.Four -> onDigit("4")
                    Key.Five -> onDigit("5")
                    Key.Six -> onDigit("6")
                    Key.Seven -> onDigit("7")
                    Key.Eight -> onDigit("8")
                    Key.Nine -> onDigit("9")
                    Key.Backspace -> onDelete()
                    Key.Enter -> onSubmit()
                    Key.Escape -> onCancel()
                    else -> return@onKeyEvent false
                }
                true
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            MetroLabel(text = appName.uppercase(), size = 17.sp, letterSpacing = 0.14.em)
            Spacer(modifier = Modifier.height(20.dp))

            Row(verticalAlignment = Alignment.Bottom) {
                MetroText(
                    text = puzzle.n1.toString(),
                    color = LcdMetroColors.Ink,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = MetroFontFamily,
                    letterSpacing = 0.1.em
                )
                Spacer(modifier = Modifier.width(12.dp))
                MetroText(
                    text = "+",
                    color = LcdMetroColors.Ink,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = MetroFontFamily
                )
                Spacer(modifier = Modifier.width(12.dp))
                MetroText(
                    text = puzzle.n2.toString(),
                    color = LcdMetroColors.Ink,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = MetroFontFamily,
                    letterSpacing = 0.1.em
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .width(210.dp)
                    .height(2.dp)
                    .background(LcdMetroColors.Ink)
            )
            Spacer(modifier = Modifier.height(16.dp))

            Box(
                modifier = Modifier
                    .width(210.dp)
                    .height(50.dp)
                    .background(LcdMetroColors.Tile),
                contentAlignment = Alignment.Center
            ) {
                MetroText(
                    text = input.ifEmpty { "_" },
                    color = LcdMetroColors.OnTile,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = MetroFontFamily,
                    letterSpacing = 0.2.em
                )
            }
            MetroText(
                text = message,
                color = LcdMetroColors.Ink,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = MetroFontFamily,
                letterSpacing = 0.08.em,
                modifier = Modifier.height(16.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (row in listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { digit -> GateKey(digit = digit, onClick = { onDigit(digit) }) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Spacer(modifier = Modifier.width(GATE_KEY_WIDTH))
                    GateKey(digit = "0", onClick = { onDigit("0") })
                    Spacer(modifier = Modifier.width(GATE_KEY_WIDTH))
                }
            }
        }
    }
}

private val GATE_KEY_WIDTH = 64.dp
private val GATE_KEY_HEIGHT = 46.dp

@Composable
private fun GateKey(digit: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(GATE_KEY_WIDTH)
            .height(GATE_KEY_HEIGHT)
            .metroPress(LcdMetroColors.Tile, LcdMetroColors.TilePressed, onClick),
        contentAlignment = Alignment.Center
    ) {
        MetroText(
            text = digit,
            color = LcdMetroColors.OnTile,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = MetroFontFamily
        )
    }
}

@Composable
private fun MetroNextButton(
    text: String,
    height: androidx.compose.ui.unit.Dp,
    fontSize: androidx.compose.ui.unit.TextUnit,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .metroPress(LcdMetroColors.TileHover, LcdMetroColors.NextPressed, onClick),
        contentAlignment = Alignment.Center
    ) {
        MetroText(
            text = text,
            color = LcdMetroColors.OnTile,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            fontFamily = MetroFontFamily,
            letterSpacing = 0.12.em,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun MetroToast(message: String, modifier: Modifier) {
    Box(
        modifier = modifier
            .padding(bottom = 20.dp, start = 20.dp, end = 20.dp)
            .background(LcdMetroColors.Tile)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        MetroText(
            text = message,
            color = LcdMetroColors.OnTile,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = MetroFontFamily,
            letterSpacing = 0.06.em
        )
    }
}

@Composable
private fun MetroLabel(
    text: String,
    size: androidx.compose.ui.unit.TextUnit,
    color: Color = LcdMetroColors.Ink,
    letterSpacing: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified
) {
    MetroText(
        text = text,
        color = color,
        fontSize = size,
        fontWeight = FontWeight.Bold,
        fontFamily = MetroFontFamily,
        letterSpacing = letterSpacing,
        maxLines = 1
    )
}


/** Tile feedback from the design: a 60 ms colour change and a 0.99 press scale. */
@Composable
private fun Modifier.metroPress(
    base: Color,
    pressed: Color,
    onClick: () -> Unit
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val color by animateColorAsState(
        targetValue = if (isPressed) pressed else base,
        animationSpec = tween(60),
        label = "metro_press_colour"
    )
    return this
        .graphicsLayer {
            val scale = if (isPressed) 0.99f else 1f
            scaleX = scale
            scaleY = scale
        }
        .background(color)
        .clickable(interactionSource = interaction, indication = null, onClick = onClick)
}

@Composable
private fun MetroSearchField(searchState: TextFieldState) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(end = 8.dp)
            .background(LcdMetroColors.Tile),
        contentAlignment = Alignment.CenterStart
    ) {
        if (searchState.text.isEmpty()) {
            MetroText(
                text = stringResource(R.string.search_apps),
                color = LcdMetroColors.Placeholder,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = MetroFontFamily,
                letterSpacing = 0.08.em,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
        BasicTextField(
            state = searchState,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            textStyle = TextStyle(
                color = LcdMetroColors.OnTile,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = MetroFontFamily,
                letterSpacing = 0.08.em
            )
        )
    }
}
