package com.metalslugmobilez.game.engine

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent

class TouchControls(
    private val virtualWidth: Float,
    private val virtualHeight: Float
) {
    // D-Pad rects (bottom-left)
    val leftBtn = RectF(26f, virtualHeight - 118f, 102f, virtualHeight - 48f)
    val rightBtn = RectF(170f, virtualHeight - 118f, 246f, virtualHeight - 48f)
    val upBtn = RectF(98f, virtualHeight - 182f, 174f, virtualHeight - 114f)
    val downBtn = RectF(98f, virtualHeight - 82f, 174f, virtualHeight - 16f)

    // Action buttons (bottom-right)
    val fireBtn = RectF(virtualWidth - 220f, virtualHeight - 122f, virtualWidth - 134f, virtualHeight - 36f)
    val jumpBtn = RectF(virtualWidth - 116f, virtualHeight - 122f, virtualWidth - 30f, virtualHeight - 36f)
    val bombBtn = RectF(virtualWidth - 168f, virtualHeight - 210f, virtualWidth - 82f, virtualHeight - 132f)
    val slugBtn = RectF(virtualWidth - 266f, virtualHeight - 208f, virtualWidth - 184f, virtualHeight - 136f)

    // Top-right HUD utility buttons
    val pauseBtn = RectF(virtualWidth - 104f, 16f, virtualWidth - 20f, 54f)
    val debugBtn = RectF(virtualWidth - 196f, 16f, virtualWidth - 112f, 54f)

    var moveLeft = false
        private set
    var moveRight = false
        private set
    var aimUp = false
        private set
    var crouch = false
        private set
    var firing = false
        private set
    var jumpPressed = false
        private set
    var bombPressed = false
        private set

    var debugToggledEvent = false
        private set
    var pauseToggledEvent = false
        private set
    var slugActionEvent = false
        private set

    private var prevJump = false
    private var prevBomb = false

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.argb(180, 255, 255, 255)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 20f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    fun handleTouchEvent(event: MotionEvent, screenWidth: Float, screenHeight: Float) {
        if (screenWidth <= 0f || screenHeight <= 0f) return

        val action = event.actionMasked
        val actionIndex = event.actionIndex

        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            val vx = event.getX(actionIndex) * virtualWidth / screenWidth
            val vy = event.getY(actionIndex) * virtualHeight / screenHeight
            if (debugBtn.contains(vx, vy)) debugToggledEvent = true
            if (pauseBtn.contains(vx, vy)) pauseToggledEvent = true
            if (slugBtn.contains(vx, vy)) slugActionEvent = true
        }

        var left = false
        var right = false
        var up = false
        var down = false
        var fire = false
        var jump = false
        var bomb = false

        val pointerCount = event.pointerCount
        for (i in 0 until pointerCount) {
            val isEndingPointer = (action == MotionEvent.ACTION_UP ||
                action == MotionEvent.ACTION_POINTER_UP ||
                action == MotionEvent.ACTION_CANCEL) && i == actionIndex
            if (isEndingPointer) continue

            val vx = event.getX(i) * virtualWidth / screenWidth
            val vy = event.getY(i) * virtualHeight / screenHeight

            if (leftBtn.contains(vx, vy)) left = true
            if (rightBtn.contains(vx, vy)) right = true
            if (upBtn.contains(vx, vy)) up = true
            if (downBtn.contains(vx, vy)) down = true
            if (fireBtn.contains(vx, vy)) fire = true
            if (jumpBtn.contains(vx, vy)) jump = true
            if (bombBtn.contains(vx, vy)) bomb = true
        }

        moveLeft = left
        moveRight = right
        aimUp = up
        crouch = down
        firing = fire

        if (jump && !prevJump) jumpPressed = true
        if (bomb && !prevBomb) bombPressed = true
        prevJump = jump
        prevBomb = bomb
    }

    fun consumeJump(): Boolean {
        val v = jumpPressed
        jumpPressed = false
        return v
    }

    fun consumeBomb(): Boolean {
        val v = bombPressed
        bombPressed = false
        return v
    }

    fun consumeDebugToggle(): Boolean {
        val v = debugToggledEvent
        debugToggledEvent = false
        return v
    }

    fun consumePauseToggle(): Boolean {
        val v = pauseToggledEvent
        pauseToggledEvent = false
        return v
    }

    fun consumeSlugAction(): Boolean {
        val v = slugActionEvent
        slugActionEvent = false
        return v
    }

    fun reset() {
        moveLeft = false
        moveRight = false
        aimUp = false
        crouch = false
        firing = false
        jumpPressed = false
        bombPressed = false
        prevJump = false
        prevBomb = false
        debugToggledEvent = false
        pauseToggledEvent = false
        slugActionEvent = false
    }

    fun draw(canvas: Canvas, debugActive: Boolean, showSlugBtn: Boolean = false, slugLabel: String = "IN") {
        drawPadButton(canvas, leftBtn, "<", moveLeft)
        drawPadButton(canvas, rightBtn, ">", moveRight)
        drawPadButton(canvas, upBtn, "^", aimUp)
        drawPadButton(canvas, downBtn, "v", crouch)

        drawActionCircle(canvas, fireBtn, "FIRE", firing, Color.argb(150, 229, 57, 53))
        drawActionCircle(canvas, jumpBtn, "JUMP", prevJump, Color.argb(150, 30, 136, 229))
        drawActionCircle(canvas, bombBtn, "BOMB", prevBomb, Color.argb(150, 251, 140, 0))
        if (showSlugBtn) {
            drawActionCircle(canvas, slugBtn, slugLabel, false, Color.argb(185, 67, 160, 71))
        }

        drawSmallButton(canvas, debugBtn, if (debugActive) "DBG ON" else "DBG", debugActive)
        drawSmallButton(canvas, pauseBtn, "PAUSE", false)
    }

    private fun drawPadButton(canvas: Canvas, rect: RectF, label: String, active: Boolean) {
        fillPaint.color = if (active) Color.argb(190, 255, 255, 255) else Color.argb(95, 20, 20, 20)
        canvas.drawRoundRect(rect, 14f, 14f, fillPaint)
        canvas.drawRoundRect(rect, 14f, 14f, strokePaint)
        labelPaint.color = if (active) Color.BLACK else Color.WHITE
        labelPaint.textSize = 24f
        canvas.drawText(label, rect.centerX(), rect.centerY() + 8f, labelPaint)
    }

    private fun drawActionCircle(canvas: Canvas, rect: RectF, label: String, active: Boolean, baseColor: Int) {
        fillPaint.color = if (active) Color.argb(230, 255, 255, 255) else baseColor
        val radius = rect.width() / 2f
        canvas.drawCircle(rect.centerX(), rect.centerY(), radius, fillPaint)
        canvas.drawCircle(rect.centerX(), rect.centerY(), radius, strokePaint)
        labelPaint.color = if (active) Color.BLACK else Color.WHITE
        labelPaint.textSize = 18f
        canvas.drawText(label, rect.centerX(), rect.centerY() + 6f, labelPaint)
    }

    private fun drawSmallButton(canvas: Canvas, rect: RectF, label: String, active: Boolean) {
        fillPaint.color = if (active) Color.argb(200, 67, 160, 71) else Color.argb(130, 30, 30, 30)
        canvas.drawRoundRect(rect, 10f, 10f, fillPaint)
        canvas.drawRoundRect(rect, 10f, 10f, strokePaint)
        labelPaint.color = Color.WHITE
        labelPaint.textSize = 15f
        canvas.drawText(label, rect.centerX(), rect.centerY() + 5f, labelPaint)
    }
}
