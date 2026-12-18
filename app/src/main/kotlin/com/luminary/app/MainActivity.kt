package com.luminary.app

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.luminary.audio.SoundEngine
import com.luminary.audio.SoundEvent
import com.luminary.core.model.Dir
import com.luminary.core.sim.GameSession
import com.luminary.levels.LevelCatalog
import com.luminary.render.TerraceSurfaceView
import com.luminary.render.TileGestureListener
import com.luminary.ui.HapticCue
import com.luminary.ui.LuminaryApp
import com.luminary.ui.SoundCue
import com.luminary.ui.theme.LuminaryTheme

class MainActivity : ComponentActivity() {

    private lateinit var session: GameSession
    private lateinit var soundEngine: SoundEngine
    private lateinit var haptics: LuminaryHaptics

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        session = GameSession(LevelCatalog.allLevels.first())
        soundEngine = SoundEngine(applicationContext)
        haptics = LuminaryHaptics(this)

        setContent {
            LuminaryTheme {
                LuminaryApp(
                    session = session,
                    surface = { state ->
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { context ->
                                TerraceSurfaceView(context).apply {
                                    gestureListener = object : TileGestureListener {
                                        override fun onTileTap(x: Int, y: Int) {
                                            session.rotate(x, y)
                                        }

                                        override fun onTileSwipe(x: Int, y: Int, dir: Dir) {
                                            session.slide(x, y, dir)
                                        }
                                    }
                                }
                            },
                            update = { view -> view.submit(state) }
                        )
                    },
                    onSound = { cue -> soundEngine.play(cue.toSoundEvent(), 0.8f) },
                    onHaptic = { cue, strength -> haptics.perform(cue, strength) },
                    onAudioSettingsChanged = { settings ->
                        soundEngine.setMusicVolume(settings.musicVolume)
                        soundEngine.setSfxVolume(settings.sfxVolume)
                        soundEngine.setMusicMuted(settings.musicMuted)
                        soundEngine.setSfxMuted(settings.sfxMuted)
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        if (::soundEngine.isInitialized) soundEngine.release()
        super.onDestroy()
    }

    private fun SoundCue.toSoundEvent(): SoundEvent = when (this) {
        SoundCue.UI_TAP -> SoundEvent.UI_TAP
        SoundCue.ROTATE -> SoundEvent.BRONZE_ROTATE
        SoundCue.SLIDE -> SoundEvent.STONE_SLIDE
        SoundCue.HARMONIC -> SoundEvent.HARMONIC
        SoundCue.SOLVED -> SoundEvent.SOLVED
        SoundCue.UNDO -> SoundEvent.UNDO
        SoundCue.RESET -> SoundEvent.RESET
    }
}
