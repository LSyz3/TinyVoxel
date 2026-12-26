package com.example.gl

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.game.PlayerPhysics
import com.example.game.RaycastHit
import com.example.voxel.BlockType
import com.example.voxel.ChunkManager
import com.example.voxel.ChunkMesher
import com.example.voxel.VoxelChunk
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.floor

data class HudTelemetry(
  val fps: Int = 0,
  val posX: Int = 8,
  val posY: Int = 12,
  val posZ: Int = 8,
  val chunkX: Int = 0,
  val chunkZ: Int = 0,
  val loadedChunks: Int = 9,
  val hasTarget: Boolean = false,
  val canBreakTarget: Boolean = false,
)

/**
 * Pure OpenGL ES 2.0 renderer managing VBOs for a 3x3 chunk window, camera, physics loop,
 * raycast selection highlight, and break/place actions.
 */
class VoxelRenderer(private val onTelemetry: (HudTelemetry) -> Unit) : GLSurfaceView.Renderer {

  private val chunkManager = ChunkManager()
  private val chunkMesher = ChunkMesher()
  private val player = PlayerPhysics()

  // Pre-allocated GL matrices (zero GC churn)
  private val projMatrix = FloatArray(16)
  private val viewMatrix = FloatArray(16)
  private val mvpMatrix = FloatArray(16)
  private val lookVec = FloatArray(3)

  // Block shader handles
  private var blockProgram = 0
  private var uBlockMvpLoc = 0
  private var uCameraPosLoc = 0
  private var uTextureLoc = 0
  private var uFogColorLoc = 0
  private var aBlockPosLoc = 0
  private var aBlockUvLoc = 0
  private var aBlockShadeLoc = 0
  private var atlasTextureId = 0

  // Selection wireframe shader handles
  private var lineProgram = 0
  private var uLineMvpLoc = 0
  private var uLineColorLoc = 0
  private var aLinePosLoc = 0
  private val lineBuffer: FloatBuffer =
    ByteBuffer.allocateDirect(24 * 3 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

  // Shared volatile input state written from UI thread, read from GL thread
  @Volatile private var moveForward = 0f
  @Volatile private var moveRight = 0f
  @Volatile private var pendingYawDelta = 0f
  @Volatile private var pendingPitchDelta = 0f
  private val lookLock = Any()

  private val pendingJump = AtomicBoolean(false)
  private val pendingBreak = AtomicBoolean(false)
  private val pendingPlace = AtomicBoolean(false)
  private val pendingReset = AtomicBoolean(false)
  private val selectedBlockId = AtomicInteger(BlockType.GRASS.toInt())

  // Timing & telemetry
  private var lastFrameNs = 0L
  private var fpsAccumulatorFrames = 0
  private var fpsAccumulatorTimeNs = 0L
  private var currentFps = 60
  private var lastTelemetryNs = 0L
  private var currentTarget: RaycastHit? = null

  init {
    chunkManager.initializeAround(player.posX, player.posZ)
    player.spawnAt(8.5f, 8.5f, chunkManager)
  }

  fun setJoystickInput(forward: Float, right: Float) {
    moveForward = forward.coerceIn(-1f, 1f)
    moveRight = right.coerceIn(-1f, 1f)
  }

  fun addLookDelta(deltaYaw: Float, deltaPitch: Float) {
    synchronized(lookLock) {
      pendingYawDelta += deltaYaw
      pendingPitchDelta += deltaPitch
    }
  }

  fun triggerJump() {
    pendingJump.set(true)
  }

  fun triggerBreak() {
    pendingBreak.set(true)
  }

  fun triggerPlace() {
    pendingPlace.set(true)
  }

  fun selectBlock(blockId: Byte) {
    selectedBlockId.set(blockId.toInt())
  }

  fun triggerResetWorld() {
    pendingReset.set(true)
  }

  override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
    GLES20.glClearColor(SKY_R, SKY_G, SKY_B, 1.0f)
    GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    GLES20.glEnable(GLES20.GL_CULL_FACE)
    GLES20.glCullFace(GLES20.GL_BACK)
    GLES20.glFrontFace(GLES20.GL_CCW)

    blockProgram =
      VoxelShaders.createProgram(
        VoxelShaders.BLOCK_VERTEX_SHADER,
        VoxelShaders.BLOCK_FRAGMENT_SHADER,
      )
    uBlockMvpLoc = GLES20.glGetUniformLocation(blockProgram, "uMvpMatrix")
    uCameraPosLoc = GLES20.glGetUniformLocation(blockProgram, "uCameraPos")
    uTextureLoc = GLES20.glGetUniformLocation(blockProgram, "uTexture")
    uFogColorLoc = GLES20.glGetUniformLocation(blockProgram, "uFogColor")
    aBlockPosLoc = GLES20.glGetAttribLocation(blockProgram, "aPosition")
    aBlockUvLoc = GLES20.glGetAttribLocation(blockProgram, "aTexCoord")
    aBlockShadeLoc = GLES20.glGetAttribLocation(blockProgram, "aShade")

    lineProgram =
      VoxelShaders.createProgram(
        VoxelShaders.LINE_VERTEX_SHADER,
        VoxelShaders.LINE_FRAGMENT_SHADER,
      )
    uLineMvpLoc = GLES20.glGetUniformLocation(lineProgram, "uMvpMatrix")
    uLineColorLoc = GLES20.glGetUniformLocation(lineProgram, "uColor")
    aLinePosLoc = GLES20.glGetAttribLocation(lineProgram, "aPosition")

    atlasTextureId = TextureAtlas.createTexture()

    // Reset VBO handles in case EGL context was recreated
    for (i in 0 until ChunkManager.WINDOW_COUNT) {
      chunkManager.getSlot(i)?.let { chunk ->
        chunk.vboVertexId = 0
        chunk.vboIndexId = 0
        chunk.dirtyMesh = true
      }
    }

    lastFrameNs = System.nanoTime()
    lastTelemetryNs = lastFrameNs
  }

