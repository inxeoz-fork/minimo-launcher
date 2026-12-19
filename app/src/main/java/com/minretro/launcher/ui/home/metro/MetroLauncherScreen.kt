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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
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

private enum class MetroWidthClass { Compact, Medium, Expanded }
private enum class MetroHeightClass { Compact, Medium, Expanded }

private data class MetroWindow(val width: MetroWidthClass, val height: MetroHeightClass)

/** Window size classes: 600/840 dp wide and 480/900 dp high, read from the Compose window. */
@Composable
private fun rememberMetroWindow(): MetroWindow {
    val size = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    return remember(size, density) {
        val widthDp = with(density) { size.width.toDp() }
        val heightDp = with(density) { size.height.toDp() }
        MetroWindow(
            width = when {
                widthDp < 600.dp -> MetroWidthClass.Compact
                widthDp < 840.dp -> MetroWidthClass.Medium
                else -> MetroWidthClass.Expanded
            },
            height = when {
                heightDp < 480.dp -> MetroHeightClass.Compact
                heightDp < 900.dp -> MetroHeightClass.Medium
                else -> MetroHeightClass.Expanded
            }
        )
    }
}

private fun metroGutter(width: MetroWidthClass): Dp = when (width) {
    MetroWidthClass.Compact -> 16.dp
    MetroWidthClass.Medium -> 24.dp
    MetroWidthClass.Expanded -> 32.dp
}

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
    val window = rememberMetroWindow()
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
                    window = window,
                    onAppClick = { openApp(it) },
                    onAllAppsClick = { screen = MetroScreen.All }
                )

                MetroScreen.All -> MetroAllAppsScreen(
                    apps = state.filteredApps,
                    searchState = viewModel.searchState,
                    window = window,
                    onAppClick = { openApp(it) },
                    onSettingsClick = { screen = MetroScreen.Settings }
                )

                MetroScreen.Settings -> MetroSettingsScreen(
                    apps = allApps,
                    searchState = settingsSearchState,
                    window = window,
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
                    window = window,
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
    window: MetroWindow,
    onAppClick: (MetroAppInfo) -> Unit,
    onAllAppsClick: () -> Unit
) {
    val formatter = CLOCK_FORMATTER
    val now = rememberCurrentMetroTime()
    val shortHeight = window.height == MetroHeightClass.Compact
    val gutter = metroGutter(window.width)
    val clockSize = when {
        shortHeight -> 40.sp
        window.width == MetroWidthClass.Compact -> 60.sp
        window.width == MetroWidthClass.Medium -> 72.sp
        else -> 88.sp
    }
    val tileHeight = if (shortHeight) 56.dp else when (window.width) {
        MetroWidthClass.Compact -> 64.dp
        MetroWidthClass.Medium -> 72.dp
        MetroWidthClass.Expanded -> 80.dp
    }
    val tileFontSize = if (shortHeight) 16.sp else when (window.width) {
        MetroWidthClass.Compact -> 18.sp
        MetroWidthClass.Medium -> 20.sp
        MetroWidthClass.Expanded -> 22.sp
    }
    val tileGap = if (shortHeight) 8.dp else 10.dp
    val tileIndent = if (window.width == MetroWidthClass.Compact) 20.dp else 24.dp
    val tileColumnWidth = when (window.width) {
        MetroWidthClass.Compact -> 560.dp
        MetroWidthClass.Medium -> 640.dp
        MetroWidthClass.Expanded -> 760.dp
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = gutter, vertical = if (shortHeight) 8.dp else 16.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = if (shortHeight) 4.dp else 20.dp),
            contentAlignment = Alignment.Center
        ) {
            MetroText(
                text = formatter.format(now),
                color = LcdMetroColors.Ink,
                fontSize = clockSize,
                lineHeight = clockSize,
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
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(modifier = Modifier.fillMaxWidth().widthIn(max = tileColumnWidth)) {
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
                        MetroHomeTile(
                            app = app,
                            height = tileHeight,
                            fontSize = tileFontSize,
                            indent = tileIndent,
                            onClick = { onAppClick(app) }
                        )
                        Spacer(modifier = Modifier.height(tileGap))
                    }
                }
            }
        }

        MetroNextButton(
            text = stringResource(R.string.all_apps),
            height = if (shortHeight) 48.dp else 58.dp,
            fontSize = if (shortHeight) 14.sp else 15.sp,
            onClick = onAllAppsClick
        )
    }
}

