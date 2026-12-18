package com.luminary.render

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.luminary.core.model.BoardState
import com.luminary.core.model.Dir
import com.luminary.core.model.Tile
import com.luminary.core.model.TileKind
import com.luminary.core.motion.SpringValue
import com.luminary.core.solver.SolveResult
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.sqrt

class TerraceRenderer(
    context: Context,
    private val queue: ConcurrentLinkedQueue<RenderCommand>
) : GLSurfaceView.Renderer {

    private val assets = context.applicationContext.assets

    private var dioramaProgram = 0
    private var beamProgram = 0
    private var backdropProgram = 0

    private var uDioramaModel = 0
    private var uDioramaViewProjection = 0
    private var uDioramaBaseColor = 0
    private var uDioramaLightDir = 0
    private var uDioramaCameraPos = 0
    private var uDioramaRoughness = 0
    private var uDioramaMetallic = 0
    private var uDioramaContactAo = 0
    private var uDioramaGlow = 0

    private var uBeamViewProjection = 0
    private var uBeamTime = 0
    private var uBeamIntensity = 0
    private var uBeamMode = 0

    private var uBackdropAspect = 0
    private var uBackdropTime = 0
    private var uBackdropParallax = 0

    private var cubeMesh: Mesh? = null
    private var octahedronMesh: Mesh? = null
    private var ribbonsMesh: DynamicPosUvMesh? = null
    private var orbsMesh: DynamicPosUvMesh? = null
    private var backdropMesh: DynamicPosUvMesh? = null

    private var target = OffscreenTarget()
    private var surfaceWidth = 0
    private var surfaceHeight = 0
    private var resolutionScale = 1f
    private var elapsedSeconds = 0f
    private var lastFrameNanos = 0L

    private var board: BoardState? = null
    private var result: SolveResult? = null
    private var lastSubmittedBoard: BoardState? = null
    private var lastSubmittedResult: SolveResult? = null

    private val tileAnimations = HashMap<Pair<Int, Int>, SpringValue>()
    private val beamGlow = SpringValue(value = 0f, frequencyHz = 11f, target = 0f)

    private val viewProjection = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val cameraPosition = SceneCamera.cameraPosition()
    private val lightDirection = floatArrayOf(-0.449f, 0.858f, 0.249f)

    private val stoneBody = Material(floatArrayOf(0.64f, 0.56f, 0.44f), 0.78f, 0.04f, 0f)
    private val stoneWarmBody = Material(floatArrayOf(0.56f, 0.48f, 0.36f), 0.70f, 0.06f, 0f)
    private val lanternBody = Material(floatArrayOf(0.40f, 0.31f, 0.20f), 0.55f, 0.22f, 0.04f)
    private val prismBody = Material(floatArrayOf(0.30f, 0.51f, 0.48f), 0.28f, 0.22f, 0.24f)
    private val shrineBody = Material(floatArrayOf(0.22f, 0.19f, 0.16f), 0.62f, 0.14f, 0.04f)
    private val bronzeMaterial = Material(floatArrayOf(0.46f, 0.28f, 0.11f), 0.28f, 0.86f, 0.10f)
    private val mirrorMaterial = Material(floatArrayOf(0.86f, 0.61f, 0.25f), 0.18f, 0.92f, 0.55f)
    private val prismMaterial = Material(floatArrayOf(0.45f, 0.76f, 0.70f), 0.12f, 0.36f, 1.35f)
    private val waterMaterial = Material(floatArrayOf(0.16f, 0.44f, 0.43f), 0.08f, 0.18f, 0.60f)
    private val waterGlowMaterial = Material(floatArrayOf(0.30f, 0.68f, 0.64f), 0.10f, 0.16f, 1.55f)
    private val goldGlowMaterial = Material(floatArrayOf(1.00f, 0.62f, 0.22f), 0.16f, 0.20f, 2.35f)

    private data class Material(
        val color: FloatArray,
        val roughness: Float,
        val metallic: Float,
        val glow: Float
    )

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.030f, 0.024f, 0.020f, 1f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_BLEND)

        target = OffscreenTarget()
        lastFrameNanos = 0L
        elapsedSeconds = 0f

        dioramaProgram = createProgram("shaders/diorama.vert", "shaders/diorama.frag")
        beamProgram = createProgram("shaders/beam.vert", "shaders/beam.frag")
        backdropProgram = createProgram("shaders/backdrop.vert", "shaders/backdrop.frag")

        uDioramaModel = uniform(dioramaProgram, "uModel")
        uDioramaViewProjection = uniform(dioramaProgram, "uViewProj")
        uDioramaBaseColor = uniform(dioramaProgram, "uBaseColor")
        uDioramaLightDir = uniform(dioramaProgram, "uLightDir")
        uDioramaCameraPos = uniform(dioramaProgram, "uCameraPos")
        uDioramaRoughness = uniform(dioramaProgram, "uRoughness")
        uDioramaMetallic = uniform(dioramaProgram, "uMetallic")
        uDioramaContactAo = uniform(dioramaProgram, "uContactAO")
        uDioramaGlow = uniform(dioramaProgram, "uGlow")

        uBeamViewProjection = uniform(beamProgram, "uViewProj")
        uBeamTime = uniform(beamProgram, "uTime")
        uBeamIntensity = uniform(beamProgram, "uIntensity")
        uBeamMode = uniform(beamProgram, "uMode")

        uBackdropAspect = uniform(backdropProgram, "uAspect")
        uBackdropTime = uniform(backdropProgram, "uTime")
        uBackdropParallax = uniform(backdropProgram, "uParallax")

        cubeMesh = Mesh.create(Geometry.cube())
        octahedronMesh = Mesh.create(Geometry.octahedron())
        ribbonsMesh = DynamicPosUvMesh()
        orbsMesh = DynamicPosUvMesh()
        backdropMesh = DynamicPosUvMesh().apply {
            upload(
                floatArrayOf(
                    -1f, -1f, 0f, 0f, 0f,
                    1f, -1f, 0f, 1f, 0f,
                    1f, 1f, 0f, 1f, 1f,
                    -1f, -1f, 0f, 0f, 0f,
                    1f, 1f, 0f, 1f, 1f,
                    -1f, 1f, 0f, 0f, 1f
                )
            )
        }

        // Compile and bind every program once before the first interactive
        // frame, during the live-diorama title fade-in.
        GLES30.glUseProgram(dioramaProgram)
        GLES30.glUseProgram(beamProgram)
        GLES30.glUseProgram(backdropProgram)
        GLES30.glUseProgram(0)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        surfaceWidth = width
        surfaceHeight = height
        target.release()
        GLES30.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = if (lastFrameNanos == 0L) {
            1f / 60f
        } else {
            ((now - lastFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(1f / 240f, 1f / 30f)
        }
        lastFrameNanos = now
        elapsedSeconds += dt

        drainCommands(dt)
        for (animation in tileAnimations.values) animation.update(dt)
        beamGlow.update(dt)

        if (surfaceWidth <= 0 || surfaceHeight <= 0) return
        if (cubeMesh == null || ribbonsMesh == null || orbsMesh == null || backdropMesh == null) return

        var usingTarget = false
        if (resolutionScale < 0.999f) {
            val scaledWidth = (surfaceWidth * resolutionScale).toInt().coerceAtLeast(1)
            val scaledHeight = (surfaceHeight * resolutionScale).toInt().coerceAtLeast(1)
            target.ensure(scaledWidth, scaledHeight)
            if (target.isReady) {
                usingTarget = true
                target.bind()
            } else {
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
                GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
            }
        } else {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
        }

        renderScene()
        if (usingTarget) blitTargetToSurface()
    }

    private fun drainCommands(dt: Float) {
        while (true) {
            val command = queue.poll() ?: break
            when (command) {
                is RenderCommand.SetResolutionScale -> {
                    val nextScale = command.scale.coerceIn(0.85f, 1f)
                    if (nextScale != resolutionScale) {
                        resolutionScale = nextScale
                        target.release()
                    }
                }

                is RenderCommand.Present -> applyPresent(command)
            }
        }
    }

    private fun applyPresent(command: RenderCommand.Present) {
        val oldBoard = lastSubmittedBoard
        val oldResult = lastSubmittedResult
        val oldTiles = oldBoard?.tiles

        for (tile in command.board.tiles.values) {
            val pos = tile.x to tile.y
            val oldTile = oldTiles?.get(pos)
            val animation = tileAnimations.getOrPut(pos) {
                SpringValue(value = 0.94f, frequencyHz = 8f, target = 1f)
            }
            val changed = oldTile == null ||
                oldTile.kind != tile.kind ||
                oldTile.rotation != tile.rotation ||
                oldTile.elevation != tile.elevation ||
                oldTile.x != tile.x ||
                oldTile.y != tile.y
            if (changed) {
                animation.snapTo(0.86f)
                animation.setTarget(1f)
            }
        }

        val iterator = tileAnimations.entries.iterator()
        while (iterator.hasNext()) {
            if (!command.board.tiles.containsKey(iterator.next().key)) iterator.remove()
        }

        val hadBeams = oldResult?.beams?.isNotEmpty() == true
        val hasBeams = command.result.beams.isNotEmpty()
        if (hasBeams && !hadBeams) beamGlow.snapTo(0.08f)
        beamGlow.setTarget(if (hasBeams) 1f else 0f)

        board = command.board
        result = command.result
        lastSubmittedBoard = command.board
        lastSubmittedResult = command.result
    }

    private fun renderScene() {
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        drawBackdrop()

        SceneCamera.viewProjection(surfaceWidth, surfaceHeight, viewProjection)
        drawTiles()
        drawBeams()
    }

    private fun drawBackdrop() {
        val mesh = backdropMesh ?: return
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glUseProgram(backdropProgram)
        GLES30.glUniform1f(uBackdropAspect, surfaceWidth.toFloat() / surfaceHeight.coerceAtLeast(1).toFloat())
        GLES30.glUniform1f(uBackdropTime, elapsedSeconds)
        GLES30.glUniform1f(uBackdropParallax, 0.015f * kotlin.math.sin(elapsedSeconds * 0.07f))
        mesh.draw()
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }

    private fun drawTiles() {
        val board = board ?: return
        val cube = cubeMesh ?: return
        if (dioramaProgram == 0) return

        GLES30.glUseProgram(dioramaProgram)
        GLES30.glUniformMatrix4fv(uDioramaViewProjection, 1, false, viewProjection, 0)
        GLES30.glUniform3fv(uDioramaCameraPos, 1, cameraPosition, 0)
        GLES30.glUniform3fv(uDioramaLightDir, 1, lightDirection, 0)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)

        val sorted = board.tiles.values
            .filter { it.kind != TileKind.EMPTY }
            .sortedWith(
                compareBy<Tile> { SceneMetrics.centerZ(it.y, board.height) }.thenBy { it.x }
            )
        for (tile in sorted) {
            drawTile(board, tile, cube)
        }
    }

    private fun drawTile(board: BoardState, tile: Tile, cube: Mesh) {
        val animationScale = tileAnimations[tile.x to tile.y]?.value ?: 1f
        val centerX = SceneMetrics.centerX(tile.x, board.width)
        val centerZ = SceneMetrics.centerZ(tile.y, board.height)
        val top = SceneMetrics.top(tile.elevation)
        val ao = contactAo(board, tile)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, centerX, top * 0.5f, centerZ)
        Matrix.scaleM(
            modelMatrix, 0,
            SceneMetrics.TILE_SIZE * animationScale,
            top,
            SceneMetrics.TILE_SIZE * animationScale
        )
        drawPart(cube, bodyMaterial(tile.kind), ao)

        when (tile.kind) {
            TileKind.LANTERN -> {
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, centerX, top + 0.09f, centerZ)
                Matrix.scaleM(modelMatrix, 0, 0.12f, 0.18f, 0.12f)
                drawPart(cube, bronzeMaterial, ao)
                drawOctahedron(centerX, top + 0.23f, centerZ, 0.19f * animationScale, goldGlowMaterial, ao)
            }

            TileKind.MIRROR_SLASH, TileKind.MIRROR_BACK -> {
                val even = Math.floorMod(tile.rotation, 2) == 0
                val slash = when (tile.kind) {
                    TileKind.MIRROR_SLASH -> even
                    else -> !even
                }
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, centerX, top + 0.045f, centerZ)
                Matrix.rotateM(modelMatrix, 0, if (slash) 45f else -45f, 0f, 1f, 0f)
                Matrix.scaleM(
                    modelMatrix, 0,
                    0.62f * animationScale,
                    0.055f,
                    0.11f * animationScale
                )
                drawPart(cube, mirrorMaterial, ao)
            }

            TileKind.PRISM -> drawOctahedron(
                centerX, top + 0.22f, centerZ, 0.22f * animationScale, prismMaterial, ao
            )

            TileKind.BASIN -> {
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, centerX, top + 0.025f, centerZ)
                Matrix.scaleM(modelMatrix, 0, 0.64f * animationScale, 0.03f, 0.64f * animationScale)
                drawPart(cube, waterMaterial, ao)
            }

            TileKind.AQUEDUCT_STRAIGHT -> {
                val alongZ = Math.floorMod(tile.rotation, 2) == 0
                val width = 0.16f * animationScale
                val length = 0.82f * animationScale
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, centerX, top + 0.035f, centerZ)
                Matrix.scaleM(
                    modelMatrix, 0,
                    if (alongZ) width else length,
                    0.05f,
                    if (alongZ) length else width
                )
                drawPart(cube, waterMaterial, ao)
            }

            TileKind.AQUEDUCT_CORNER -> {
                val angle = -Math.floorMod(tile.rotation, 4) * 90f
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, centerX, top + 0.035f, centerZ)
                Matrix.rotateM(modelMatrix, 0, angle, 0f, 1f, 0f)
                Matrix.translateM(modelMatrix, 0, 0f, 0f, -0.20f)
                Matrix.scaleM(modelMatrix, 0, 0.16f, 0.05f, 0.52f * animationScale)
                drawPart(cube, waterMaterial, ao)

                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, centerX, top + 0.035f, centerZ)
                Matrix.rotateM(modelMatrix, 0, angle, 0f, 1f, 0f)
                Matrix.translateM(modelMatrix, 0, 0.20f, 0f, 0f)
                Matrix.scaleM(modelMatrix, 0, 0.52f * animationScale, 0.05f, 0.16f)
                drawPart(cube, waterMaterial, ao)
            }

            TileKind.SHRINE_LIGHT -> drawOctahedron(
                centerX, top + 0.20f, centerZ, 0.22f * animationScale, goldGlowMaterial, ao
            )

            TileKind.SHRINE_WATER -> drawOctahedron(
                centerX, top + 0.20f, centerZ, 0.22f * animationScale, waterGlowMaterial, ao
            )

            TileKind.SHRINE_DUAL -> {
                drawOctahedron(
                    centerX - 0.14f, top + 0.20f, centerZ,
                    0.15f * animationScale, goldGlowMaterial, ao
                )
                drawOctahedron(
                    centerX + 0.14f, top + 0.20f, centerZ,
                    0.15f * animationScale, waterGlowMaterial, ao
                )
            }

            else -> Unit
        }
    }

    private fun drawOctahedron(
        centerX: Float,
        centerY: Float,
        centerZ: Float,
        size: Float,
        material: Material,
        ao: Float
    ) {
        val mesh = octahedronMesh ?: return
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, centerX, centerY, centerZ)
        Matrix.scaleM(modelMatrix, 0, size, size, size)
        drawPart(mesh, material, ao)
    }

    private fun drawPart(mesh: Mesh, material: Material, ao: Float) {
        GLES30.glUniformMatrix4fv(uDioramaModel, 1, false, modelMatrix, 0)
        GLES30.glUniform3fv(uDioramaBaseColor, 1, material.color, 0)
        GLES30.glUniform1f(uDioramaRoughness, material.roughness)
        GLES30.glUniform1f(uDioramaMetallic, material.metallic)
        GLES30.glUniform1f(uDioramaContactAo, ao)
        GLES30.glUniform1f(uDioramaGlow, material.glow)
        mesh.draw()
    }

    private fun drawBeams() {
        val board = board ?: return
        val result = result ?: return
        val ribbons = ribbonsMesh ?: return
        val orbs = orbsMesh ?: return
        val intensity = beamGlow.value

        if (result.beams.isEmpty() || intensity <= 0.002f) {
            ribbons.upload(FloatArray(0))
            orbs.upload(FloatArray(0))
            return
        }

        val ribbonData = ArrayList<Float>(result.beams.size * 72)
        val orbData = ArrayList<Float>(result.beams.size * 30)
        val camera = SceneCamera.cameraPosition()

        for (segment in result.beams) {
            val tile = board.tiles[segment.x to segment.y]
            val top = SceneMetrics.top(tile?.elevation ?: 0) + 0.055f
            val centerX = SceneMetrics.centerX(segment.x, board.width)
            val centerZ = SceneMetrics.centerZ(segment.y, board.height)
            val center = floatArrayOf(centerX, top, centerZ)

            val enterVector = directionVector(segment.enter)
            val exitVector = directionVector(segment.exit)
            val enterPoint = floatArrayOf(
                centerX + enterVector[0] * 0.5f,
                top,
                centerZ + enterVector[2] * 0.5f
            )
            val exitPoint = floatArrayOf(
                centerX + exitVector[0] * 0.5f,
                top,
                centerZ + exitVector[2] * 0.5f
            )

            addRibbon(ribbonData, center, enterPoint, camera)
            addRibbon(ribbonData, center, exitPoint, camera)
            addOrb(orbData, center, camera)
        }

        ribbons.upload(ribbonData.toFloatArray())
        orbs.upload(orbData.toFloatArray())

        GLES30.glUseProgram(beamProgram)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(false)
        GLES30.glUniformMatrix4fv(uBeamViewProjection, 1, false, viewProjection, 0)
        GLES30.glUniform1f(uBeamTime, elapsedSeconds)
        GLES30.glUniform1f(uBeamIntensity, intensity)
        GLES30.glUniform1i(uBeamMode, 0)
        ribbons.draw()
        GLES30.glUniform1i(uBeamMode, 1)
        orbs.draw()
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun addRibbon(
        out: MutableList<Float>,
        start: FloatArray,
        end: FloatArray,
        camera: FloatArray
    ) {
        val dx = end[0] - start[0]
        val dy = end[1] - start[1]
        val dz = end[2] - start[2]
        val length = sqrt(dx * dx + dy * dy + dz * dz)
        if (length < 1e-5f) return
        val sx = dx / length
        val sy = dy / length
        val sz = dz / length

        val vx = camera[0] - start[0]
        val vy = camera[1] - start[1]
        val vz = camera[2] - start[2]
        val crossX = sy * vz - sz * vy
        val crossY = sz * vx - sx * vz
        val crossZ = sx * vy - sy * vx
        val crossLength = sqrt(crossX * crossX + crossY * crossY + crossZ * crossZ)
        if (crossLength < 1e-5f) return
        val rx = crossX / crossLength
        val ry = crossY / crossLength
        val rz = crossZ / crossLength
        val width = 0.078f
        val offsetX = rx * width
        val offsetY = ry * width
        val offsetZ = rz * width

        val startLeftX = start[0] - offsetX
        val startLeftY = start[1] - offsetY
        val startLeftZ = start[2] - offsetZ
        val startRightX = start[0] + offsetX
        val startRightY = start[1] + offsetY
        val startRightZ = start[2] + offsetZ
        val endLeftX = end[0] - offsetX
        val endLeftY = end[1] - offsetY
        val endLeftZ = end[2] - offsetZ
        val endRightX = end[0] + offsetX
        val endRightY = end[1] + offsetY
        val endRightZ = end[2] + offsetZ

        emit(out, startLeftX, startLeftY, startLeftZ, 0f, 0f)
        emit(out, startRightX, startRightY, startRightZ, 1f, 0f)
        emit(out, endRightX, endRightY, endRightZ, 1f, 1f)
        emit(out, startLeftX, startLeftY, startLeftZ, 0f, 0f)
        emit(out, endRightX, endRightY, endRightZ, 1f, 1f)
        emit(out, endLeftX, endLeftY, endLeftZ, 0f, 1f)
    }

    private fun addOrb(out: MutableList<Float>, center: FloatArray, camera: FloatArray) {
        val vx = camera[0] - center[0]
        val vy = camera[1] - center[1]
        val vz = camera[2] - center[2]
        val viewLength = sqrt(vx * vx + vy * vy + vz * vz)
        if (viewLength < 1e-5f) return
        val nx = vx / viewLength
        val ny = vy / viewLength
        val nz = vz / viewLength

        // right = up x view, cameraUp = view x right
        var rx = ny
        var ry = 0f
        var rz = -nx
        val rightLength = sqrt(rx * rx + rz * rz)
        if (rightLength < 1e-5f) return
        rx /= rightLength
        rz /= rightLength

        val ux = ny * rz - nz * ry
        val uy = nz * rx - nx * rz
        val uz = nx * ry - ny * rx
        val size = 0.34f

        val p0x = center[0] - rx * size - ux * size
        val p0y = center[1] - ry * size - uy * size
        val p0z = center[2] - rz * size - uz * size
        val p1x = center[0] + rx * size - ux * size
        val p1y = center[1] + ry * size - uy * size
        val p1z = center[2] + rz * size - uz * size
        val p2x = center[0] + rx * size + ux * size
        val p2y = center[1] + ry * size + uy * size
        val p2z = center[2] + rz * size + uz * size
        val p3x = center[0] - rx * size + ux * size
        val p3y = center[1] - ry * size + uy * size
        val p3z = center[2] - rz * size + uz * size

        emit(out, p0x, p0y, p0z, 0f, 0f)
        emit(out, p1x, p1y, p1z, 1f, 0f)
        emit(out, p2x, p2y, p2z, 1f, 1f)
        emit(out, p0x, p0y, p0z, 0f, 0f)
        emit(out, p2x, p2y, p2z, 1f, 1f)
        emit(out, p3x, p3y, p3z, 0f, 1f)
    }

    private fun emit(
        out: MutableList<Float>,
        x: Float,
        y: Float,
        z: Float,
        u: Float,
        v: Float
    ) {
        out.add(x)
        out.add(y)
        out.add(z)
        out.add(u)
        out.add(v)
    }

    private fun directionVector(dir: Dir): FloatArray = when (dir) {
        Dir.N -> floatArrayOf(0f, 0f, -1f)
        Dir.E -> floatArrayOf(1f, 0f, 0f)
        Dir.S -> floatArrayOf(0f, 0f, 1f)
        Dir.W -> floatArrayOf(-1f, 0f, 0f)
    }

    private fun bodyMaterial(kind: TileKind): Material = when (kind) {
        TileKind.LANTERN -> lanternBody
        TileKind.PRISM -> prismBody
        TileKind.SHRINE_LIGHT, TileKind.SHRINE_WATER, TileKind.SHRINE_DUAL -> shrineBody
        TileKind.BASIN -> stoneWarmBody
        else -> stoneBody
    }

    private fun contactAo(board: BoardState, tile: Tile): Float {
        var highestNeighbor = tile.elevation
        for (dir in Dir.entries) {
            val neighbor = board.tiles[(tile.x + dir.dx) to (tile.y + dir.dy)] ?: continue
            if (neighbor.elevation > highestNeighbor) highestNeighbor = neighbor.elevation
        }
        val difference = (highestNeighbor - tile.elevation).coerceIn(0, 2)
        return (1f - 0.14f * difference).coerceIn(0.62f, 1f)
    }

    private fun blitTargetToSurface() {
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDisable(GLES30.GL_SCISSOR_TEST)
        GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, target.framebufferId)
        GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, 0)
        GLES30.glBlitFramebuffer(
            0, 0, target.width, target.height,
            0, 0, surfaceWidth, surfaceHeight,
            GLES30.GL_COLOR_BUFFER_BIT,
            GLES30.GL_LINEAR
        )
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }

    private fun createProgram(vertexPath: String, fragmentPath: String): Int {
        val vertexShader = compileShader(GLES30.GL_VERTEX_SHADER, loadAsset(vertexPath))
        val fragmentShader = compileShader(GLES30.GL_FRAGMENT_SHADER, loadAsset(fragmentPath))
        val program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vertexShader)
        GLES30.glAttachShader(program, fragmentShader)
        GLES30.glLinkProgram(program)
        val status = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, status, 0)
        GLES30.glDeleteShader(vertexShader)
        GLES30.glDeleteShader(fragmentShader)
        if (status[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(program)
            GLES30.glDeleteProgram(program)
            throw IllegalStateException("Shader link failed ($vertexPath / $fragmentPath): $log")
        }
        return program
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            throw IllegalStateException("Shader compile failed: $log")
        }
        return shader
    }

    private fun loadAsset(path: String): String =
        assets.open(path).bufferedReader().use { it.readText() }

    private fun uniform(program: Int, name: String): Int =
        GLES30.glGetUniformLocation(program, name)
}