  override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
    val safeHeight = height.coerceAtLeast(1)
    GLES20.glViewport(0, 0, width, safeHeight)
    val aspect = width.toFloat() / safeHeight.toFloat()
    Matrix.perspectiveM(projMatrix, 0, 68.0f, aspect, 0.1f, 44.0f)
  }

  override fun onDrawFrame(gl: GL10?) {
    val now = System.nanoTime()
    val rawDt = (now - lastFrameNs) / 1_000_000_000.0f
    lastFrameNs = now
    val dt = rawDt.coerceIn(0.001f, 0.05f)

    updateFps(now)
    handlePendingActions()
    stepSimulation(dt)
    syncDirtyChunkMeshes()
    renderScene()
    emitTelemetryIfDue(now)
  }

  private fun updateFps(now: Long) {
    fpsAccumulatorFrames++
    val elapsed = now - fpsAccumulatorTimeNs
    if (fpsAccumulatorTimeNs == 0L) {
      fpsAccumulatorTimeNs = now
    } else if (elapsed >= 500_000_000L) {
      currentFps = ((fpsAccumulatorFrames * 1_000_000_000L) / elapsed).toInt()
      fpsAccumulatorFrames = 0
      fpsAccumulatorTimeNs = now
    }
  }

  private fun handlePendingActions() {
    if (pendingReset.getAndSet(false)) {
      val newSeed = (System.nanoTime() and 0x7FFFFFFFL).toInt()
      chunkManager.resetWorld(newSeed, 8.5f, 8.5f)
      player.spawnAt(8.5f, 8.5f, chunkManager)
    }

    var dyaw: Float
    var dpitch: Float
    synchronized(lookLock) {
      dyaw = pendingYawDelta
      dpitch = pendingPitchDelta
      pendingYawDelta = 0f
      pendingPitchDelta = 0f
    }
    if (dyaw != 0f || dpitch != 0f) {
      player.rotateCamera(dyaw, dpitch)
    }

    if (pendingJump.getAndSet(false)) {
      player.jump()
    }
  }

  private fun stepSimulation(dt: Float) {
    player.step(dt, moveForward, moveRight, chunkManager)
    chunkManager.updateCenterForPlayer(player.posX, player.posZ)

    val hit = player.raycast(chunkManager)
    currentTarget = hit

    if (pendingBreak.getAndSet(false)) {
      if (hit != null && BlockType.isBreakable(hit.blockId)) {
        chunkManager.setBlock(hit.blockX, hit.blockY, hit.blockZ, BlockType.AIR)
        currentTarget = player.raycast(chunkManager)
      }
    }

    if (pendingPlace.getAndSet(false)) {
      if (hit != null && (hit.normalX != 0 || hit.normalY != 0 || hit.normalZ != 0)) {
        val px = hit.blockX + hit.normalX
        val py = hit.blockY + hit.normalY
        val pz = hit.blockZ + hit.normalZ
        if (!player.wouldOverlapBlock(px, py, pz)) {
          val blockToPlace = selectedBlockId.get().toByte()
          chunkManager.setBlock(px, py, pz, blockToPlace)
          currentTarget = player.raycast(chunkManager)
        }
      }
    }
  }

  private fun syncDirtyChunkMeshes() {
    // Delete GL buffers for any unused chunks if pool grew beyond window
    for (i in 0 until ChunkManager.WINDOW_COUNT) {
      val chunk = chunkManager.getSlot(i) ?: continue
      if (!chunk.dirtyMesh) continue

      chunkMesher.buildMesh(chunk, chunkManager)
      uploadChunkToVbo(chunk)
      chunk.dirtyMesh = false
    }
  }

  private fun uploadChunkToVbo(chunk: VoxelChunk) {
    if (chunk.vboVertexId == 0 || chunk.vboIndexId == 0) {
      val buffers = IntArray(2)
      GLES20.glGenBuffers(2, buffers, 0)
      chunk.vboVertexId = buffers[0]
      chunk.vboIndexId = buffers[1]
    }

    chunk.indexCount = chunkMesher.indexCount
    if (chunk.indexCount == 0) return

    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, chunk.vboVertexId)
    GLES20.glBufferData(
      GLES20.GL_ARRAY_BUFFER,
      chunkMesher.vertexCount * ChunkMesher.BYTES_PER_VERTEX,
      chunkMesher.vertexBuffer,
      GLES20.GL_DYNAMIC_DRAW,
    )

    GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, chunk.vboIndexId)
    GLES20.glBufferData(
      GLES20.GL_ELEMENT_ARRAY_BUFFER,
      chunk.indexCount * 2,
      chunkMesher.indexBuffer,
      GLES20.GL_DYNAMIC_DRAW,
    )

    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
  }

  private fun renderScene() {
    GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

    player.getLookVector(lookVec)
    Matrix.setLookAtM(
      viewMatrix,
      0,
      player.eyeX,
      player.eyeY,
      player.eyeZ,
      player.eyeX + lookVec[0],
      player.eyeY + lookVec[1],
      player.eyeZ + lookVec[2],
      0f,
      1f,
      0f,
    )
    Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, viewMatrix, 0)

    // 1. Draw all active chunk VBOs
    GLES20.glUseProgram(blockProgram)
    GLES20.glUniformMatrix4fv(uBlockMvpLoc, 1, false, mvpMatrix, 0)
    GLES20.glUniform3f(uCameraPosLoc, player.eyeX, player.eyeY, player.eyeZ)
    GLES20.glUniform3f(uFogColorLoc, SKY_R, SKY_G, SKY_B)

    GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, atlasTextureId)
    GLES20.glUniform1i(uTextureLoc, 0)

    GLES20.glEnableVertexAttribArray(aBlockPosLoc)
    GLES20.glEnableVertexAttribArray(aBlockUvLoc)
    GLES20.glEnableVertexAttribArray(aBlockShadeLoc)

    for (i in 0 until ChunkManager.WINDOW_COUNT) {
      val chunk = chunkManager.getSlot(i) ?: continue
      if (chunk.indexCount <= 0 || chunk.vboVertexId == 0 || chunk.vboIndexId == 0) continue

      GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, chunk.vboVertexId)
      GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, chunk.vboIndexId)

      GLES20.glVertexAttribPointer(
        aBlockPosLoc,
        3,
        GLES20.GL_FLOAT,
        false,
        ChunkMesher.BYTES_PER_VERTEX,
        0,
      )
      GLES20.glVertexAttribPointer(
        aBlockUvLoc,
        2,
        GLES20.GL_FLOAT,
        false,
        ChunkMesher.BYTES_PER_VERTEX,
        3 * 4,
      )
      GLES20.glVertexAttribPointer(
        aBlockShadeLoc,
        1,
        GLES20.GL_FLOAT,
        false,
        ChunkMesher.BYTES_PER_VERTEX,
        5 * 4,
      )

      GLES20.glDrawElements(
        GLES20.GL_TRIANGLES,
        chunk.indexCount,
        GLES20.GL_UNSIGNED_SHORT,
        0,
      )
    }

    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    GLES20.glDisableVertexAttribArray(aBlockPosLoc)
    GLES20.glDisableVertexAttribArray(aBlockUvLoc)
    GLES20.glDisableVertexAttribArray(aBlockShadeLoc)

    // 2. Draw wireframe outline around targeted block
    val hit = currentTarget
    if (hit != null) {
      drawSelectionWireframe(hit.blockX, hit.blockY, hit.blockZ)
    }
  }

  private fun drawSelectionWireframe(bx: Int, by: Int, bz: Int) {
    val minX = bx - 0.005f
    val minY = by - 0.005f
    val minZ = bz - 0.005f
    val maxX = bx + 1.005f
    val maxY = by + 1.005f
    val maxZ = bz + 1.005f

    lineBuffer.clear()
    // 12 edges of cube (24 vertices)
    putEdge(minX, minY, minZ, maxX, minY, minZ)
    putEdge(maxX, minY, minZ, maxX, minY, maxZ)
    putEdge(maxX, minY, maxZ, minX, minY, maxZ)
    putEdge(minX, minY, maxZ, minX, minY, minZ)

    putEdge(minX, maxY, minZ, maxX, maxY, minZ)
    putEdge(maxX, maxY, minZ, maxX, maxY, maxZ)
    putEdge(maxX, maxY, maxZ, minX, maxY, maxZ)
    putEdge(minX, maxY, maxZ, minX, maxY, minZ)

    putEdge(minX, minY, minZ, minX, maxY, minZ)
    putEdge(maxX, minY, minZ, maxX, maxY, minZ)
    putEdge(maxX, minY, maxZ, maxX, maxY, maxZ)
    putEdge(minX, minY, maxZ, minX, maxY, maxZ)
    lineBuffer.flip()

    GLES20.glUseProgram(lineProgram)
    GLES20.glUniformMatrix4fv(uLineMvpLoc, 1, false, mvpMatrix, 0)
    GLES20.glUniform4f(uLineColorLoc, 0.08f, 0.08f, 0.08f, 1.0f)
    GLES20.glLineWidth(2.5f)
    GLES20.glEnableVertexAttribArray(aLinePosLoc)
    GLES20.glVertexAttribPointer(aLinePosLoc, 3, GLES20.GL_FLOAT, false, 0, lineBuffer)
    GLES20.glDrawArrays(GLES20.GL_LINES, 0, 24)
    GLES20.glDisableVertexAttribArray(aLinePosLoc)
  }

  private fun putEdge(x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float) {
    lineBuffer.put(x1).put(y1).put(z1)
    lineBuffer.put(x2).put(y2).put(z2)
  }

  private fun emitTelemetryIfDue(now: Long) {
    if (now - lastTelemetryNs < 100_000_000L) return
    lastTelemetryNs = now
    val hit = currentTarget
    onTelemetry(
      HudTelemetry(
        fps = currentFps,
        posX = floor(player.posX).toInt(),
        posY = floor(player.posY).toInt(),
        posZ = floor(player.posZ).toInt(),
        chunkX = chunkManager.centerChunkX,
        chunkZ = chunkManager.centerChunkZ,
        loadedChunks = chunkManager.activeChunkCount,
        hasTarget = hit != null,
        canBreakTarget = hit != null && BlockType.isBreakable(hit.blockId),
      )
    )
  }

  companion object {
    private const val SKY_R = 0.54f
    private const val SKY_G = 0.79f
    private const val SKY_B = 0.96f
  }
}
