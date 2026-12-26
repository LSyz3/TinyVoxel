package com.example

import com.example.game.PlayerPhysics
import com.example.voxel.BlockType
import com.example.voxel.ChunkManager
import com.example.voxel.ChunkMesher
import com.example.voxel.VoxelChunk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoxelEngineTest {

  @Test
  fun chunkManager_keepsOnly3x3WindowAroundPlayer() {
    val manager = ChunkManager(seed = 1234)
    manager.initializeAround(8f, 8f)
    assertEquals(9, manager.activeChunkCount)
    assertEquals(0, manager.centerChunkX)
    assertEquals(0, manager.centerChunkZ)
    assertNotNull(manager.getChunkAt(-1, -1))
    assertNotNull(manager.getChunkAt(1, 1))
    assertNull(manager.getChunkAt(2, 0))

    // Move player into chunk (2, -1)
    manager.updateCenterForPlayer(36f, -4f)
    assertEquals(9, manager.activeChunkCount)
    assertEquals(2, manager.centerChunkX)
    assertEquals(-1, manager.centerChunkZ)
    assertNull(manager.getChunkAt(0, 0))
    assertNotNull(manager.getChunkAt(3, -2))
  }

  @Test
  fun chunkMesher_cullsHiddenInteriorFaces() {
    val manager = ChunkManager(seed = 99)
    val mesher = ChunkMesher()
    val chunk = VoxelChunk(0, 0)

    // Place a solid 3x3x3 cube in the middle of an otherwise empty chunk (y = 5..7, x = 4..6, z = 4..6)
    for (y in 5..7) {
      for (z in 4..6) {
        for (x in 4..6) {
          chunk.setLocal(x, y, z, BlockType.STONE)
        }
      }
    }

    mesher.buildMesh(chunk, manager)

    // Only outer 9*6 = 54 faces should be emitted (not 27*6 = 162)
    assertEquals(54 * 4, mesher.vertexCount)
    assertEquals(54 * 6, mesher.indexCount)
  }

  @Test
  fun playerRaycast_detectsTargetAndNormalForBreakAndPlace() {
    val manager = ChunkManager(seed = 555)
    manager.initializeAround(8f, 8f)

    val player = PlayerPhysics()
    player.posX = 8.5f
    player.posY = 22.0f
    player.posZ = 8.5f
    player.yawDeg = 0f // looking toward -Z
    player.pitchDeg = 0f

    // Place a target stone block directly in front of player eyes at (8, 23, 5)
    assertTrue(manager.setBlock(8, 23, 5, BlockType.STONE))

    val hit = player.raycast(manager)
    assertNotNull(hit)
    assertEquals(8, hit!!.blockX)
    assertEquals(23, hit.blockY)
    assertEquals(5, hit.blockZ)
    assertEquals(0, hit.normalX)
    assertEquals(0, hit.normalY)
    assertEquals(1, hit.normalZ)

    // Placing against the hit face puts a block at (8, 23, 6)
    assertTrue(
      manager.setBlock(
        hit.blockX + hit.normalX,
        hit.blockY + hit.normalY,
        hit.blockZ + hit.normalZ,
        BlockType.BRICK,
      )
    )
    assertEquals(BlockType.BRICK, manager.getBlock(8, 23, 6))
  }
}
