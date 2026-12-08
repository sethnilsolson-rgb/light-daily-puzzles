package com.setholson.dailypuzzles.ui

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import com.setholson.dailypuzzles.data.FermiScoring
import com.setholson.dailypuzzles.data.PuzzleRepository
import com.setholson.dailypuzzles.model.TodayDashboardState
import com.thelightphone.sdk.InitialScreen
import com.thelightphone.sdk.LightScreen
import com.thelightphone.sdk.LightViewModel
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.SimpleLightScreen
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightTheme
import com.thelightphone.sdk.ui.LightThemeController
import com.thelightphone.sdk.ui.LightThemeTokens
import com.thelightphone.sdk.ui.LightTopBarCenter
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

class HomeViewModel(
    private val repository: PuzzleRepository,
) : LightViewModel<Unit>() {

    private val _state = MutableStateFlow(TodayDashboardState())
    val state: StateFlow<TodayDashboardState> = _state.asStateFlow()

    private var appliedThemeOnce = false

    override fun onScreenShow(screen: SimpleLightScreen<Unit>) {
        super.onScreenShow(screen)
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            if (_state.value.chessPuzzle == null) {
                _state.value = _state.value.copy(isLoading = true)
            }
            val loaded = repository.loadTodayDashboard()
            if (!appliedThemeOnce) {
                appliedThemeOnce = true
                if (loaded.settings.darkMode) {
                    LightThemeController.setDarkTheme()
                } else {
                    LightThemeController.setLightTheme()
                }
            }
            _state.value = loaded
        }
    }

    fun buildCombinedShareText(): String = repository.buildCombinedShareText(_state.value)
}

