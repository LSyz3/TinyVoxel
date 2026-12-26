package com.example.game

import com.example.voxel.BlockType
import com.example.voxel.ChunkManager
import com.example.voxel.VoxelChunk
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

data class RaycastHit(
  val blockX: Int,
  val blockY: Int,
  val blockZ: Int,
  val normalX: Int,
  val normalY: Int,
  val normalZ: Int,
  val blockId: Byte,
)

/**
 * Lightweight AABB player controller and exact Amanatides-Woo 3D DDA voxel raycaster.
 */
class PlayerPhysics {
  var posX = 8.5f
  var posY = 20.0f
  var posZ = 8.5f
  var velY = 0.0f
  var onGround = false

  var yawDeg = 45.0f
  var pitchDeg = -18.0f

  val eyeX: Float
    get() = posX

  val eyeY: Float
    get() = posY + EYE_HEIGHT

  val eyeZ: Float
    get() = posZ

  fun spawnAt(x: Float, z: Float, chunkManager: ChunkManager) {
    posX = x
    posZ = z
    velY = 0f
    onGround = false
    val wx = floor(x).toInt()
    val wz = floor(z).toInt()
    var topSolid = 10
    for (y in VoxelChunk.HEIGHT - 1 downTo 0) {
      if (BlockType.isSolid(chunkManager.getBlock(wx, y, wz))) {
        topSolid = y
        break
      }
    }
    posY = (topSolid + 1).toFloat() + 0.05f
  }

  fun rotateCamera(deltaYaw: Float, deltaPitch: Float) {
    yawDeg = (yawDeg + deltaYaw) % 360f
    pitchDeg = (pitchDeg + deltaPitch).coerceIn(-84f, 84f)
  }

  fun jump() {
    if (onGround) {
      velY = JUMP_VELOCITY
      onGround = false
    }
  }

  private val lookDir = FloatArray(3)

  fun step(dt: Float, moveForward: Float, moveRight: Float, chunkManager: ChunkManager) {
    val yawRad = Math.toRadians(yawDeg.toDouble())
    val sinYaw = sin(yawRad).toFloat()
    val cosYaw = cos(yawRad).toFloat()

    // Forward vector in XZ plane: (sinYaw, -cosYaw) when yaw=0 looks toward -Z
    val fwdX = sinYaw
    val fwdZ = -cosYaw
    val rightX = cosYaw
    val rightZ = sinYaw

    var wishX = fwdX * moveForward + rightX * moveRight
    var wishZ = fwdZ * moveForward + rightZ * moveRight
    val len = sqrt(wishX * wishX + wishZ * wishZ)
    if (len > 1f) {
      wishX /= len
      wishZ /= len
    }

    val dx = wishX * MOVE_SPEED * dt
    val dz = wishZ * MOVE_SPEED * dt

    // Move X with AABB collision
    if (dx != 0f) {
      val nextX = posX + dx
      if (!collides(nextX, posY, posZ, chunkManager)) {
        posX = nextX
      }
    }

    // Move Z with AABB collision
    if (dz != 0f) {
      val nextZ = posZ + dz
      if (!collides(posX, posY, nextZ, chunkManager)) {
        posZ = nextZ
      }
    }

    // Gravity + Y movement
    velY = (velY - GRAVITY * dt).coerceAtLeast(-MAX_FALL_SPEED)
    val dy = velY * dt
    val nextY = posY + dy
    if (!collides(posX, nextY, posZ, chunkManager)) {
      posY = nextY
      onGround = false
    } else {
      if (velY < 0f) {
        onGround = true
        // Snap cleanly onto top face of the solid block beneath nextY
        posY = floor(nextY) + 1.001f
      }
      velY = 0f
    }

    // Safety recovery if player somehow falls below bedrock
    if (posY < -4f) {
      spawnAt(posX, posZ, chunkManager)
    }
  }

  fun wouldOverlapBlock(bx: Int, by: Int, bz: Int): Boolean {
    val pMinX = posX - HALF_WIDTH
    val pMaxX = posX + HALF_WIDTH
    val pMinY = posY
    val pMaxY = posY + PLAYER_HEIGHT
    val pMinZ = posZ - HALF_WIDTH
    val pMaxZ = posZ + HALF_WIDTH

    return pMaxX > bx &&
      pMinX < bx + 1f &&
      pMaxY > by &&
      pMinY < by + 1f &&
      pMaxZ > bz &&
      pMinZ < bz + 1f
  }

