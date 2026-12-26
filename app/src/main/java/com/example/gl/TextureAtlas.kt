package com.example.gl

import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLUtils
import com.example.voxel.BlockType

/**
 * Generates ONE tiny 64x64 (4x4 tiles of 16x16 px = ~16 KB GPU memory) procedural pixel-art
 * texture atlas using GL_NEAREST crisp filtering and immediately recycles the temporary Bitmap.
 */
object TextureAtlas {
  private const val TILE_PX = 16
  private const val GRID = 4
  private const val ATLAS_PX = TILE_PX * GRID // 64x64

  fun createTexture(): Int {
    val pixels = IntArray(ATLAS_PX * ATLAS_PX)

    drawTile(pixels, BlockType.TILE_GRASS_TOP) { x, y ->
      val n = noise(x, y, 1)
      when {
        n < 2 -> 0xFF4CA840.toInt()
        n < 5 -> 0xFF5BB94C.toInt()
        n < 7 -> 0xFF69C658.toInt()
        else -> 0xFF459A3B.toInt()
      }
    }

    drawTile(pixels, BlockType.TILE_GRASS_SIDE) { x, y ->
      val rim = 3 + (noise(x, 0, 2) and 1)
      if (y < rim) {
        if ((noise(x, y, 3) and 1) == 0) 0xFF58B84A.toInt() else 0xFF489E3C.toInt()
      } else {
        dirtColor(x, y)
      }
    }

    drawTile(pixels, BlockType.TILE_DIRT) { x, y -> dirtColor(x, y) }

    drawTile(pixels, BlockType.TILE_STONE) { x, y ->
      val n = noise(x, y, 4)
      when {
        n == 0 -> 0xFF6D727B.toInt()
        n < 3 -> 0xFF838892.toInt()
        n < 6 -> 0xFF9398A1.toInt()
        else -> 0xFFA2A7B0.toInt()
      }
    }

    drawTile(pixels, BlockType.TILE_WOOD_SIDE) { x, y ->
      val stripe = (x + (noise(x, y, 5) and 1)) % 3
      when (stripe) {
        0 -> 0xFF593B22.toInt()
        1 -> 0xFF6E4B2E.toInt()
        else -> 0xFF7D5736.toInt()
      }
    }

    drawTile(pixels, BlockType.TILE_WOOD_TOP) { x, y ->
      val dx = kotlin.math.abs(x - 7)
      val dy = kotlin.math.abs(y - 7)
      val ring = maxOf(dx, dy)
      when {
        ring == 7 -> 0xFF5A3B22.toInt()
        ring % 2 == 0 -> 0xFFC59F6B.toInt()
        else -> 0xFFA8804D.toInt()
      }
    }

    drawTile(pixels, BlockType.TILE_LEAVES) { x, y ->
      val n = noise(x, y, 6)
      when {
        n < 2 -> 0xFF285E27.toInt()
        n < 5 -> 0xFF397E36.toInt()
        n < 7 -> 0xFF479443.toInt()
        else -> 0xFF2E6B2C.toInt()
      }
    }

    drawTile(pixels, BlockType.TILE_SAND) { x, y ->
      val n = noise(x, y, 7)
      when {
        n < 2 -> 0xFFD4C181.toInt()
        n < 6 -> 0xFFE3D08F.toInt()
        else -> 0xFFEDE0A4.toInt()
      }
    }

    drawTile(pixels, BlockType.TILE_BRICK) { x, y ->
      val row = y / 4
      val isMortarH = y % 4 == 0
      val offset = if (row % 2 == 0) 0 else 4
      val isMortarV = (x + offset) % 8 == 0
      if (isMortarH || isMortarV) {
        0xFFD2CCC4.toInt()
      } else {
        if ((noise(x, y, 8) and 1) == 0) 0xFFB85A46.toInt() else 0xFFA44B38.toInt()
      }
    }

    drawTile(pixels, BlockType.TILE_PLANKS) { x, y ->
      val isSeam = y % 4 == 0 || (x == 0 && (y / 4) % 2 == 0) || (x == 8 && (y / 4) % 2 == 1)
      if (isSeam) {
        0xFF8C6335.toInt()
      } else {
        if ((noise(x, y, 9) and 3) == 0) 0xFFB8884E.toInt() else 0xFFC7975D.toInt()
      }
    }

    drawTile(pixels, BlockType.TILE_BEDROCK) { x, y ->
      val n = noise(x, y, 10)
      when {
        n < 2 -> 0xFF24262A.toInt()
        n < 5 -> 0xFF393C42.toInt()
        else -> 0xFF4D5159.toInt()
      }
    }

    val bitmap = Bitmap.createBitmap(ATLAS_PX, ATLAS_PX, Bitmap.Config.ARGB_8888)
    bitmap.setPixels(pixels, 0, ATLAS_PX, 0, 0, ATLAS_PX, ATLAS_PX)

    val textureIds = IntArray(1)
    GLES20.glGenTextures(1, textureIds, 0)
    val texId = textureIds[0]
    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
    bitmap.recycle()

    return texId
  }

  private inline fun drawTile(pixels: IntArray, tileIndex: Int, colorAt: (Int, Int) -> Int) {
    val startX = (tileIndex and 3) * TILE_PX
    val startY = ((tileIndex ushr 2) and 3) * TILE_PX
    for (y in 0 until TILE_PX) {
      for (x in 0 until TILE_PX) {
        pixels[(startY + y) * ATLAS_PX + (startX + x)] = colorAt(x, y)
      }
    }
  }

  private fun dirtColor(x: Int, y: Int): Int {
    val n = noise(x, y, 11)
    return when {
      n == 0 -> 0xFF664229.toInt()
      n < 4 -> 0xFF7D5335.toInt()
      n < 7 -> 0xFF8C603F.toInt()
      else -> 0xFF996C4A.toInt()
    }
  }

  private fun noise(x: Int, y: Int, salt: Int): Int {
    var h = x * 374761393 + y * 668265263 + salt * 982451653
    h = (h xor (h ushr 13)) * 1274126177
    return (h ushr 24) and 7
  }
}
