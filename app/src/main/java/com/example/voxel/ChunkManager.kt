package com.example.voxel

import kotlin.math.floor

/**
 * Keeps ONLY a 3x3 grid of chunks (9 chunks = ~72 KB block data) active in memory around the player.
 * When the player crosses a chunk boundary, out-of-range chunks are immediately recycled in-place
 * with zero chunk object allocations.
 */
class ChunkManager(seed: Int = DEFAULT_SEED) {
  var generator = WorldGenerator(seed)
    private set

  // Fixed 3x3 ring slots indexed by (dx + 1) * 3 + (dz + 1)
  private val activeSlots = Array<VoxelChunk?>(WINDOW_COUNT) { null }
  private val recyclePool = ArrayList<VoxelChunk>(WINDOW_COUNT)

  // Sparse player edit overrides so placed/broken blocks persist even if player walks out and back
  private val edits = HashMap<Long, Byte>(256)

  var centerChunkX: Int = Int.MIN_VALUE
    private set

  var centerChunkZ: Int = Int.MIN_VALUE
    private set

  val activeChunkCount: Int
    get() {
      var count = 0
      for (i in 0 until WINDOW_COUNT) {
        if (activeSlots[i] != null) count++
      }
      return count
    }

  fun initializeAround(wx: Float, wz: Float) {
    centerChunkX = Int.MIN_VALUE
    centerChunkZ = Int.MIN_VALUE
    updateCenterForPlayer(wx, wz)
  }

  fun resetWorld(newSeed: Int, spawnX: Float, spawnZ: Float) {
    edits.clear()
    generator = WorldGenerator(newSeed)
    for (i in 0 until WINDOW_COUNT) {
      activeSlots[i]?.let { chunk ->
        chunk.dirtyMesh = true
        recyclePool.add(chunk)
      }
      activeSlots[i] = null
    }
    centerChunkX = Int.MIN_VALUE
    centerChunkZ = Int.MIN_VALUE
    updateCenterForPlayer(spawnX, spawnZ)
  }

  /**
   * Returns true if the 3x3 window shifted to a new center chunk.
   */
  fun updateCenterForPlayer(wx: Float, wz: Float): Boolean {
    val playerCX = worldToChunk(wx)
    val playerCZ = worldToChunk(wz)
    if (playerCX == centerChunkX && playerCZ == centerChunkZ) return false

    centerChunkX = playerCX
    centerChunkZ = playerCZ

    // Move surviving chunks into a temporary 3x3 arrangement and recycle out-of-range ones
    val nextSlots = arrayOfNulls<VoxelChunk>(WINDOW_COUNT)
    for (i in 0 until WINDOW_COUNT) {
      val chunk = activeSlots[i] ?: continue
      val dx = chunk.chunkX - playerCX
      val dz = chunk.chunkZ - playerCZ
      if (dx in -RADIUS..RADIUS && dz in -RADIUS..RADIUS) {
        nextSlots[(dx + RADIUS) * GRID_DIM + (dz + RADIUS)] = chunk
      } else {
        recyclePool.add(chunk)
      }
      activeSlots[i] = null
    }

    var shiftedAny = false
    for (dx in -RADIUS..RADIUS) {
      for (dz in -RADIUS..RADIUS) {
        val idx = (dx + RADIUS) * GRID_DIM + (dz + RADIUS)
        var chunk = nextSlots[idx]
        if (chunk == null) {
          val cx = playerCX + dx
          val cz = playerCZ + dz
          chunk =
            if (recyclePool.isNotEmpty()) {
              recyclePool.removeAt(recyclePool.lastIndex).apply {
                chunkX = cx
                chunkZ = cz
              }
            } else {
              VoxelChunk(cx, cz)
            }
          generator.fillChunk(chunk, edits)
          chunk.dirtyMesh = true
          nextSlots[idx] = chunk
          shiftedAny = true
        }
        activeSlots[idx] = chunk
      }
    }

    // Mark border neighbors dirty when window shifts so cross-chunk face culling stays exact
    if (shiftedAny) {
      for (i in 0 until WINDOW_COUNT) {
        activeSlots[i]?.dirtyMesh = true
      }
    }
    return true
  }

  fun getChunkAt(cx: Int, cz: Int): VoxelChunk? {
    val dx = cx - centerChunkX
    val dz = cz - centerChunkZ
    if (dx !in -RADIUS..RADIUS || dz !in -RADIUS..RADIUS) return null
    return activeSlots[(dx + RADIUS) * GRID_DIM + (dz + RADIUS)]
  }

  fun getSlot(index: Int): VoxelChunk? = activeSlots[index]

  fun getBlock(wx: Int, wy: Int, wz: Int): Byte {
    if (wy < 0 || wy >= VoxelChunk.HEIGHT) return BlockType.AIR
    val cx = floorDiv16(wx)
    val cz = floorDiv16(wz)
    val chunk = getChunkAt(cx, cz) ?: return BlockType.AIR
    val lx = wx - (cx shl 4)
    val lz = wz - (cz shl 4)
    return chunk.getLocal(lx, wy, lz)
  }

  fun setBlock(wx: Int, wy: Int, wz: Int, blockId: Byte): Boolean {
    if (wy <= 0 || wy >= VoxelChunk.HEIGHT) return false
    val cx = floorDiv16(wx)
    val cz = floorDiv16(wz)
    val chunk = getChunkAt(cx, cz) ?: return false
    val lx = wx - (cx shl 4)
    val lz = wz - (cz shl 4)

    val current = chunk.getLocal(lx, wy, lz)
    if (current == blockId) return false
    if (current == BlockType.BEDROCK) return false

    chunk.setLocal(lx, wy, lz, blockId)
    chunk.dirtyMesh = true
    edits[WorldGenerator.packBlockPos(wx, wy, wz)] = blockId

    // If block is on a chunk edge, also re-mesh the neighboring loaded chunk for face culling
    if (lx == 0) getChunkAt(cx - 1, cz)?.dirtyMesh = true
    if (lx == VoxelChunk.SIZE_X - 1) getChunkAt(cx + 1, cz)?.dirtyMesh = true
    if (lz == 0) getChunkAt(cx, cz - 1)?.dirtyMesh = true
    if (lz == VoxelChunk.SIZE_Z - 1) getChunkAt(cx, cz + 1)?.dirtyMesh = true

    return true
  }

  fun getRecycledChunks(): List<VoxelChunk> = recyclePool

  companion object {
    const val RADIUS = 1
    const val GRID_DIM = 3
    const val WINDOW_COUNT = GRID_DIM * GRID_DIM
    const val DEFAULT_SEED = 421337

    fun worldToChunk(coord: Float): Int = floor(coord / 16.0f).toInt()

    fun floorDiv16(v: Int): Int = if (v >= 0) v shr 4 else ((v - 15) shr 4)
  }
}
