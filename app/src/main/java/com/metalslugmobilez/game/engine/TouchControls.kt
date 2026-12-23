package com.metalslugmobilez.game.engine

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.view.MotionEvent
import kotlin.math.abs
import kotlin.math.hypot

class TouchControls(
    private val virtualWidth: Float,
    private val virtualHeight: Float,
    private val spriteManager: SpriteManager
) {
    // Analog-style 8-way virtual joystick (bottom-left), matching Metal Slug 3 Fighters UI
    val joyCenterX = 112f
    val joyCenterY = virtualHeight - 102f
    val joyRadius = 74f
    val joyKnobRadius = 28f
    private var joyTouchX = joyCenterX
    private var joyTouchY = joyCenterY
    private var joyActive = false

    // Action buttons (bottom-right)
    val fireBtn = RectF(virtualWidth - 216f, virtualHeight - 120f, virtualWidth - 130f, virtualHeight - 34f)
    val jumpBtn = RectF(virtualWidth - 114f, virtualHeight - 120f, virtualWidth - 28f, virtualHeight - 34f)
    val bombBtn = RectF(virtualWidth - 165f, virtualHeight - 210f, virtualWidth - 79f, virtualHeight - 124f)
    val slugBtn = RectF(virtualWidth - 262f, virtualHeight - 208f, virtualWidth - 182f, virtualHeight - 128f)

    // Top-right HUD utility buttons
    val pauseBtn = RectF(virtualWidth - 84f, 14f, virtualWidth - 18f, 64f)
    val debugBtn = RectF(virtualWidth - 176f, 16f, virtualWidth - 96f, 54f)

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
    private var slugPressedVisual = false

    private val spritePaint = Paint().apply {
        isFilterBitmap = false
        isAntiAlias = false
        alpha = 225
    }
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
    private val srcRect = Rect()

    fun handleTouchEvent(
        event: MotionEvent,
        viewportOffsetX: Float,
        viewportOffsetY: Float,
        viewportScale: Float
    ) {
        if (viewportScale <= 0f) return

        val action = event.actionMasked
        val actionIndex = event.actionIndex

        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            val vx = (event.getX(actionIndex) - viewportOffsetX) / viewportScale
            val vy = (event.getY(actionIndex) - viewportOffsetY) / viewportScale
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
        var slugHold = false
        var stickFound = false

        val pointerCount = event.pointerCount
        for (i in 0 until pointerCount) {
            val isEndingPointer = (action == MotionEvent.ACTION_UP ||
                action == MotionEvent.ACTION_POINTER_UP ||
                action == MotionEvent.ACTION_CANCEL) && i == actionIndex
            if (isEndingPointer) continue

            val vx = (event.getX(i) - viewportOffsetX) / viewportScale
            val vy = (event.getY(i) - viewportOffsetY) / viewportScale

            // Left half joystick zone (generous capture radius around pad)
            val dx = vx - joyCenterX
            val dy = vy - joyCenterY
            val dist = hypot(dx, dy)
            if (dist <= joyRadius * 1.65f && vx < virtualWidth * 0.45f) {
                stickFound = true
                val maxTravel = joyRadius - joyKnobRadius * 0.65f
                if (dist > maxTravel && dist > 0.001f) {
                    joyTouchX = joyCenterX + (dx / dist) * maxTravel
                    joyTouchY = joyCenterY + (dy / dist) * maxTravel
                } else {
                    joyTouchX = vx
                    joyTouchY = vy
                }
                val deadZone = 16f
                if (dx < -deadZone) left = true
                if (dx > deadZone) right = true
                if (dy < -deadZone && abs(dy) > abs(dx) * 0.55f) up = true
                if (dy > deadZone && abs(dy) > abs(dx) * 0.55f) down = true
            }

            if (fireBtn.contains(vx, vy)) fire = true
            if (jumpBtn.contains(vx, vy)) jump = true
            if (bombBtn.contains(vx, vy)) bomb = true
            if (slugBtn.contains(vx, vy)) slugHold = true
        }

        joyActive = stickFound
        if (!stickFound) {
            joyTouchX = joyCenterX
            joyTouchY = joyCenterY
        }

        moveLeft = left
        moveRight = right
        aimUp = up
        crouch = down
        firing = fire
        slugPressedVisual = slugHold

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
        slugPressedVisual = false
        joyActive = false
        joyTouchX = joyCenterX
        joyTouchY = joyCenterY
        debugToggledEvent = false
        pauseToggledEvent = false
        slugActionEvent = false
    }

    fun draw(canvas: Canvas, debugActive: Boolean, showSlugBtn: Boolean = false, slugLabel: String = "IN") {
        drawJoystick(canvas)

        drawTwoStateSpriteButton(canvas, "sprites/ui/shot.png", fireBtn, "FIRE", firing, Color.argb(150, 229, 57, 53))
        drawTwoStateSpriteButton(canvas, "sprites/ui/jump.png", jumpBtn, "JUMP", prevJump, Color.argb(150, 30, 136, 229))
        drawTwoStateSpriteButton(canvas, "sprites/ui/bomb.png", bombBtn, "BOMB", prevBomb, Color.argb(150, 251, 140, 0))
        if (showSlugBtn) {
            drawTwoStateSpriteButton(canvas, "sprites/ui/tank.png", slugBtn, slugLabel, slugPressedVisual, Color.argb(185, 67, 160, 71))
        }

        drawSmallButton(canvas, debugBtn, if (debugActive) "DBG ON" else "DBG", debugActive)
        drawPauseButton(canvas)
    }

    private fun drawJoystick(canvas: Canvas) {
        val padBmp = spriteManager.getBitmap("sprites/ui/joy_pad.png")
        val stickBmp = spriteManager.getBitmap("sprites/ui/joy_stick.png")
        val padRect = RectF(joyCenterX - joyRadius, joyCenterY - joyRadius, joyCenterX + joyRadius, joyCenterY + joyRadius)
        val stickRect = RectF(joyTouchX - joyKnobRadius, joyTouchY - joyKnobRadius, joyTouchX + joyKnobRadius, joyTouchY + joyKnobRadius)

        if (padBmp != null) {
            srcRect.set(0, 0, padBmp.width, padBmp.height)
            canvas.drawBitmap(padBmp, srcRect, padRect, spritePaint)
        } else {
            fillPaint.color = Color.argb(95, 20, 20, 20)
            canvas.drawCircle(joyCenterX, joyCenterY, joyRadius, fillPaint)
            canvas.drawCircle(joyCenterX, joyCenterY, joyRadius, strokePaint)
        }

        if (stickBmp != null) {
            srcRect.set(0, 0, stickBmp.width, stickBmp.height)
            canvas.drawBitmap(stickBmp, srcRect, stickRect, spritePaint)
        } else {
            fillPaint.color = if (joyActive) Color.argb(210, 255, 255, 255) else Color.argb(145, 220, 220, 220)
            canvas.drawCircle(joyTouchX, joyTouchY, joyKnobRadius, fillPaint)
            canvas.drawCircle(joyTouchX, joyTouchY, joyKnobRadius, strokePaint)
        }
    }

    private fun drawTwoStateSpriteButton(
        canvas: Canvas,
        assetPath: String,
        rect: RectF,
        fallbackLabel: String,
        pressed: Boolean,
        fallbackColor: Int
    ) {
        val bmp = spriteManager.getBitmap(assetPath)
        if (bmp != null) {
            // UI action buttons in Metal Slug Mobile are 2-state vertical sheets (top=normal, bottom=pressed)
            val isTwoState = bmp.height >= bmp.width * 1.5f
            if (isTwoState) {
                val halfH = bmp.height / 2
                srcRect.set(0, if (pressed) halfH else 0, bmp.width, if (pressed) bmp.height else halfH)
            } else {
                srcRect.set(0, 0, bmp.width, bmp.height)
            }
            canvas.drawBitmap(bmp, srcRect, rect, spritePaint)
        } else {
            drawActionCircle(canvas, rect, fallbackLabel, pressed, fallbackColor)
        }
    }

    private fun drawPauseButton(canvas: Canvas) {
        val bmp = spriteManager.getBitmap("sprites/ui/pause.png")
        if (bmp != null) {
            val isTwoState = bmp.height >= bmp.width * 1.5f
            if (isTwoState) {
                srcRect.set(0, 0, bmp.width, bmp.height / 2)
            } else {
                srcRect.set(0, 0, bmp.width, bmp.height)
            }
            canvas.drawBitmap(bmp, srcRect, pauseBtn, spritePaint)
        } else {
            drawSmallButton(canvas, pauseBtn, "PAUSE", false)
        }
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
