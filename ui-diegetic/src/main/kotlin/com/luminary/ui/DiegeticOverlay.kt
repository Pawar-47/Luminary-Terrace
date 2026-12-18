package com.luminary.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.matchParentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luminary.core.model.Biome
import com.luminary.core.model.LevelSpec
import com.luminary.core.sim.GameActionKind
import com.luminary.core.sim.GameSession
import com.luminary.core.sim.GameState
import com.luminary.levels.LevelCatalog
import com.luminary.ui.theme.LuminaryColors
import com.luminary.ui.theme.LuminaryType
import java.time.LocalDate

enum class SoundCue {
    UI_TAP, ROTATE, SLIDE, HARMONIC, SOLVED, UNDO, RESET
}

enum class HapticCue {
    TAP, DETENT, THUD, CHIME, SOLVED
}

data class SoundSettings(
    val musicVolume: Float = 0.7f,
    val sfxVolume: Float = 0.8f,
    val musicMuted: Boolean = false,
    val sfxMuted: Boolean = false
)

private sealed interface Screen {
    data object Title : Screen
    data object Chapters : Screen
    data object Settings : Screen
    data object Game : Screen
}

@Composable
fun LuminaryApp(
    session: GameSession,
    surface: @Composable (GameState) -> Unit,
    onSound: (SoundCue) -> Unit,
    onHaptic: (HapticCue, Float) -> Unit,
    onAudioSettingsChanged: (SoundSettings) -> Unit = {}
) {
    val state by session.state.collectAsState()
    val levelsByBiome = remember { LevelCatalog.allLevels.groupBy { it.biome } }

    var screen by remember { mutableStateOf<Screen>(Screen.Title) }
    var gameBack by remember { mutableStateOf<Screen>(Screen.Title) }
    var previousSolved by remember { mutableStateOf(false) }
    var audioSettings by remember { mutableStateOf(SoundSettings()) }

    val tapFeedback: () -> Unit = {
        onSound(SoundCue.UI_TAP)
        onHaptic(HapticCue.TAP, 0.35f)
    }

    LaunchedEffect(state.revision) {
        val wasSolved = previousSolved
        previousSolved = state.solved

        when (state.lastAction) {
            GameActionKind.LOAD_LEVEL, GameActionKind.NONE -> Unit
            GameActionKind.ROTATE -> {
                onSound(SoundCue.ROTATE)
                onHaptic(HapticCue.DETENT, state.lastMoveMass.coerceAtLeast(0.35f))
            }

            GameActionKind.SLIDE -> {
                onSound(SoundCue.SLIDE)
                onHaptic(HapticCue.THUD, state.lastMoveMass.coerceAtLeast(0.4f))
            }

            GameActionKind.UNDO -> {
                onSound(SoundCue.UNDO)
                onHaptic(HapticCue.TAP, 0.45f)
            }

            GameActionKind.REDO -> {
                onSound(SoundCue.ROTATE)
                onHaptic(HapticCue.DETENT, 0.55f)
            }

            GameActionKind.RESET -> {
                onSound(SoundCue.RESET)
                onHaptic(HapticCue.TAP, 0.6f)
            }

            GameActionKind.TOGGLE_ZEN, GameActionKind.TOGGLE_PRECISION -> {
                onSound(SoundCue.UI_TAP)
                onHaptic(HapticCue.TAP, 0.4f)
            }
        }

        if (state.newlyAwakened > 0 && !state.solved) {
            onSound(SoundCue.HARMONIC)
            onHaptic(HapticCue.CHIME, 0.85f)
        }
        if (state.solved && !wasSolved) {
            onSound(SoundCue.SOLVED)
            onHaptic(HapticCue.SOLVED, 1f)
        }
    }

    Box(Modifier.fillMaxSize()) {
        surface(state)

        when (screen) {
            Screen.Title -> TitleScreen(
                onPlay = {
                    session.loadLevel(LevelCatalog.allLevels.first())
                    gameBack = Screen.Title
                    screen = Screen.Game
                },
                onChapters = { screen = Screen.Chapters },
                onDaily = {
                    val epochDay = LocalDate.now().toEpochDay()
                    session.loadLevel(LevelCatalog.daily(epochDay))
                    gameBack = Screen.Title
                    screen = Screen.Game
                },
                onSound = { screen = Screen.Settings },
                tap = tapFeedback
            )

            Screen.Chapters -> ChaptersScreen(
                levelsByBiome = levelsByBiome,
                onBack = { screen = Screen.Title },
                onLevel = { level ->
                    session.loadLevel(level)
                    gameBack = Screen.Chapters
                    screen = Screen.Game
                },
                tap = tapFeedback
            )

            Screen.Settings -> SettingsScreen(
                settings = audioSettings,
                onSettingsChanged = { updated ->
                    audioSettings = updated
                    onAudioSettingsChanged(updated)
                },
                onBack = { screen = Screen.Title },
                tap = tapFeedback
            )

            Screen.Game -> GameScreen(
                state = state,
                level = session.currentLevel,
                session = session,
                onBack = { screen = gameBack },
                onNext = {
                    val index = LevelCatalog.allLevels.indexOfFirst { it.id == state.levelId }
                    if (index in 0 until LevelCatalog.allLevels.lastIndex) {
                        session.loadLevel(LevelCatalog.allLevels[index + 1])
                    } else {
                        screen = Screen.Chapters
                    }
                },
                onChapters = { screen = Screen.Chapters },
                tap = tapFeedback
            )
        }
    }
}