@InitialScreen
class HomeScreen(
    private val sealedActivity: SealedLightActivity,
) : LightScreen<Unit, HomeViewModel>(sealedActivity) {

    private val repository by lazy { PuzzleRepository.getInstance(lightContext) }
    private val isForegroundFlow = MutableStateFlow(true)
    private val wheelBridge = WheelHardwareBridge()

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (wheelBridge.onKeyDown(keyCode, event)) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyMultiple(keyCode: Int, repeatCount: Int, event: KeyEvent): Boolean {
        if (wheelBridge.onKeyMultiple(keyCode, repeatCount)) return true
        return super.onKeyMultiple(keyCode, repeatCount, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (wheelBridge.onKeyUp(keyCode)) return true
        return super.onKeyUp(keyCode, event)
    }

    override val viewModelClass: Class<HomeViewModel>
        get() = HomeViewModel::class.java

    override fun createViewModel(): HomeViewModel = HomeViewModel(repository)

    override fun willShow() {
        super.willShow()
        isForegroundFlow.value = true
    }

    override fun willHide() {
        isForegroundFlow.value = false
        super.willHide()
    }

    override fun onAppPause() {
        isForegroundFlow.value = false
        super.onAppPause()
    }

    @Composable
    override fun Content() {
        val themeColors by LightThemeController.colors.collectAsState()
        val state by viewModel.state.collectAsState()
        val isForeground by isForegroundFlow.collectAsState()

        var wheelModeActive by remember { mutableStateOf(false) }
        var wheelIndex by remember { mutableIntStateOf(0) }

        LaunchedEffect(wheelModeActive) {
            wheelBridge.captureTurns = wheelModeActive
        }

        val wheelItems = remember(state) {
            buildList {
                if (state.lockStatus.isLocked) {
                    add(WheelDialItem("settings", "Lockout Settings", state.lockStatus.reason, "→"))
                } else {
                    val wDone = state.wordleProgress?.completed == true
                    val fDone = state.fermiProgress?.completed == true
                    val cDone = state.chessProgress?.completed == true
                    val cwDone = state.crosswordProgress?.completed == true
                    add(WheelDialItem("wordle", "Daily Word", if (wDone) "Completed today" else "5-letter daily word", if (wDone) "Done" else "→"))
                    add(WheelDialItem("fermi", "Daily Fermi", if (fDone) "Completed today" else "Order-of-magnitude estimation", if (fDone) "Done" else "→"))
                    add(WheelDialItem("chess", "Daily Chess", state.chessPuzzle?.title ?: "Tactical puzzle", if (cDone) "Done" else "→"))
                    add(WheelDialItem("crossword", "Daily Crossword", if (cwDone) "Completed today" else "9×9 offline crossword", if (cwDone) "Done" else "→"))
                    if (state.completedCount > 0) {
                        add(WheelDialItem("share", "Share Card", "${state.completedCount} / 4 puzzles completed", "→"))
                    }
                    add(WheelDialItem("settings", "Settings & Lockout", "Theme & puzzle schedule", "→"))
                }
            }
        }

        fun activateWheelItem(item: WheelDialItem) {
            wheelModeActive = false
            when (item.id) {
                "wordle" -> navigateTo(screenFactory = { act -> WordleScreen(act) })
                "fermi" -> navigateTo(screenFactory = { act -> FermiScreen(act) })
                "chess" -> navigateTo(screenFactory = { act -> ChessScreen(act) })
                "crossword" -> navigateTo(screenFactory = { act -> CrosswordScreen(act) })
                "share" -> navigateTo(screenFactory = { act -> ShareCardScreen(act, ShareScope.ALL) })
                "settings" -> navigateTo(screenFactory = { act -> SettingsScreen(act) })
            }
        }

        WheelGestureEffect(
            bridge = wheelBridge,
            onTurnUp = {
                if (wheelModeActive && wheelItems.isNotEmpty()) {
                    wheelIndex = (wheelIndex - 1).coerceAtLeast(0)
                }
            },
            onTurnDown = {
                if (wheelModeActive && wheelItems.isNotEmpty()) {
                    wheelIndex = (wheelIndex + 1).coerceAtMost(wheelItems.lastIndex)
                }
            },
            onSingleClick = {
                if (wheelModeActive && wheelItems.isNotEmpty()) {
                    activateWheelItem(wheelItems[wheelIndex.coerceIn(0, wheelItems.lastIndex)])
                }
            },
            onDoubleClick = {
                if (wheelModeActive) wheelModeActive = false
            },
            onTripleClick = {
                if (wheelModeActive) {
                    wheelModeActive = false
                } else {
                    wheelIndex = 0
                    wheelModeActive = true
                }
            },
        )

        LightTheme(colors = themeColors) {
            val content = LightThemeTokens.colors.content
            val bg = LightThemeTokens.colors.background
            val dividerColor = content.copy(alpha = 0.16f)
            val sidePad = 1.5f.gridUnitsAsDp()

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bg),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    BatteryTopBar(
                        isForeground = isForeground,
                        leftButton = null,
                        center = LightTopBarCenter.Text("Daily Puzzles"),
                        rightButton = LightBarButton.LightIcon(
                            icon = LightIcons.SETTINGS,
                            onClick = {
                                navigateTo(screenFactory = { act -> SettingsScreen(act) })
                            },
                        ),
                        modifier = Modifier.padding(bottom = 2.dp),
                    )

                    // Single-screen, zero-scroll clean-line Home
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = sidePad),
                    ) {
                        // Quiet single-line date & progress header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LightText(
                                text = state.todayPretty.ifBlank { "Today" },
                                variant = LightTextVariant.Superfine,
                                lighten = true,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            LightText(
                                text = "${state.completedCount} / 4 done",
                                variant = LightTextVariant.Superfine,
                                lighten = true,
                                maxLines = 1,
                            )
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = dividerColor)

                        if (state.isLoading) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                LightText(
                                    text = "Preparing today\u2019s puzzles\u2026",
                                    variant = LightTextVariant.Paragraph,
                                    lighten = true,
                                )
                            }
                        } else if (state.lockStatus.isLocked) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                verticalArrangement = Arrangement.Center,
                            ) {
                                LightText(
                                    text = "Puzzles Locked",
                                    variant = LightTextVariant.Subheading,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                LightText(
                                    text = state.lockStatus.reason,
                                    variant = LightTextVariant.Detail,
                                    lighten = true,
                                )
                                Spacer(modifier = Modifier.height(20.dp))
                                HorizontalDivider(thickness = 0.5.dp, color = dividerColor)
                                PuzzleHomeRow(
                                    title = "Lockout Settings",
                                    subtitle = null,
                                    trailing = "\u2192",
                                    completed = false,
                                    onClick = {
                                        navigateTo(screenFactory = { act -> SettingsScreen(act) })
                                    },
                                    modifier = Modifier.height(56.dp),
                                )
                                HorizontalDivider(thickness = 0.5.dp, color = dividerColor)
                            }
                        } else {
                            // 1. Daily Word
                            val wp = state.wordlePuzzle
                            val wProg = state.wordleProgress
                            val wordleDone = wProg?.completed == true
                            val wordSubtitle = when {
                                wp == null -> "Loading\u2026"
                                wordleDone && wProg.won -> "Solved in ${wProg.guesses.size}/6"
                                wordleDone -> "Finished (X/6)"
                                (wProg?.guesses?.size ?: 0) > 0 -> "${wProg!!.guesses.size}/6 guesses"
                                else -> "5-letter daily word"
                            }
                            PuzzleHomeRow(
                                title = "Daily Word",
                                subtitle = wordSubtitle,
                                trailing = if (wordleDone) "Done" else "\u2192",
                                completed = wordleDone,
                                onClick = {
                                    navigateTo(screenFactory = { act -> WordleScreen(act) })
                                },
                                modifier = Modifier.weight(1f),
                            )
                            HorizontalDivider(thickness = 0.5.dp, color = dividerColor)

                            // 2. Daily Fermi
                            val fp = state.fermiPuzzle
                            val fProg = state.fermiProgress
                            val fermiDone = fProg?.completed == true
                            val fermiSubtitle = when {
                                fp == null -> "Loading\u2026"
                                fermiDone && fProg.records.isNotEmpty() -> {
                                    val avg = FermiScoring.formatMultiple(FermiScoring.geometricMean(fProg.records))
                                    "$avg average"
                                }
                                (fProg?.records?.size ?: 0) > 0 -> {
                                    "${fProg!!.records.size} / ${fp.questions.size} answered"
                                }
                                else -> "${fp.questions.size} estimation questions"
                            }
                            PuzzleHomeRow(
                                title = "Daily Fermi",
                                subtitle = fermiSubtitle,
                                trailing = if (fermiDone) "Done" else "\u2192",
                                completed = fermiDone,
                                onClick = {
                                    navigateTo(screenFactory = { act -> FermiScreen(act) })
                                },
                                modifier = Modifier.weight(1f),
                            )
                            HorizontalDivider(thickness = 0.5.dp, color = dividerColor)

                            // 3. Daily Chess
                            val cp = state.chessPuzzle
                            val cProg = state.chessProgress
                            val chessDone = cProg?.completed == true
                            val chessSubtitle = when {
                                cp == null -> "Loading\u2026"
                                chessDone && cProg.mistakes == 0 && cProg.hintsUsed == 0 -> "${cp.title} \u00B7 \u2605"
                                chessDone -> cp.title
                                (cProg?.currentMoveIndex ?: 0) > 0 -> "${cp.title} \u00B7 In progress"
                                else -> cp.title
                            }
                            PuzzleHomeRow(
                                title = "Daily Chess",
                                subtitle = chessSubtitle,
                                trailing = if (chessDone) "Done" else "\u2192",
                                completed = chessDone,
                                onClick = {
                                    navigateTo(screenFactory = { act -> ChessScreen(act) })
                                },
                                modifier = Modifier.weight(1f),
                            )
                            HorizontalDivider(thickness = 0.5.dp, color = dividerColor)

                            // 4. Daily Crossword
                            val cw = state.crosswordPuzzle
                            val cwProg = state.crosswordProgress
                            val cwDone = cwProg?.completed == true
                            val totalCells = cw?.grid?.sumOf { row -> row.count { it != '#' } } ?: 1
                            val filledCells = cwProg?.entries?.count { it.value.isNotBlank() } ?: 0
                            val cwSubtitle = when {
                                cw == null -> "Loading\u2026"
                                cwDone -> {
                                    val mins = cwProg.elapsedSeconds / 60
                                    val secs = cwProg.elapsedSeconds % 60
                                    String.format(Locale.US, "Solved in %d:%02d", mins, secs)
                                }
                                filledCells > 0 -> "$filledCells / $totalCells letters"
                                else -> "9\u00D79 Medium"
                            }
                            PuzzleHomeRow(
                                title = "Daily Crossword",
                                subtitle = cwSubtitle,
                                trailing = if (cwDone) "Done" else "\u2192",
                                completed = cwDone,
                                onClick = {
                                    navigateTo(screenFactory = { act -> CrosswordScreen(act) })
                                },
                                modifier = Modifier.weight(1f),
                            )
                            HorizontalDivider(thickness = 0.5.dp, color = dividerColor)

                            // 5. Share Card (steady bottom row)
                            val canShare = state.completedCount > 0
                            PuzzleHomeRow(
                                title = "Share Card",
                                subtitle = if (state.allCompleted) "All 4 done today" else null,
                                trailing = if (canShare) "${state.completedCount} / 4 \u2192" else "None yet",
                                completed = false,
                                muted = !canShare,
                                onClick = {
                                    if (canShare) {
                                        navigateTo(screenFactory = { act ->
                                            ShareCardScreen(act, ShareScope.ALL)
                                        })
                                    }
                                },
                                modifier = Modifier.weight(0.9f),
                            )

                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    }
                }

                if (wheelModeActive) {
                    WheelModeScaffold(
                        title = "Daily Puzzles",
                        stepHint = "${state.todayPretty.ifBlank { "TODAY" }.uppercase()} · ${state.completedCount}/4 DONE",
                        items = wheelItems,
                        selectedIndex = wheelIndex,
                        onSelectIndex = { wheelIndex = it },
                        onActivate = { activateWheelItem(it) },
                        onBack = { wheelModeActive = false },
                        onExit = { wheelModeActive = false },
                    )
                }
            }
        }
    }
}

@Composable
private fun PuzzleHomeRow(
    title: String,
    subtitle: String?,
    trailing: String?,
    completed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    muted: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .lightClickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            LightText(
                text = title,
                variant = LightTextVariant.Paragraph,
                lighten = muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                LightText(
                    text = subtitle,
                    variant = LightTextVariant.Superfine,
                    lighten = true,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
        }
        if (!trailing.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(10.dp))
            LightText(
                text = trailing,
                variant = LightTextVariant.Superfine,
                lighten = !completed,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
