# Luminary Terrace

_Tactile shadow & lantern routing on floating 2.5D courtyard dioramas._

Luminary Terrace is a native Android puzzle game built in Kotlin with OpenGL ES 3.x / GLSL ES 3.00. Rotate brass mirrors and prisms, slide stone and aqueduct tiles along rails, and route both warm lantern light and celadon water into dormant shrines.

- 100% offline: no ads, no paywalls, no analytics, no tracking SDKs.
- 36 handcrafted / deterministic levels across four biomes and a daily seed.
- 2.5D diorama pipeline: extruded stone tiles, contact AO, additive beam pass, ACES tone mapping.
- Procedural foley and pentatonic harmonic feedback, audio-focus ducking, mass-mapped haptics.
- Compose diegetic overlay with edge-to-edge insets and no Material 3 boilerplate.

## Modules

| Module | Responsibility |
| --- | --- |
| `:core-engine` | Board model, deterministic beam + water solver, undo/redo session, spring physics |
| `:render-25d` | OpenGL ES `GLSurfaceView`, diorama + beam + backdrop shaders, picking, thermal scale |
| `:audio-dsp` | `AudioTrack` procedural foley / pentatonic synth, independent music + SFX buses |
| `:levels` | 36-level catalog, daily seed, par-solution solvability tests |
| `:ui-diegetic` | Custom Compose plaques, chapters, HUD, settings, solved overlay |
| `:app` | Activity, edge-to-edge setup, surface host, audio + haptics wiring |

## Build and check

```bash
bash ./gradlew :core-engine:test :levels:test
bash ./gradlew lintDebug assembleDebug
bash ./gradlew assembleRelease
```

Android Studio and CI can also drive the same tasks with the Gradle 8.9 toolchain. Release builds run R8 with the rules in `app/proguard-rules.pro`. `.github/workflows/android-ci.yml` runs the solver tests, Android Lint and both APK assemblies, then uploads the debug and release APKs as the `luminary-terrace-apks` artifact.

## Verification checklist

- **Frame pacing:** `TerraceSurfaceView` drives rendering from `Choreographer` vsync callbacks with `RENDERMODE_WHEN_DIRTY`; `TerraceRenderer` clamps delta time to 1/240–1/30 s so springs and beam glow stay stable at 60 and 120 Hz.
- **Shader warm-up:** `TerraceRenderer.onSurfaceCreated` compiles, links and binds the diorama, beam and backdrop programs before the first interactive frame, while the title fade-in runs.
- **Cutouts & insets:** `MainActivity` enables edge-to-edge with transparent system bars and short-edge cutout mode; every screen pads with `WindowInsets.safeDrawing`.
- **Thermals:** `PowerManager.OnThermalStatusChangedListener` drops the render scale to 0.92x on moderate thermal load and 0.85x on severe or worse, then blits the offscreen target back to a full-size surface.
- **Haptics & audio:** mass-mapped `VibrationEffect.Composition` primitives on API 31+ with a one-shot fallback; procedural 48 kHz `AudioTrack` foley and pentatonic synthesis with audio-focus ducking and independent music/SFX mute and volume.
- **Solver parity:** `LevelSolvabilityTest` proves every catalog and daily level starts unsolved, has a par solution matching its par count, and solves through `BoardMoves.applyAll`; `GameSessionTest` covers 1,000 random legal moves with undo/redo and critically damped spring settling.
- **Offline & privacy:** `AndroidManifest.xml` requests only `VIBRATE`; no ads, paywalls, analytics or tracking SDKs are included.

## Controls

- Tap a tile to rotate it 90 degrees clockwise.
- Swipe a stone, mirror, prisms or aqueduct tile along its rail to slide it to an empty cell.
- Undo / Restart are always available. Zen Mode hides par pressure; Precision Mode exposes par and move counters.

## Architecture

```mermaid
flowchart LR
    UI[:ui-diegetic] -->|moves + modes| CORE[:core-engine]
    CORE -->|StateFlow snapshots| UI
    APP[:app] --> CORE
    APP --> UI
    APP --> REN[:render-25d]
    APP --> AUD[:audio-dsp]
    UI --> LV[:levels]
    LV --> CORE
    REN --> CORE
```

The engine is the single source of truth. The renderer receives immutable snapshots over a lock-free command queue; audio and haptics are driven by state revision changes, never by reading mutable board state.
