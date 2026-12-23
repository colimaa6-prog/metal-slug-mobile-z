package com.metalslugmobilez.game.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import com.metalslugmobilez.game.model.AnimationDef
import kotlin.math.min

class SpriteManager(private val context: Context) {

    private val cache = mutableMapOf<String, Bitmap?>()
    private val pixelPaint = Paint().apply {
        isFilterBitmap = false
        isAntiAlias = false
    }
    private val smoothPaint = Paint().apply {
        isFilterBitmap = true
        isAntiAlias = true
    }

    fun getBitmap(assetPath: String): Bitmap? {
        if (assetPath.isBlank()) return null
        if (cache.containsKey(assetPath)) return cache[assetPath]

        val bmp = try {
            context.assets.open(assetPath).use { stream ->
                val opts = BitmapFactory.Options().apply {
                    inScaled = false
                }
                BitmapFactory.decodeStream(stream, null, opts)
            }
        } catch (_: Exception) {
            null
        }
        cache[assetPath] = bmp
        return bmp
    }

    fun getPortraitBitmap(assetPath: String, maxDim: Int = 320): Bitmap? {
        if (assetPath.isBlank()) return null
        val key = "portrait:$assetPath"
        if (cache.containsKey(key)) return cache[key]

        val bmp = try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.assets.open(assetPath).use { BitmapFactory.decodeStream(it, null, bounds) }

            var sample = 1
            while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
                sample *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inScaled = false
                inSampleSize = sample
            }
            context.assets.open(assetPath).use { BitmapFactory.decodeStream(it, null, opts) }
        } catch (_: Exception) {
            null
        }
        cache[key] = bmp
        return bmp
    }

    fun drawPortrait(canvas: Canvas, assetPath: String, dest: RectF): Boolean {
        val bmp = getPortraitBitmap(assetPath) ?: return false
        val src = Rect(0, 0, bmp.width, bmp.height)

        // Preserve portrait aspect ratio (fit inside dest)
        val scale = min(dest.width() / bmp.width.toFloat(), dest.height() / bmp.height.toFloat())
        val drawW = bmp.width * scale
        val drawH = bmp.height * scale
        val left = dest.centerX() - drawW / 2f
        val top = dest.bottom - drawH
        val fitDest = RectF(left, top, left + drawW, top + drawH)

        // Pixel-art portraits (<= 256px) use crisp nearest-neighbor; high-res portraits use smooth scaling
        val paint = if (bmp.width <= 256 && bmp.height <= 256) pixelPaint else smoothPaint
        canvas.drawBitmap(bmp, src, fitDest, paint)
        return true
    }

    fun drawAnimationFrame(
        canvas: Canvas,
        assetPath: String,
        anim: AnimationDef?,
        animTimeSec: Float,
        dest: RectF,
        facingRight: Boolean
    ): Boolean {
        val sheet = getBitmap(assetPath) ?: return false
        if (anim == null || anim.frames.isEmpty()) return false

        val frameIndex = computeFrameIndex(anim, animTimeSec)
        val srcRect = anim.frames[frameIndex].toRect()

        if (srcRect.left < 0 || srcRect.top < 0 ||
            srcRect.right > sheet.width || srcRect.bottom > sheet.height
        ) {
            return false
        }

        drawBitmapFlipped(canvas, sheet, srcRect, dest, facingRight)
        return true
    }

    fun computeReferenceScale(
        refAnim: AnimationDef?,
        targetWidth: Float,
        targetHeight: Float,
        overrideScale: Float = 0f
    ): Float {
        if (overrideScale > 0f) return overrideScale
        val ref = refAnim?.frames?.firstOrNull() ?: return 1f
        if (ref.w <= 0 || ref.h <= 0) return 1f
        return min(targetWidth / ref.w.toFloat(), targetHeight / ref.h.toFloat())
    }

    fun drawAnimationFrameFitBottom(
        canvas: Canvas,
        assetPath: String,
        anim: AnimationDef?,
        animTimeSec: Float,
        bounds: RectF,
        facingRight: Boolean,
        fixedPixelScale: Float = 0f
    ): Boolean {
        val sheet = getBitmap(assetPath) ?: return false
        if (anim == null || anim.frames.isEmpty()) return false

        val frameIndex = computeFrameIndex(anim, animTimeSec)
        val frame = anim.frames[frameIndex]
        val srcRect = frame.toRect()

        if (srcRect.left < 0 || srcRect.top < 0 ||
            srcRect.right > sheet.width || srcRect.bottom > sheet.height
        ) {
            return false
        }

        // Use constant pixelScale when provided so frame size changes never cause scale jitter
        val scale = if (fixedPixelScale > 0f) {
            fixedPixelScale
        } else {
            min(bounds.width() / frame.w.toFloat(), bounds.height() / frame.h.toFloat())
        }
        val drawW = frame.w * scale
        val drawH = frame.h * scale
        val offsetX = (if (facingRight) frame.ox else -frame.ox) * scale
        val offsetY = frame.oy * scale
        val dest = RectF(
            bounds.centerX() - drawW / 2f + offsetX,
            bounds.bottom - drawH + offsetY,
            bounds.centerX() + drawW / 2f + offsetX,
            bounds.bottom + offsetY
        )
        drawBitmapFlipped(canvas, sheet, srcRect, dest, facingRight)
        return true
    }

    fun drawAnimationFrameBottomAnchored(
        canvas: Canvas,
        assetPath: String,
        anim: AnimationDef?,
        animTimeSec: Float,
        centerX: Float,
        bottomY: Float,
        pixelScale: Float,
        facingRight: Boolean
    ): Boolean {
        val sheet = getBitmap(assetPath) ?: return false
        if (anim == null || anim.frames.isEmpty()) return false

        val frameIndex = computeFrameIndex(anim, animTimeSec)
        val frame = anim.frames[frameIndex]
        val srcRect = frame.toRect()

        if (srcRect.left < 0 || srcRect.top < 0 ||
            srcRect.right > sheet.width || srcRect.bottom > sheet.height
        ) {
            return false
        }

        val drawW = frame.w * pixelScale
        val drawH = frame.h * pixelScale
        val offsetX = (if (facingRight) frame.ox else -frame.ox) * pixelScale
        val offsetY = frame.oy * pixelScale
        val dest = RectF(
            centerX - drawW / 2f + offsetX,
            bottomY - drawH + offsetY,
            centerX + drawW / 2f + offsetX,
            bottomY + offsetY
        )
        drawBitmapFlipped(canvas, sheet, srcRect, dest, facingRight)
        return true
    }

    fun drawTwoPartHero(
        canvas: Canvas,
        assetPath: String,
        legsAnim: AnimationDef?,
        legsTimeSec: Float,
        torsoAnim: AnimationDef?,
        torsoTimeSec: Float,
        centerX: Float,
        bottomY: Float,
        renderHeight: Float,
        facingRight: Boolean,
        pixelScaleOverride: Float = 0f,
        waistRatio: Float = 0.56f,
        torsoOffsetX: Float = 0f,
        torsoOffsetY: Float = 0f
    ): Boolean {
        val sheet = getBitmap(assetPath) ?: return false
        if (legsAnim == null || torsoAnim == null || legsAnim.frames.isEmpty() || torsoAnim.frames.isEmpty()) {
            return false
        }

        val pixelScale = if (pixelScaleOverride > 0f) pixelScaleOverride else renderHeight / 84f
        val dirSign = if (facingRight) 1f else -1f

        // 1) Draw lower body (legs) anchored at feet (bottomY) with per-frame offset
        val legsIdx = computeFrameIndex(legsAnim, legsTimeSec)
        val legsFrame = legsAnim.frames[legsIdx]
        val legsSrc = legsFrame.toRect()
        if (legsSrc.left < 0 || legsSrc.top < 0 || legsSrc.right > sheet.width || legsSrc.bottom > sheet.height) {
            return false
        }
        val legsW = legsFrame.w * pixelScale
        val legsH = legsFrame.h * pixelScale
        val legsOx = legsFrame.ox * dirSign * pixelScale
        val legsOy = legsFrame.oy * pixelScale
        val legsDest = RectF(
            centerX - legsW / 2f + legsOx,
            bottomY - legsH + legsOy,
            centerX + legsW / 2f + legsOx,
            bottomY + legsOy
        )
        drawBitmapFlipped(canvas, sheet, legsSrc, legsDest, facingRight)

        // 2) Draw upper body (torso) anchored to a stable waist height + per-frame offset
        val torsoIdx = computeFrameIndex(torsoAnim, torsoTimeSec)
        val torsoFrame = torsoAnim.frames[torsoIdx]
        val torsoSrc = torsoFrame.toRect()
        if (torsoSrc.left < 0 || torsoSrc.top < 0 || torsoSrc.right > sheet.width || torsoSrc.bottom > sheet.height) {
            return false
        }
        val torsoW = torsoFrame.w * pixelScale
        val torsoH = torsoFrame.h * pixelScale
        // Anchor waist from the reference (idle) legs height so running frames don't bounce the torso unpredictably
        val refLegsH = legsAnim.frames[0].h * pixelScale
        val waistY = bottomY - refLegsH * waistRatio + (torsoOffsetY + torsoFrame.oy) * pixelScale
        val torsoCenterX = centerX + (torsoOffsetX + torsoFrame.ox) * dirSign * pixelScale
        val torsoDest = RectF(
            torsoCenterX - torsoW / 2f,
            waistY - torsoH,
            torsoCenterX + torsoW / 2f,
            waistY
        )
        drawBitmapFlipped(canvas, sheet, torsoSrc, torsoDest, facingRight)
        return true
    }

    private fun drawBitmapFlipped(
        canvas: Canvas,
        sheet: Bitmap,
        srcRect: Rect,
        dest: RectF,
        facingRight: Boolean
    ) {
        if (facingRight) {
            canvas.drawBitmap(sheet, srcRect, dest, pixelPaint)
        } else {
            canvas.save()
            canvas.scale(-1f, 1f, dest.centerX(), dest.centerY())
            canvas.drawBitmap(sheet, srcRect, dest, pixelPaint)
            canvas.restore()
        }
    }

    fun computeFrameIndex(anim: AnimationDef?, animTimeSec: Float): Int {
        if (anim == null || anim.frames.isEmpty()) return 0
        val rawIndex = (animTimeSec * anim.fps).toInt()
        return if (anim.loop) {
            rawIndex % anim.frames.size
        } else {
            rawIndex.coerceAtMost(anim.frames.lastIndex)
        }
    }

    fun clear() {
        cache.values.forEach { it?.recycle() }
        cache.clear()
    }
}
