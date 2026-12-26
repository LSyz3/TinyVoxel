package com.example.voxel

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer

/**
 * Zero-GC face-culling chunk mesher.
 * Culls all hidden faces adjacent to solid neighbors (including across chunk borders)
 * and reuses a single pair of native direct scratch buffers across all chunk rebuilds.
 */
class ChunkMesher {
  private var maxFaces = INITIAL_FACE_CAPACITY
  private var vertexFloats = FloatArray(maxFaces * 4 * FLOATS_PER_VERTEX)
  private var indexShorts = ShortArray(maxFaces * 6)

  var vertexBuffer: FloatBuffer = allocateFloatBuffer(vertexFloats.size)
    private set

  var indexBuffer: ShortBuffer = allocateShortBuffer(indexShorts.size)
    private set

  var vertexCount: Int = 0
    private set

  var indexCount: Int = 0
    private set

  fun buildMesh(chunk: VoxelChunk, chunkManager: ChunkManager) {
    vertexCount = 0
    indexCount = 0

    val baseX = chunk.chunkX * VoxelChunk.SIZE_X
    val baseZ = chunk.chunkZ * VoxelChunk.SIZE_Z
    var faceCount = 0

    for (y in 0 until VoxelChunk.HEIGHT) {
      for (lz in 0 until VoxelChunk.SIZE_Z) {
        val wz = baseZ + lz
        for (lx in 0 until VoxelChunk.SIZE_X) {
          val blockId = chunk.getLocal(lx, y, lz)
          if (blockId == BlockType.AIR) continue

          val wx = baseX + lx
          val fx = wx.toFloat()
          val fy = y.toFloat()
          val fz = wz.toFloat()

          // +Y (Top face)
          if (y == VoxelChunk.HEIGHT - 1 || chunk.getLocal(lx, y + 1, lz) == BlockType.AIR) {
            if (faceCount >= MAX_SAFE_FACES) break
            faceCount =
              emitQuad(
                faceCount,
                fx, fy + 1f, fz,
                fx, fy + 1f, fz + 1f,
                fx + 1f, fy + 1f, fz + 1f,
                fx + 1f, fy + 1f, fz,
                BlockType.topTile(blockId),
                SHADE_TOP,
              )
          }

          // -Y (Bottom face: skip y == 0 bottom of bedrock world to save triangles)
          if (y > 0 && chunk.getLocal(lx, y - 1, lz) == BlockType.AIR) {
            if (faceCount >= MAX_SAFE_FACES) break
            faceCount =
              emitQuad(
                faceCount,
                fx, fy, fz + 1f,
                fx, fy, fz,
                fx + 1f, fy, fz,
                fx + 1f, fy, fz + 1f,
                BlockType.bottomTile(blockId),
                SHADE_BOTTOM,
              )
          }

          // +Z (Front face)
          if (isNeighborAir(chunk, chunkManager, lx, y, lz + 1, wx, wz + 1)) {
            if (faceCount >= MAX_SAFE_FACES) break
            faceCount =
              emitQuad(
                faceCount,
                fx, fy + 1f, fz + 1f,
                fx, fy, fz + 1f,
                fx + 1f, fy, fz + 1f,
                fx + 1f, fy + 1f, fz + 1f,
                BlockType.sideTile(blockId),
                SHADE_Z,
              )
          }

          // -Z (Back face)
          if (isNeighborAir(chunk, chunkManager, lx, y, lz - 1, wx, wz - 1)) {
            if (faceCount >= MAX_SAFE_FACES) break
            faceCount =
              emitQuad(
                faceCount,
                fx + 1f, fy + 1f, fz,
                fx + 1f, fy, fz,
                fx, fy, fz,
                fx, fy + 1f, fz,
                BlockType.sideTile(blockId),
                SHADE_Z,
              )
          }

          // +X (Right face)
          if (isNeighborAir(chunk, chunkManager, lx + 1, y, lz, wx + 1, wz)) {
            if (faceCount >= MAX_SAFE_FACES) break
            faceCount =
              emitQuad(
                faceCount,
                fx + 1f, fy + 1f, fz + 1f,
                fx + 1f, fy, fz + 1f,
                fx + 1f, fy, fz,
                fx + 1f, fy + 1f, fz,
                BlockType.sideTile(blockId),
                SHADE_X,
              )
          }

          // -X (Left face)
          if (isNeighborAir(chunk, chunkManager, lx - 1, y, lz, wx - 1, wz)) {
            if (faceCount >= MAX_SAFE_FACES) break
            faceCount =
              emitQuad(
                faceCount,
                fx, fy + 1f, fz,
                fx, fy, fz,
                fx, fy, fz + 1f,
                fx, fy + 1f, fz + 1f,
                BlockType.sideTile(blockId),
                SHADE_X,
              )
          }
        }
        if (faceCount >= MAX_SAFE_FACES) break
      }
      if (faceCount >= MAX_SAFE_FACES) break
    }

    vertexCount = faceCount * 4
    indexCount = faceCount * 6

    vertexBuffer.clear()
    vertexBuffer.put(vertexFloats, 0, vertexCount * FLOATS_PER_VERTEX)
    vertexBuffer.flip()

    indexBuffer.clear()
    indexBuffer.put(indexShorts, 0, indexCount)
    indexBuffer.flip()
  }