@Composable
private fun MetroHomeTile(
    app: MetroAppInfo,
    height: Dp,
    fontSize: TextUnit,
    indent: Dp,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .metroPress(LcdMetroColors.Tile, LcdMetroColors.TilePressed, onClick)
            .padding(horizontal = indent),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MetroAppIcon(app = app, size = height * 0.5f)
        MetroLabel(
            text = app.name.uppercase(),
            size = fontSize,
            color = LcdMetroColors.OnTile,
            letterSpacing = 0.08.em,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun MetroAllAppsScreen(
    apps: List<MetroAppInfo>,
    searchState: TextFieldState,
    window: MetroWindow,
    onAppClick: (MetroAppInfo) -> Unit,
    onSettingsClick: () -> Unit
) {
    val listState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val shortHeight = window.height == MetroHeightClass.Compact
    val gutter = metroGutter(window.width)
    val appFontSize = if (shortHeight) 16.sp else if (window.width == MetroWidthClass.Compact) 19.sp else 20.sp
    val rowPadding = if (shortHeight) 6.dp else 10.dp
    val iconSize = if (shortHeight) 22.dp else 26.dp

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
            .padding(start = gutter, end = 8.dp, top = if (shortHeight) 8.dp else 12.dp, bottom = 8.dp)
    ) {
        MetroSearchField(
            searchState = searchState,
            height = if (shortHeight) 44.dp else 52.dp,
            fontSize = if (shortHeight) 14.sp else 15.sp
        )

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(top = if (shortHeight) 8.dp else 12.dp)
        ) {
            LazyVerticalGrid(
                state = listState,
                columns = if (window.width == MetroWidthClass.Compact) {
                    GridCells.Fixed(1)
                } else {
                    GridCells.Adaptive(minSize = 220.dp)
                },
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.Top
            ) {
                items(
                    items = grouped.first,
                    key = { entry ->
                        when (entry) {
                            is AllAppsEntry.Header -> "header-${entry.letter}"
                            is AllAppsEntry.App -> entry.app.id
                        }
                    },
                    span = { entry ->
                        if (entry is AllAppsEntry.Header) GridItemSpan(maxLineSpan) else GridItemSpan(1)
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

                        is AllAppsEntry.App -> Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onAppClick(entry.app) }
                                .padding(vertical = rowPadding, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MetroAppIcon(app = entry.app, size = iconSize)
                            MetroText(
                                text = entry.app.name.uppercase(),
                                color = LcdMetroColors.Ink,
                                fontSize = appFontSize,
                                fontWeight = FontWeight.W600,
                                fontFamily = MetroFontFamily,
                                letterSpacing = 0.02.em,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            MetroAlphabetIndex(
                firstIndex = grouped.second,
                window = window,
                onLetter = { scope.launch { listState.scrollToItem(it) } }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        MetroNextButton(
            text = "LAUNCHER SETTINGS",
            height = if (shortHeight) 44.dp else 48.dp,
            fontSize = if (shortHeight) 12.sp else 13.sp,
            onClick = onSettingsClick
        )
    }
}

@Composable
private fun MetroAlphabetIndex(
    firstIndex: Map<String, Int>,
    window: MetroWindow,
    onLetter: (Int) -> Unit
) {
    val compactHeight = window.height == MetroHeightClass.Compact
    val indexWidth = when (window.width) {
        MetroWidthClass.Compact -> 20.dp
        MetroWidthClass.Medium -> 28.dp
        MetroWidthClass.Expanded -> 32.dp
    }
    BoxWithConstraints(
        modifier = Modifier
            .width(if (compactHeight) indexWidth + 16.dp else indexWidth)
            .fillMaxHeight()
            .padding(vertical = 2.dp)
    ) {
        val rows = if (compactHeight) 13 else 26
        val rowHeight = minOf(maxHeight / rows, 20.dp)
        val fontSize = with(LocalDensity.current) {
            maxOf(if (compactHeight) 8.dp else 6.dp, minOf(rowHeight * 0.7f, 10.dp)).toSp()
        }
        if (compactHeight) {
            Row(
                modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                MetroAlphabetColumn(
                    letters = 'A'..'M',
                    firstIndex = firstIndex,
                    rowHeight = rowHeight,
                    fontSize = fontSize,
                    modifier = Modifier.weight(1f),
                    onLetter = onLetter
                )
                MetroAlphabetColumn(
                    letters = 'N'..'Z',
                    firstIndex = firstIndex,
                    rowHeight = rowHeight,
                    fontSize = fontSize,
                    modifier = Modifier.weight(1f),
                    onLetter = onLetter
                )
            }
        } else {
            MetroAlphabetColumn(
                letters = 'A'..'Z',
                firstIndex = firstIndex,
                rowHeight = rowHeight,
                fontSize = fontSize,
                modifier = Modifier.fillMaxWidth(),
                onLetter = onLetter
            )
        }
    }
}

@Composable
private fun MetroAlphabetColumn(
    letters: CharRange,
    firstIndex: Map<String, Int>,
    rowHeight: Dp,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    onLetter: (Int) -> Unit
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        for (letter in letters) {
            val index = firstIndex[letter.toString()]
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowHeight)
                    .then(
                        if (index != null) Modifier.clickable { onLetter(index) } else Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {
                MetroText(
                    text = letter.toString(),
                    color = if (index != null) LcdMetroColors.Ink else LcdMetroColors.Rule,
                    fontSize = fontSize,
                    fontWeight = FontWeight.Bold,
                    fontFamily = MetroFontFamily
                )
            }
        }
    }
}

@Composable
private fun MetroSettingsScreen(
    apps: List<MetroAppInfo>,
    searchState: TextFieldState,
    window: MetroWindow,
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
    val shortHeight = window.height == MetroHeightClass.Compact
    val gutter = metroGutter(window.width)
    val controlWidth = when (window.width) {
        MetroWidthClass.Compact -> 54.dp
        MetroWidthClass.Medium -> 64.dp
        MetroWidthClass.Expanded -> 72.dp
    }
    val controlHeight = if (shortHeight) 36.dp else 44.dp
    val controlFontSize = if (window.width == MetroWidthClass.Compact) 10.sp else 12.sp
    val appFontSize = when (window.width) {
        MetroWidthClass.Compact -> 13.sp
        MetroWidthClass.Medium -> 15.sp
        MetroWidthClass.Expanded -> 16.sp
    }
    val sectionGap = if (shortHeight) 8.dp else 12.dp
    val iconSize = if (shortHeight) 20.dp else 24.dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = gutter, end = 8.dp, top = sectionGap, bottom = 8.dp)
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

        Spacer(modifier = Modifier.height(sectionGap))
        MetroSearchField(
            searchState = searchState,
            height = if (shortHeight) 44.dp else 52.dp,
            fontSize = if (shortHeight) 14.sp else 15.sp
        )
        Spacer(modifier = Modifier.height(sectionGap))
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
            SettingHeader(
                text = stringResource(R.string.puzzle_column),
                width = controlWidth,
                fontSize = controlFontSize
            )
            SettingHeader(
                text = stringResource(R.string.home_column),
                width = controlWidth,
                fontSize = controlFontSize
            )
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
                        .padding(vertical = if (shortHeight) 6.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetroAppIcon(app = app, size = iconSize)
                    MetroText(
                        text = app.name.uppercase(),
                        color = LcdMetroColors.Ink,
                        fontSize = appFontSize,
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
                        width = controlWidth,
                        height = controlHeight,
                        fontSize = controlFontSize,
                        onClick = { onTogglePuzzle(app) }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    SettingToggle(
                        on = app.id in homeApps,
                        width = controlWidth,
                        height = controlHeight,
                        fontSize = controlFontSize,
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
private fun SettingHeader(text: String, width: Dp, fontSize: TextUnit) {
    MetroText(
        text = text,
        color = LcdMetroColors.Muted,
        fontSize = fontSize,
        fontWeight = FontWeight.Bold,
        fontFamily = MetroFontFamily,
        letterSpacing = 0.08.em,
        textAlign = TextAlign.Center,
        modifier = Modifier.width(width)
    )
}

@Composable
private fun SettingToggle(
    on: Boolean,
    width: Dp,
    height: Dp,
    fontSize: TextUnit,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .background(if (on) LcdMetroColors.Tile else LcdMetroColors.Rule)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        MetroText(
            text = stringResource(if (on) R.string.toggle_on else R.string.toggle_off),
            color = if (on) LcdMetroColors.OnTile else LcdMetroColors.Ink,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            fontFamily = MetroFontFamily
        )
    }
}

@Composable
private fun MetroGate(
    appName: String,
    window: MetroWindow,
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
    val shortHeight = window.height == MetroHeightClass.Compact
    val gutter = metroGutter(window.width)
    val maxContentWidth = when (window.width) {
        MetroWidthClass.Compact -> 242.dp
        MetroWidthClass.Medium -> 320.dp
        MetroWidthClass.Expanded -> 420.dp
    }
    val spacing = if (shortHeight) 4.dp else 12.dp
    val numberSize = if (shortHeight) 22.sp else 32.sp
    val plusSize = if (shortHeight) 18.sp else 26.sp
    val inputSize = if (shortHeight) 20.sp else 28.sp
    val inputHeight = if (shortHeight) 38.dp else 50.dp
    val keyHeight = if (shortHeight) 34.dp else 46.dp
    val keyFontSize = if (shortHeight) 16.sp else 20.sp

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
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = maxContentWidth)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = gutter, vertical = if (shortHeight) 6.dp else 16.dp)
        ) {
            MetroLabel(
                text = appName.uppercase(),
                size = if (shortHeight) 13.sp else 17.sp,
                letterSpacing = 0.14.em
            )
            Spacer(modifier = Modifier.height(spacing))

            Row(verticalAlignment = Alignment.Bottom) {
                MetroText(
                    text = puzzle.n1.toString(),
                    color = LcdMetroColors.Ink,
                    fontSize = numberSize,
                    fontWeight = FontWeight.Bold,
                    fontFamily = MetroFontFamily,
                    letterSpacing = 0.1.em
                )
                Spacer(modifier = Modifier.width(spacing))
                MetroText(
                    text = "+",
                    color = LcdMetroColors.Ink,
                    fontSize = plusSize,
                    fontWeight = FontWeight.Bold,
                    fontFamily = MetroFontFamily
                )
                Spacer(modifier = Modifier.width(spacing))
                MetroText(
                    text = puzzle.n2.toString(),
                    color = LcdMetroColors.Ink,
                    fontSize = numberSize,
                    fontWeight = FontWeight.Bold,
                    fontFamily = MetroFontFamily,
                    letterSpacing = 0.1.em
                )
            }

            Spacer(modifier = Modifier.height(spacing))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(LcdMetroColors.Ink)
            )
            Spacer(modifier = Modifier.height(spacing))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(inputHeight)
                    .background(LcdMetroColors.Tile),
                contentAlignment = Alignment.Center
            ) {
                MetroText(
                    text = input.ifEmpty { "_" },
                    color = LcdMetroColors.OnTile,
                    fontSize = inputSize,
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

            Spacer(modifier = Modifier.height(spacing))
            Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
                for (row in listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing)
                    ) {
                        row.forEach { digit ->
                            GateKey(
                                label = digit,
                                height = keyHeight,
                                fontSize = keyFontSize,
                                modifier = Modifier.weight(1f),
                                onClick = { onDigit(digit) }
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing)
                ) {
                    Spacer(modifier = Modifier.weight(1f))
                    GateKey(
                        label = "0",
                        height = keyHeight,
                        fontSize = keyFontSize,
                        modifier = Modifier.weight(1f),
                        onClick = { onDigit("0") }
                    )
                    GateKey(
                        label = "X",
                        height = keyHeight,
                        fontSize = keyFontSize,
                        modifier = Modifier.weight(1f),
                        onClick = onDelete
                    )
                }
            }
        }
    }
}

@Composable
private fun GateKey(
    label: String,
    height: Dp,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(height)
            .metroPress(LcdMetroColors.Tile, LcdMetroColors.TilePressed, onClick),
        contentAlignment = Alignment.Center
    ) {
        MetroText(
            text = label,
            color = LcdMetroColors.OnTile,
            fontSize = fontSize,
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
    letterSpacing: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    modifier: Modifier = Modifier
) {
    MetroText(
        text = text,
        modifier = modifier,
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
private fun MetroSearchField(searchState: TextFieldState, height: Dp, fontSize: TextUnit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .padding(end = 8.dp)
            .background(LcdMetroColors.Tile),
        contentAlignment = Alignment.CenterStart
    ) {
        if (searchState.text.isEmpty()) {
            MetroText(
                text = stringResource(R.string.search_apps),
                color = LcdMetroColors.Placeholder,
                fontSize = fontSize,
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
                fontSize = fontSize,
                fontWeight = FontWeight.SemiBold,
                fontFamily = MetroFontFamily,
                letterSpacing = 0.08.em
            )
        )
    }
}
