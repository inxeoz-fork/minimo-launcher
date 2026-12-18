package com.minimo.launcher.ui.home.metro

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minimo.launcher.ui.entities.AppInfo
import com.minimo.launcher.ui.home.HomeViewModel
import com.minimo.launcher.ui.home.components.AppLaunchConfirmationDialog
import com.minimo.launcher.ui.home.components.LaunchDelayDialog
import com.minimo.launcher.ui.home.components.WhatsNewDialog
import com.minimo.launcher.ui.theme.InterFontFamily
import com.minimo.launcher.ui.theme.LcdMetroColors
import com.minimo.launcher.utils.Constants
import com.minimo.launcher.utils.HomeTimeFormat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime

private enum class MetroScreen { Home, All, Settings }

private data class GatePuzzle(val n1: Int, val n2: Int) {
    val answer: Int get() = n1 + n2
}

private sealed interface AllAppsEntry {
    data class Header(val letter: String) : AllAppsEntry
    data class App(val app: AppInfo) : AllAppsEntry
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
 * arithmetic gate in front of puzzle apps. It uses the same [HomeViewModel] as the classic
 * launcher, so app data, favourites, and launching stay identical.
 */
@Composable
fun MetroLauncherScreen(
    viewModel: HomeViewModel,
    statusBarVisible: Boolean,
    onSettingsClick: () -> Unit,
    onSupporterClick: () -> Unit,
    onTogglePuzzleApp: (AppInfo, Set<String>?) -> Unit,
    onToggleHomeApp: (AppInfo) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var screen by rememberSaveable { mutableStateOf(MetroScreen.Home) }
    var toast by remember { mutableStateOf<String?>(null) }

    var gateApp by remember { mutableStateOf<AppInfo?>(null) }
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

    fun launch(app: AppInfo) {
        toast = "Opening ${app.name}..."
        viewModel.onAppLaunchRequest(app)
    }

    fun submitGate() {
        if (gateInput.length != 4) {
            gateMessage = "ENTER FOUR DIGITS"
            return
        }
        if (gateInput.toInt() != gatePuzzle.answer) {
            gateInput = ""
            gateMessage = "TRY AGAIN"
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

    fun openApp(app: AppInfo) {
        val puzzleApps = state.metroPuzzleApps ?: state.allApps.map { it.id }.toSet()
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

    val homeApps = remember(state.favouriteApps) {
        state.favouriteApps.filter { it.folderId == null }
    }
    val allApps = remember(state.allApps) {
        state.allApps.filter { it.packageName != Constants.MINIMO_SETTINGS_PACKAGE }
            .sortedBy { it.name.lowercase() }
    }
    val puzzleApps = remember(state.metroPuzzleApps, state.allApps) {
        state.metroPuzzleApps ?: state.allApps.map { it.id }.toSet()
    }

    val topInsets = if (statusBarVisible) WindowInsets.statusBars else WindowInsets(0)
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
                    onAllAppsClick = { screen = MetroScreen.All },
                    onSettingsClick = onSettingsClick
                )

                MetroScreen.All -> MetroAllAppsScreen(
                    apps = state.filteredAllApps,
                    searchState = viewModel.searchState,
                    onAppClick = { openApp(it) },
                    onSettingsClick = { screen = MetroScreen.Settings }
                )

                MetroScreen.Settings -> MetroSettingsScreen(
                    apps = allApps,
                    puzzleApps = puzzleApps,
                    onTogglePuzzle = { onTogglePuzzleApp(it, state.metroPuzzleApps) },
                    onToggleHome = onToggleHomeApp,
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

        state.launchDelayDialog?.let { app ->
            LaunchDelayDialog(
                app = app,
                onSave = viewModel::onUpdateLaunchDelay,
                onDismiss = viewModel::onDismissLaunchDelayDialog
            )
        }

        state.launchConfirmDialog?.let { pending ->
            AppLaunchConfirmationDialog(
                app = pending.app,
                deadlineElapsedRealtimeMillis = pending.deadlineElapsedRealtimeMillis,
                onLaunch = viewModel::onConfirmAppLaunch,
                onDismiss = viewModel::onDismissAppLaunch
            )
        }

        state.whatsNewDescription?.let { description ->
            WhatsNewDialog(
                description = description,
                onSupporterClick = {
                    viewModel.onDismissWhatsNew()
                    onSupporterClick()
                },
                onDismiss = viewModel::onDismissWhatsNew
            )
        }

    }
}

@Composable
private fun rememberCurrentMetroTime(): LocalDateTime {
    var time by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            time = LocalDateTime.now()
            delay(30_000L)
        }
    }
    return time
}

@Composable
private fun MetroHomeScreen(
    homeApps: List<AppInfo>,
    onAppClick: (AppInfo) -> Unit,
    onAllAppsClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { HomeTimeFormat.TwentyFourHour.createFormatter(locale) }
    val now = rememberCurrentMetroTime()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp)
                .clickable(onClick = onSettingsClick),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = formatter.format(now),
                color = LcdMetroColors.Ink,
                fontSize = 60.sp,
                lineHeight = 60.sp,
                fontWeight = FontWeight.W600,
                fontFamily = InterFontFamily,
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
                Text(
                    text = "NO APPS ON HOME",
                    color = LcdMetroColors.Muted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = InterFontFamily,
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
            text = "ALL APPS \u2192",
            height = 58.dp,
            fontSize = 15.sp,
            onClick = onAllAppsClick
        )
    }
}