@Composable
private fun TitleScreen(
    onPlay: () -> Unit,
    onChapters: () -> Unit,
    onDaily: () -> Unit,
    onSound: () -> Unit,
    tap: () -> Unit
) {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.50f to Color(0x330A0705L),
                    1f to Color(0xE60A0705L)
                )
            )
    ) {
        val buttonWidth = (maxWidth * 0.62f).coerceIn(190.dp, 300.dp)
        val titleSize = if (maxWidth < 370.dp) 21.sp else 26.sp

        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Column(Modifier.weight(1f)) {
                    BasicText(
                        text = "LUMINARY TERRACE",
                        style = LuminaryType.display.copy(fontSize = titleSize),
                        maxLines = 2
                    )
                    Spacer(Modifier.height(4.dp))
                    BasicText(
                        text = "TACTILE SHADOW & LANTERN ROUTING",
                        style = LuminaryType.caption,
                        maxLines = 2
                    )
                }
                Spacer(Modifier.width(12.dp))
                PlaqueButton(
                    text = "SOUND",
                    small = true,
                    description = "Sound settings",
                    onClick = {
                        tap()
                        onSound()
                    }
                )
            }

            Column(
                Modifier
                    .width(buttonWidth)
                    .align(Alignment.CenterHorizontally),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                BasicText(
                    text = "ROUTE LIGHT · CARRY WATER · WAKE THE SHRINES",
                    style = LuminaryType.caption.copy(textAlign = TextAlign.Center),
                    maxLines = 2
                )
                PlaqueButton(
                    text = "PLAY",
                    modifier = Modifier.fillMaxWidth(),
                    accent = true,
                    onClick = {
                        tap()
                        onPlay()
                    }
                )
                PlaqueButton(
                    text = "CHAPTERS",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        tap()
                        onChapters()
                    }
                )
                PlaqueButton(
                    text = "DAILY",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        tap()
                        onDaily()
                    }
                )
            }

            BasicText(
                text = "100% OFFLINE · NO ADS · NO TRACKERS",
                style = LuminaryType.caption,
                modifier = Modifier.align(Alignment.CenterHorizontally),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ChaptersScreen(
    levelsByBiome: Map<Biome, List<LevelSpec>>,
    onBack: () -> Unit,
    onLevel: (LevelSpec) -> Unit,
    tap: () -> Unit
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(LuminaryColors.Scrim)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PlaqueButton(
                    text = "BACK",
                    small = true,
                    onClick = {
                        tap()
                        onBack()
                    }
                )
                Spacer(Modifier.width(14.dp))
                Column {
                    BasicText("CHAPTERS", style = LuminaryType.heading)
                    Spacer(Modifier.height(2.dp))
                    BasicText("FOUR COURTYARDS · THIRTY-SIX ROUTES", style = LuminaryType.caption)
                }
            }

            Spacer(Modifier.height(16.dp))
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Biome.entries.forEach { biome ->
                    val levels = levelsByBiome[biome].orEmpty()
                    if (levels.isNotEmpty()) {
                        ChapterRow(
                            biome = biome,
                            levels = levels,
                            onLevel = onLevel,
                            tap = tap
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun ChapterRow(
    biome: Biome,
    levels: List<LevelSpec>,
    onLevel: (LevelSpec) -> Unit,
    tap: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        BasicText(biome.title.uppercase(), style = LuminaryType.label)
        BasicText(biome.subtitle, style = LuminaryType.body)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(levels, key = { it.id }) { level ->
                val number = level.id.removePrefix("terrace-").toIntOrNull() ?: 1
                PlaqueButton(
                    text = number.toString().padStart(2, '0'),
                    modifier = Modifier.width(74.dp),
                    description = level.title,
                    onClick = {
                        tap()
                        onLevel(level)
                    }
                )
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    settings: SoundSettings,
    onSettingsChanged: (SoundSettings) -> Unit,
    onBack: () -> Unit,
    tap: () -> Unit
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(LuminaryColors.ScrimHeavy)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .widthIn(max = 620.dp)
                .padding(20.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PlaqueButton(
                    text = "BACK",
                    small = true,
                    onClick = {
                        tap()
                        onBack()
                    }
                )
                Spacer(Modifier.width(14.dp))
                BasicText("SOUND", style = LuminaryType.heading)
            }

            Spacer(Modifier.height(18.dp))
            BasicText(
                "FOLEY AND PENTATONIC HARMONY ARE GENERATED ON DEVICE.",
                style = LuminaryType.body
            )
            Spacer(Modifier.height(10.dp))

            SoundSettingRow(
                label = "MUSIC & HARMONY",
                volume = settings.musicVolume,
                muted = settings.musicMuted,
                onVolume = { onSettingsChanged(settings.copy(musicVolume = it)) },
                onMuted = { onSettingsChanged(settings.copy(musicMuted = it)) },
                tap = tap
            )
            SoundSettingRow(
                label = "FOLEY & WATER",
                volume = settings.sfxVolume,
                muted = settings.sfxMuted,
                onVolume = { onSettingsChanged(settings.copy(sfxVolume = it)) },
                onMuted = { onSettingsChanged(settings.copy(sfxMuted = it)) },
                tap = tap
            )

            Spacer(Modifier.height(16.dp))
            BasicText(
                "Music ducks automatically when another app takes audio focus.",
                style = LuminaryType.caption
            )
        }
    }
}

@Composable
private fun SoundSettingRow(
    label: String,
    volume: Float,
    muted: Boolean,
    onVolume: (Float) -> Unit,
    onMuted: (Boolean) -> Unit,
    tap: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = label,
                style = LuminaryType.label,
                modifier = Modifier.weight(1f)
            )
            PlaqueButton(
                text = if (muted) "MUTED" else "MUTE",
                small = true,
                accent = muted,
                description = if (muted) "Unmute $label" else "Mute $label",
                onClick = {
                    tap()
                    onMuted(!muted)
                }
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PlaqueButton(
                text = "−",
                modifier = Modifier.width(48.dp),
                small = true,
                enabled = volume > 0.001f,
                description = "Lower $label volume",
                onClick = {
                    tap()
                    onVolume((volume - 0.1f).coerceIn(0f, 1f))
                }
            )
            Row(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(10) { index ->
                    val active = (index + 1) / 10f <= volume + 0.001f
                    val color = when {
                        muted -> LuminaryColors.Muted.copy(alpha = 0.25f)
                        active -> LuminaryColors.Celadon
                        else -> LuminaryColors.SlateLight
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .height(18.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(color)
                    )
                }
            }
            PlaqueButton(
                text = "+",
                modifier = Modifier.width(48.dp),
                small = true,
                enabled = volume < 0.999f,
                description = "Raise $label volume",
                onClick = {
                    tap()
                    onVolume((volume + 0.1f).coerceIn(0f, 1f))
                }
            )
        }
    }
}

@Composable
private fun GameScreen(
    state: GameState,
    level: LevelSpec,
    session: GameSession,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onChapters: () -> Unit,
    tap: () -> Unit
) {
    Box(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(12.dp)
    ) {
        Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                PlaqueButton(
                    text = "BACK",
                    small = true,
                    onClick = {
                        tap()
                        onBack()
                    }
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    BasicText(
                        text = level.title,
                        style = LuminaryType.heading.copy(fontSize = 18.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    BasicText(
                        text = statusLine(state, level),
                        style = LuminaryType.caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (state.harmonicChain > 1) {
                    Spacer(Modifier.width(8.dp))
                    BasicText(
                        text = "CHAIN ×${state.harmonicChain}",
                        style = LuminaryType.label.copy(color = LuminaryColors.Gold),
                        maxLines = 1
                    )
                }
            }

            Box(
                Modifier.fillMaxWidth(),
                contentAlignment = Alignment.BottomCenter
            ) {
                Row(
                    Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlaqueButton(
                        text = "UNDO",
                        modifier = Modifier.weight(1f),
                        small = true,
                        enabled = state.historySize > 0,
                        onClick = {
                            tap()
                            session.undo()
                        }
                    )
                    PlaqueButton(
                        text = "RESET",
                        modifier = Modifier.weight(1f),
                        small = true,
                        onClick = {
                            tap()
                            session.reset()
                        }
                    )
                    PlaqueButton(
                        text = "ZEN",
                        modifier = Modifier.weight(1f),
                        small = true,
                        accent = state.zenMode,
                        description = "Zen Mode",
                        onClick = {
                            tap()
                            session.setZenMode(!state.zenMode)
                        }
                    )
                    PlaqueButton(
                        text = "PAR",
                        modifier = Modifier.weight(1f),
                        small = true,
                        accent = state.precisionMode,
                        description = "Precision Mode",
                        onClick = {
                            tap()
                            session.setPrecisionMode(!state.precisionMode)
                        }
                    )
                }
            }
        }

        if (state.solved) {
            SolvedOverlay(
                state = state,
                level = level,
                onNext = onNext,
                onChapters = onChapters,
                tap = tap
            )
        }
    }
}

private fun statusLine(state: GameState, level: LevelSpec): String = when {
    state.zenMode -> "ZEN · NO PAR PRESSURE"
    state.precisionMode -> "PRECISION · ${state.moves} / ${level.parMoves} MOVES"
    else -> "MOVES ${state.moves} · PAR ${level.parMoves}"
}

@Composable
private fun SolvedOverlay(
    state: GameState,
    level: LevelSpec,
    onNext: () -> Unit,
    onChapters: () -> Unit,
    tap: () -> Unit
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x99000000L)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .padding(20.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(LuminaryColors.Deep)
                .border(1.5.dp, LuminaryColors.Bronze, RoundedCornerShape(18.dp))
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BasicText(
                text = "SHRINE AWAKENED",
                style = LuminaryType.heading.copy(textAlign = TextAlign.Center),
                maxLines = 2
            )
            BasicText(
                text = if (state.zenMode) "ZEN COMPLETE" else "MOVES ${state.moves} · PAR ${level.parMoves}",
                style = LuminaryType.caption,
                maxLines = 1
            )
            if (state.harmonicChain > 1) {
                BasicText(
                    text = "HARMONIC CHAIN ×${state.harmonicChain}",
                    style = LuminaryType.label.copy(color = LuminaryColors.Gold),
                    maxLines = 1
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PlaqueButton(
                    text = "NEXT",
                    modifier = Modifier.weight(1f),
                    accent = true,
                    onClick = {
                        tap()
                        onNext()
                    }
                )
                PlaqueButton(
                    text = "CHAPTERS",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        tap()
                        onChapters()
                    }
                )
            }
        }
    }
}

@Composable
private fun PlaqueButton(
    text: String,
    modifier: Modifier = Modifier,
    small: Boolean = false,
    enabled: Boolean = true,
    accent: Boolean = false,
    description: String = text,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val corner = RoundedCornerShape(10.dp)
    val textColor = if (accent) LuminaryColors.Gold else LuminaryColors.Bone

    Box(
        modifier = modifier
            .heightIn(min = if (small) 44.dp else 54.dp)
            .graphicsLayer {
                scaleX = if (pressed) 0.97f else 1f
                scaleY = if (pressed) 0.97f else 1f
                alpha = if (enabled) 1f else 0.42f
            }
            .clip(corner)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.matchParentSize()) {
            val radius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        if (accent) LuminaryColors.SlateLight else LuminaryColors.Slate,
                        LuminaryColors.Deep
                    )
                ),
                cornerRadius = radius
            )
            drawRoundRect(
                color = if (accent) LuminaryColors.BronzeBright else LuminaryColors.Bronze,
                cornerRadius = radius,
                style = Stroke(width = 1.4.dp.toPx())
            )
            drawLine(
                color = if (accent) LuminaryColors.Gold else LuminaryColors.BronzeDark,
                start = Offset(size.width * 0.16f, size.height * 0.22f),
                end = Offset(size.width * 0.84f, size.height * 0.22f),
                strokeWidth = 1.dp.toPx(),
                alpha = 0.55f
            )
            drawLine(
                color = LuminaryColors.BronzeDark,
                start = Offset(size.width * 0.16f, size.height * 0.84f),
                end = Offset(size.width * 0.84f, size.height * 0.84f),
                strokeWidth = 1.dp.toPx(),
                alpha = 0.35f
            )
        }
        BasicText(
            text = text,
            style = (if (small) LuminaryType.plaqueSmall else LuminaryType.plaque)
                .copy(color = textColor),
            maxLines = 1,
            overflow = TextOverflow.Clip,
            modifier = Modifier.padding(horizontal = 10.dp)
        )
    }
}