  private fun collides(cx: Float, feetY: Float, cz: Float, chunkManager: ChunkManager): Boolean {
    val minX = floor(cx - HALF_WIDTH).toInt()
    val maxX = floor(cx + HALF_WIDTH).toInt()
    val minY = floor(feetY).toInt()
    val maxY = floor(feetY + PLAYER_HEIGHT - 0.01f).toInt()
    val minZ = floor(cz - HALF_WIDTH).toInt()
    val maxZ = floor(cz + HALF_WIDTH).toInt()

    for (y in minY..maxY) {
      for (z in minZ..maxZ) {
        for (x in minX..maxX) {
          if (BlockType.isSolid(chunkManager.getBlock(x, y, z))) {
            return true
          }
        }
      }
    }
    return false
  }

  fun getLookVector(out: FloatArray) {
    val yawRad = Math.toRadians(yawDeg.toDouble())
    val pitchRad = Math.toRadians(pitchDeg.toDouble())
    val cosPitch = cos(pitchRad)
    out[0] = (sin(yawRad) * cosPitch).toFloat()
    out[1] = sin(pitchRad).toFloat()
    out[2] = (-cos(yawRad) * cosPitch).toFloat()
  }

  fun raycast(chunkManager: ChunkManager, maxDistance: Float = REACH_DISTANCE): RaycastHit? {
    getLookVector(lookDir)
    val ox = eyeX
    val oy = eyeY
    val oz = eyeZ
    val dx = lookDir[0]
    val dy = lookDir[1]
    val dz = lookDir[2]

    var vx = floor(ox).toInt()
    var vy = floor(oy).toInt()
    var vz = floor(oz).toInt()

    val stepX = if (dx > 0f) 1 else if (dx < 0f) -1 else 0
    val stepY = if (dy > 0f) 1 else if (dy < 0f) -1 else 0
    val stepZ = if (dz > 0f) 1 else if (dz < 0f) -1 else 0

    val tDeltaX = if (dx == 0f) Float.MAX_VALUE else abs(1f / dx)
    val tDeltaY = if (dy == 0f) Float.MAX_VALUE else abs(1f / dy)
    val tDeltaZ = if (dz == 0f) Float.MAX_VALUE else abs(1f / dz)

    var tMaxX =
      if (dx > 0f) ((vx + 1f - ox) * tDeltaX) else if (dx < 0f) ((ox - vx) * tDeltaX) else Float.MAX_VALUE
    var tMaxY =
      if (dy > 0f) ((vy + 1f - oy) * tDeltaY) else if (dy < 0f) ((oy - vy) * tDeltaY) else Float.MAX_VALUE
    var tMaxZ =
      if (dz > 0f) ((vz + 1f - oz) * tDeltaZ) else if (dz < 0f) ((oz - vz) * tDeltaZ) else Float.MAX_VALUE

    var nx = 0
    var ny = 0
    var nz = 0
    var dist = 0f

    while (dist <= maxDistance) {
      if (vy in 0 until VoxelChunk.HEIGHT) {
        val b = chunkManager.getBlock(vx, vy, vz)
        if (BlockType.isSolid(b)) {
          return RaycastHit(vx, vy, vz, nx, ny, nz, b)
        }
      }

      if (tMaxX < tMaxY && tMaxX < tMaxZ) {
        dist = tMaxX
        tMaxX += tDeltaX
        vx += stepX
        nx = -stepX
        ny = 0
        nz = 0
      } else if (tMaxY < tMaxZ) {
        dist = tMaxY
        tMaxY += tDeltaY
        vy += stepY
        nx = 0
        ny = -stepY
        nz = 0
      } else {
        dist = tMaxZ
        tMaxZ += tDeltaZ
        vz += stepZ
        nx = 0
        ny = 0
        nz = -stepZ
      }
    }
    return null
  }

  companion object {
    const val HALF_WIDTH = 0.28f
    const val PLAYER_HEIGHT = 1.75f
    const val EYE_HEIGHT = 1.54f
    const val MOVE_SPEED = 4.8f
    const val GRAVITY = 21.0f
    const val JUMP_VELOCITY = 7.4f
    const val MAX_FALL_SPEED = 24.0f
    const val REACH_DISTANCE = 5.5f
  }
}