@Composable
private fun MetroHomeTile(app: AppInfo, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .background(LcdMetroColors.Tile)
            .clickable(onClick = onClick)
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
    apps: List<AppInfo>,
    searchState: androidx.compose.foundation.text.input.TextFieldState,
    onAppClick: (AppInfo) -> Unit,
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(end = 8.dp)
                .background(LcdMetroColors.Tile),
            contentAlignment = Alignment.CenterStart
        ) {
            if (searchState.text.isEmpty()) {
                Text(
                    text = "SEARCH APPS",
                    color = LcdMetroColors.Placeholder,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = InterFontFamily,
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
                    fontFamily = InterFontFamily,
                    letterSpacing = 0.08.em
                )
            )
        }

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
                                Text(
                                    text = entry.letter,
                                    color = LcdMetroColors.Ink,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = InterFontFamily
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

                        is AllAppsEntry.App -> Text(
                            text = entry.app.name.uppercase(),
                            color = LcdMetroColors.Ink,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.W600,
                            fontFamily = InterFontFamily,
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
                    Text(
                        text = letter.toString(),
                        color = if (index != null) LcdMetroColors.Ink else LcdMetroColors.Rule,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = InterFontFamily,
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
    apps: List<AppInfo>,
    puzzleApps: Set<String>,
    onTogglePuzzle: (AppInfo) -> Unit,
    onToggleHome: (AppInfo) -> Unit,
    onDone: () -> Unit
) {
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
            MetroLabel(text = "LAUNCHER SETTINGS", size = 15.sp)
            Box(
                modifier = Modifier
                    .background(LcdMetroColors.Tile)
                    .clickable(onClick = onDone)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                MetroLabel(text = "DONE", size = 12.sp, color = LcdMetroColors.OnTile)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "APP",
                color = LcdMetroColors.Muted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = InterFontFamily,
                letterSpacing = 0.08.em,
                modifier = Modifier.weight(1f)
            )
            SettingHeader(text = "PUZZLE")
            SettingHeader(text = "HOME")
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(end = 8.dp)
        ) {
            items(items = apps, key = { it.id }) { app ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = app.name.uppercase(),
                        color = LcdMetroColors.Ink,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = InterFontFamily,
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
                        on = app.isFavourite,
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
    Text(
        text = text,
        color = LcdMetroColors.Muted,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = InterFontFamily,
        letterSpacing = 0.08.em,
        textAlign = TextAlign.Center,
        modifier = Modifier.width(54.dp)
    )
}

@Composable
private fun SettingToggle(on: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(54.dp)
            .height(30.dp)
            .background(if (on) LcdMetroColors.Tile else LcdMetroColors.Rule)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (on) "ON" else "OFF",
            color = if (on) LcdMetroColors.OnTile else LcdMetroColors.Ink,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = InterFontFamily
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
                Text(
                    text = puzzle.n1.toString(),
                    color = LcdMetroColors.Ink,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = InterFontFamily,
                    letterSpacing = 0.1.em
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "+",
                    color = LcdMetroColors.Ink,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = InterFontFamily
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = puzzle.n2.toString(),
                    color = LcdMetroColors.Ink,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = InterFontFamily,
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
                Text(
                    text = input.ifEmpty { "_" },
                    color = LcdMetroColors.OnTile,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = InterFontFamily,
                    letterSpacing = 0.2.em
                )
            }
            Text(
                text = message,
                color = LcdMetroColors.Ink,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = InterFontFamily,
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
            .background(LcdMetroColors.Tile)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = digit,
            color = LcdMetroColors.OnTile,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = InterFontFamily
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
            .background(LcdMetroColors.TileHover)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = LcdMetroColors.OnTile,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            fontFamily = InterFontFamily,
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
        Text(
            text = message,
            color = LcdMetroColors.OnTile,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = InterFontFamily,
            letterSpacing = 0.06.em
        )
    }
}

@Composable
private fun MetroLabel(
    text: String,
    size: androidx.compose.ui.unit.TextUnit,
    color: Color = LcdMetroColors.Ink,
    letterSpacing: androidx.compose.ui.unit.TextUnit = 0.08.em
) {
    Text(
        text = text,
        color = color,
        fontSize = size,
        fontWeight = FontWeight.Bold,
        fontFamily = InterFontFamily,
        letterSpacing = letterSpacing,
        maxLines = 1
    )
}
