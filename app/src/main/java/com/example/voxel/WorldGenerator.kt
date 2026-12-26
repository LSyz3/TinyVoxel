package com.example.voxel

import kotlin.math.floor

/**
 * Deterministic, zero-allocation procedural terrain & tree generator.
 * Designed for low CPU/RAM devices: evaluates integer-hashed smooth 2D noise.
 */
class WorldGenerator(val seed: Int) {

  fun surfaceHeight(wx: Int, wz: Int): Int {
    val n1 = fbm(wx * 0.045f, wz * 0.045f)
    val n2 = valueNoise(wx * 0.14f + 19.3f, wz * 0.14f - 7.1f)
    val height = 9.0f + n1 * 9.0f + n2 * 2.5f
    return height.toInt().coerceIn(4, VoxelChunk.HEIGHT - 8)
  }

  fun fillChunk(chunk: VoxelChunk, edits: Map<Long, Byte>) {
    val baseX = chunk.chunkX * VoxelChunk.SIZE_X
    val baseZ = chunk.chunkZ * VoxelChunk.SIZE_Z

    // 1. Base terrain columns
    for (lz in 0 until VoxelChunk.SIZE_Z) {
      val wz = baseZ + lz
      for (lx in 0 until VoxelChunk.SIZE_X) {
        val wx = baseX + lx
        val h = surfaceHeight(wx, wz)
        val sandy = h <= 7

        chunk.setLocal(lx, 0, lz, BlockType.BEDROCK)
        for (y in 1 until h - 2) {
          chunk.setLocal(lx, y, lz, BlockType.STONE)
        }
        val subBlock = if (sandy) BlockType.SAND else BlockType.DIRT
        val topBlock = if (sandy) BlockType.SAND else BlockType.GRASS
        for (y in (h - 2).coerceAtLeast(1) until h) {
          chunk.setLocal(lx, y, lz, subBlock)
        }
        chunk.setLocal(lx, h, lz, topBlock)
        for (y in (h + 1) until VoxelChunk.HEIGHT) {
          chunk.setLocal(lx, y, lz, BlockType.AIR)
        }
      }
    }

    // 2. Deterministic trees (checking a 2-block margin so canopies cross chunk seams cleanly)
    for (wz in (baseZ - 2)..(baseZ + VoxelChunk.SIZE_Z + 1)) {
      for (wx in (baseX - 2)..(baseX + VoxelChunk.SIZE_X + 1)) {
        if (!hasTreeAt(wx, wz)) continue
        val h = surfaceHeight(wx, wz)
        if (h <= 7 || h >= VoxelChunk.HEIGHT - 7) continue

        val trunkHeight = 3 + ((hash2D(wx, wz, seed + 91) ushr 3) and 1)
        // Trunk
        for (dy in 1..trunkHeight) {
          setIfInChunk(chunk, baseX, baseZ, wx, h + dy, wz, BlockType.WOOD)
        }
        // Canopy
        val crownBase = h + trunkHeight - 1
        for (dy in 0..2) {
          val radius = if (dy == 2) 1 else 2
          for (dz in -radius..radius) {
            for (dx in -radius..radius) {
              if (dy < 2 && kotlin.math.abs(dx) == 2 && kotlin.math.abs(dz) == 2) continue
              if (dx == 0 && dz == 0 && dy == 0) continue
              val tx = wx + dx
              val ty = crownBase + dy
              val tz = wz + dz
              val lx = tx - baseX
              val lz = tz - baseZ
              if (
                lx in 0 until VoxelChunk.SIZE_X &&
                  lz in 0 until VoxelChunk.SIZE_Z &&
                  ty in 1 until VoxelChunk.HEIGHT
              ) {
                if (chunk.getLocal(lx, ty, lz) == BlockType.AIR) {
                  chunk.setLocal(lx, ty, lz, BlockType.LEAVES)
                }
              }
            }
          }
        }
      }
    }

    // 3. Apply player edits inside this chunk
    if (edits.isNotEmpty()) {
      for (lz in 0 until VoxelChunk.SIZE_Z) {
        val wz = baseZ + lz
        for (lx in 0 until VoxelChunk.SIZE_X) {
          val wx = baseX + lx
          for (y in 0 until VoxelChunk.HEIGHT) {
            val edited = edits[packBlockPos(wx, y, wz)]
            if (edited != null) {
              chunk.setLocal(lx, y, lz, edited)
            }
          }
        }
      }
    }
  }

  private fun setIfInChunk(
    chunk: VoxelChunk,
    baseX: Int,
    baseZ: Int,
    wx: Int,
    wy: Int,
    wz: Int,
    block: Byte,
  ) {
    val lx = wx - baseX
    val lz = wz - baseZ
    if (
      lx in 0 until VoxelChunk.SIZE_X &&
        lz in 0 until VoxelChunk.SIZE_Z &&
        wy in 1 until VoxelChunk.HEIGHT
    ) {
      chunk.setLocal(lx, wy, lz, block)
    }
  }

  private fun hasTreeAt(wx: Int, wz: Int): Boolean {
    // Grid-spaced pseudo-random check so trees don't clump
    if ((wx and 3) != 1 || (wz and 3) != 2) return false
    val h = hash2D(wx, wz, seed + 17)
    return (h and 7) == 0
  }

  private fun fbm(x: Float, z: Float): Float {
    val o1 = valueNoise(x, z) * 0.65f
    val o2 = valueNoise(x * 2.1f + 31.7f, z * 2.1f - 14.2f) * 0.35f
    return o1 + o2
  }

  private fun valueNoise(x: Float, z: Float): Float {
    val ix = floor(x).toInt()
    val iz = floor(z).toInt()
    val fx = x - ix
    val fz = z - iz
    val u = fx * fx * (3f - 2f * fx)
    val v = fz * fz * (3f - 2f * fz)

    val a = hashFloat(ix, iz)
    val b = hashFloat(ix + 1, iz)
    val c = hashFloat(ix, iz + 1)
    val d = hashFloat(ix + 1, iz + 1)

    val x1 = a + (b - a) * u
    val x2 = c + (d - c) * u
    return x1 + (x2 - x1) * v
  }

  private fun hashFloat(x: Int, z: Int): Float {
    val h = hash2D(x, z, seed)
    return (h and 0xFFFF) / 65535.0f
  }

  private fun hash2D(x: Int, z: Int, s: Int): Int {
    var h = x * 374761393 + z * 668265263 + s * 1442695041
    h = (h xor (h ushr 13)) * 1274126177
    return h xor (h ushr 16)
  }

  companion object {
    fun packBlockPos(wx: Int, wy: Int, wz: Int): Long {
      val px = (wx.toLong() and 0xFFFFFFL) shl 40
      val py = (wy.toLong() and 0xFFL) shl 32
      val pz = wz.toLong() and 0xFFFFFFFFL
      return px or py or pz
    }
  }
}