  private fun isNeighborAir(
    chunk: VoxelChunk,
    chunkManager: ChunkManager,
    nlx: Int,
    ny: Int,
    nlz: Int,
    nwx: Int,
    nwz: Int,
  ): Boolean {
    return if (nlx in 0 until VoxelChunk.SIZE_X && nlz in 0 until VoxelChunk.SIZE_Z) {
      chunk.getLocal(nlx, ny, nlz) == BlockType.AIR
    } else {
      chunkManager.getBlock(nwx, ny, nwz) == BlockType.AIR
    }
  }

  private fun emitQuad(
    faceIndex: Int,
    x0: Float, y0: Float, z0: Float,
    x1: Float, y1: Float, z1: Float,
    x2: Float, y2: Float, z2: Float,
    x3: Float, y3: Float, z3: Float,
    tileIndex: Int,
    shade: Float,
  ): Int {
    if (faceIndex >= maxFaces) {
      growCapacity()
    }

    val col = tileIndex and 3
    val row = (tileIndex ushr 2) and 3
    val uMin = col * TILE_UV_SIZE + UV_EPSILON
    val uMax = (col + 1) * TILE_UV_SIZE - UV_EPSILON
    val vMin = row * TILE_UV_SIZE + UV_EPSILON
    val vMax = (row + 1) * TILE_UV_SIZE - UV_EPSILON

    val baseVertex = faceIndex * 4
    var f = baseVertex * FLOATS_PER_VERTEX

    // v0 (top-left)
    vertexFloats[f++] = x0
    vertexFloats[f++] = y0
    vertexFloats[f++] = z0
    vertexFloats[f++] = uMin
    vertexFloats[f++] = vMin
    vertexFloats[f++] = shade

    // v1 (bottom-left)
    vertexFloats[f++] = x1
    vertexFloats[f++] = y1
    vertexFloats[f++] = z1
    vertexFloats[f++] = uMin
    vertexFloats[f++] = vMax
    vertexFloats[f++] = shade

    // v2 (bottom-right)
    vertexFloats[f++] = x2
    vertexFloats[f++] = y2
    vertexFloats[f++] = z2
    vertexFloats[f++] = uMax
    vertexFloats[f++] = vMax
    vertexFloats[f++] = shade

    // v3 (top-right)
    vertexFloats[f++] = x3
    vertexFloats[f++] = y3
    vertexFloats[f++] = z3
    vertexFloats[f++] = uMax
    vertexFloats[f++] = vMin
    vertexFloats[f] = shade

    var i = faceIndex * 6
    val vBase = baseVertex.toShort()
    indexShorts[i++] = vBase
    indexShorts[i++] = (baseVertex + 1).toShort()
    indexShorts[i++] = (baseVertex + 2).toShort()
    indexShorts[i++] = vBase
    indexShorts[i++] = (baseVertex + 2).toShort()
    indexShorts[i] = (baseVertex + 3).toShort()

    return faceIndex + 1
  }

  private fun growCapacity() {
    val newMax = (maxFaces * 2).coerceAtMost(MAX_SAFE_FACES)
    if (newMax <= maxFaces) return
    maxFaces = newMax
    vertexFloats = vertexFloats.copyOf(maxFaces * 4 * FLOATS_PER_VERTEX)
    indexShorts = indexShorts.copyOf(maxFaces * 6)
    vertexBuffer = allocateFloatBuffer(vertexFloats.size)
    indexBuffer = allocateShortBuffer(indexShorts.size)
  }

  companion object {
    const val FLOATS_PER_VERTEX = 6
    const val BYTES_PER_VERTEX = FLOATS_PER_VERTEX * 4
    private const val INITIAL_FACE_CAPACITY = 4096
    private const val MAX_SAFE_FACES = 16000 // 64,000 vertices < 65,535 UShort limit

    private const val TILE_UV_SIZE = 0.25f // 4x4 atlas
    private const val UV_EPSILON = 0.0015f

    private const val SHADE_TOP = 1.00f
    private const val SHADE_Z = 0.86f
    private const val SHADE_X = 0.74f
    private const val SHADE_BOTTOM = 0.56f

    private fun allocateFloatBuffer(size: Int): FloatBuffer =
      ByteBuffer.allocateDirect(size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

    private fun allocateShortBuffer(size: Int): ShortBuffer =
      ByteBuffer.allocateDirect(size * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
  }
}
