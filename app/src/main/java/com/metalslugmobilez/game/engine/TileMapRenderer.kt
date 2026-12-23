package com.metalslugmobilez.game.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import kotlin.math.ceil
import kotlin.math.floor

class TileMapData(
    val widthTiles: Int,
    val heightTiles: Int,
    val layer0: IntArray,
    val layer1: IntArray
)

class TileMapRenderer(
    private val context: Context,
    private val spriteManager: SpriteManager
) {
    private val mapCache = mutableMapOf<String, TileMapData?>()
    private val pixelPaint = Paint().apply {
        isFilterBitmap = false
        isAntiAlias = false
    }
    private val srcRect = Rect()
    private val dstRect = RectF()

    fun loadMap(assetPath: String): TileMapData? {
        if (assetPath.isBlank()) return null
        if (mapCache.containsKey(assetPath)) return mapCache[assetPath]

        val parsed = try {
            val bytes = context.assets.open(assetPath).use { it.readBytes() }
            if (bytes.size < 16) return null
            val w = ((bytes[4].toInt() and 0xFF) shl 8) or (bytes[5].toInt() and 0xFF)
            val h = ((bytes[8].toInt() and 0xFF) shl 8) or (bytes[9].toInt() and 0xFF)
            val total = w * h
            val layer0 = IntArray(total)
            val layer1 = IntArray(total)

            // 11-byte header + 4 bytes per cell (byte 0 = bg tile, byte 2 = fg tile)
            for (i in 0 until total) {
                val off = 11 + i * 4
                if (off + 2 < bytes.size) {
                    layer0[i] = bytes[off].toInt() and 0xFF
                    layer1[i] = bytes[off + 2].toInt() and 0xFF
                }
            }
            TileMapData(w, h, layer0, layer1)
        } catch (_: Exception) {
            null
        }
        mapCache[assetPath] = parsed
        return parsed
    }

    fun draw(
        canvas: Canvas,
        mapAssetPath: String,
        tileSetAssetPath: String,
        cameraX: Float,
        virtualW: Float,
        virtualH: Float
    ): Boolean {
        val map = loadMap(mapAssetPath) ?: return false
        val chip: Bitmap = spriteManager.getBitmap(tileSetAssetPath) ?: return false

        val tilesPerRow = (chip.width / 32).coerceAtLeast(1)
        val tileDrawSize = virtualH / map.heightTiles.toFloat()

        // Skip col 0 (1-tile wrap artifact in source binary) by starting map index at col + 1
        val startCol = floor(cameraX / tileDrawSize).toInt().coerceAtLeast(0)
        val endCol = ceil((cameraX + virtualW) / tileDrawSize).toInt().coerceAtMost(map.widthTiles - 2)

        for (row in 0 until map.heightTiles) {
            val top = row * tileDrawSize
            val bottom = top + tileDrawSize + 0.5f
            val rowOffset = row * map.widthTiles

            for (col in startCol..endCol) {
                val idx = rowOffset + (col + 1)
                val left = col * tileDrawSize - cameraX
                val right = left + tileDrawSize + 0.5f

                val t0 = map.layer0[idx]
                if (t0 > 0) {
                    drawTile(canvas, chip, t0, tilesPerRow, left, top, right, bottom)
                }
                val t1 = map.layer1[idx]
                if (t1 > 0) {
                    drawTile(canvas, chip, t1, tilesPerRow, left, top, right, bottom)
                }
            }
        }
        return true
    }

    private fun drawTile(
        canvas: Canvas,
        chip: Bitmap,
        tileId: Int,
        tilesPerRow: Int,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float
    ) {
        val sx = (tileId % tilesPerRow) * 32
        val sy = (tileId / tilesPerRow) * 32
        if (sx + 32 > chip.width || sy + 32 > chip.height) return
        srcRect.set(sx, sy, sx + 32, sy + 32)
        dstRect.set(left, top, right, bottom)
        canvas.drawBitmap(chip, srcRect, dstRect, pixelPaint)
    }
}
