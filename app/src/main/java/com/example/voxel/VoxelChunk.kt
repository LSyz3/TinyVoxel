package com.example.voxel

/**
 * A single 16x32x16 chunk holding only 8,192 bytes of block IDs plus its OpenGL VBO handles.
 * Keeps per-chunk memory under ~8 KB on CPU heap.
 */
class VoxelChunk(var chunkX: Int = 0, var chunkZ: Int = 0) {
  val blocks = ByteArray(SIZE_X * HEIGHT * SIZE_Z)

  var vboVertexId: Int = 0
  var vboIndexId: Int = 0
  var indexCount: Int = 0
  var dirtyMesh: Boolean = true

  fun getLocal(lx: Int, y: Int, lz: Int): Byte {
    if (y < 0 || y >= HEIGHT || lx < 0 || lx >= SIZE_X || lz < 0 || lz >= SIZE_Z) {
      return BlockType.AIR
    }
    return blocks[(y shl 8) or (lz shl 4) or lx]
  }

  fun setLocal(lx: Int, y: Int, lz: Int, blockId: Byte) {
    if (y < 0 || y >= HEIGHT || lx < 0 || lx >= SIZE_X || lz < 0 || lz >= SIZE_Z) return
    blocks[(y shl 8) or (lz shl 4) or lx] = blockId
  }

  companion object {
    const val SIZE_X = 16
    const val SIZE_Z = 16
    const val HEIGHT = 32
  }
}
