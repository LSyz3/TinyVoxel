package com.example.voxel

import androidx.annotation.StringRes
import com.example.R

/**
 * Ultra-compact block definitions stored as single Bytes inside chunks.
 * Texture tile indices map into a 4x4 (16-tile) 64x64 texture atlas.
 */
object BlockType {
  const val AIR: Byte = 0
  const val GRASS: Byte = 1
  const val DIRT: Byte = 2
  const val STONE: Byte = 3
  const val WOOD: Byte = 4
  const val PLANKS: Byte = 5
  const val LEAVES: Byte = 6
  const val SAND: Byte = 7
  const val BRICK: Byte = 8
  const val BEDROCK: Byte = 9

  // Atlas tile indices (4x4 grid, 0..15)
  const val TILE_GRASS_TOP = 0
  const val TILE_GRASS_SIDE = 1
  const val TILE_DIRT = 2
  const val TILE_STONE = 3
  const val TILE_WOOD_SIDE = 4
  const val TILE_WOOD_TOP = 5
  const val TILE_LEAVES = 6
  const val TILE_SAND = 7
  const val TILE_BRICK = 8
  const val TILE_PLANKS = 9
  const val TILE_BEDROCK = 10

  data class PlaceableBlock(
    val id: Byte,
    @param:StringRes val nameRes: Int,
    val swatchArgb: Int,
    val accentArgb: Int,
  )

  val HOTBAR_BLOCKS: List<PlaceableBlock> =
    listOf(
      PlaceableBlock(GRASS, R.string.block_grass, 0xFF56B349.toInt(), 0xFF7B5434.toInt()),
      PlaceableBlock(DIRT, R.string.block_dirt, 0xFF835838.toInt(), 0xFF613E25.toInt()),
      PlaceableBlock(STONE, R.string.block_stone, 0xFF8A8F98.toInt(), 0xFF676B73.toInt()),
      PlaceableBlock(WOOD, R.string.block_wood, 0xFF6E4B2E.toInt(), 0xFFB89262.toInt()),
      PlaceableBlock(PLANKS, R.string.block_planks, 0xFFC5965C.toInt(), 0xFF9C7240.toInt()),
      PlaceableBlock(LEAVES, R.string.block_leaves, 0xFF3E8E3B.toInt(), 0xFF286327.toInt()),
      PlaceableBlock(SAND, R.string.block_sand, 0xFFE3D08F.toInt(), 0xFFC9B472.toInt()),
      PlaceableBlock(BRICK, R.string.block_brick, 0xFFB85A46.toInt(), 0xFF8C3E2E.toInt()),
    )

  fun isSolid(blockId: Byte): Boolean = blockId != AIR

  fun isBreakable(blockId: Byte): Boolean = blockId != AIR && blockId != BEDROCK

  fun topTile(blockId: Byte): Int =
    when (blockId) {
      GRASS -> TILE_GRASS_TOP
      DIRT -> TILE_DIRT
      STONE -> TILE_STONE
      WOOD -> TILE_WOOD_TOP
      PLANKS -> TILE_PLANKS
      LEAVES -> TILE_LEAVES
      SAND -> TILE_SAND
      BRICK -> TILE_BRICK
      BEDROCK -> TILE_BEDROCK
      else -> TILE_DIRT
    }

  fun sideTile(blockId: Byte): Int =
    when (blockId) {
      GRASS -> TILE_GRASS_SIDE
      DIRT -> TILE_DIRT
      STONE -> TILE_STONE
      WOOD -> TILE_WOOD_SIDE
      PLANKS -> TILE_PLANKS
      LEAVES -> TILE_LEAVES
      SAND -> TILE_SAND
      BRICK -> TILE_BRICK
      BEDROCK -> TILE_BEDROCK
      else -> TILE_DIRT
    }

  fun bottomTile(blockId: Byte): Int =
    when (blockId) {
      GRASS -> TILE_DIRT
      WOOD -> TILE_WOOD_TOP
      else -> sideTile(blockId)
    }
}
