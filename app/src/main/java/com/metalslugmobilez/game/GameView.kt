package com.metalslugmobilez.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.metalslugmobilez.game.engine.GameConfigLoader
import com.metalslugmobilez.game.engine.SoundManager
import com.metalslugmobilez.game.engine.SpriteManager
import com.metalslugmobilez.game.engine.TileMapRenderer
import com.metalslugmobilez.game.engine.TouchControls
import com.metalslugmobilez.game.entity.Bullet
import com.metalslugmobilez.game.entity.EnemyEntity
import com.metalslugmobilez.game.entity.Explosion
import com.metalslugmobilez.game.entity.FloatingText
import com.metalslugmobilez.game.entity.Grenade
import com.metalslugmobilez.game.entity.MetalSlugEntity
import com.metalslugmobilez.game.entity.PickupItemEntity
import com.metalslugmobilez.game.entity.PlayerEntity
import com.metalslugmobilez.game.entity.PrisonerEntity
import com.metalslugmobilez.game.entity.WeaponType
import com.metalslugmobilez.game.model.CharacterConfig
import com.metalslugmobilez.game.model.EnemyConfig
import com.metalslugmobilez.game.model.SpecialsConfig
import com.metalslugmobilez.game.model.StageConfig
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class GameView(context: Context) : SurfaceView(context), SurfaceHolder.Callback, Runnable {

    enum class ScreenState {
        MAIN_MENU,
        CHAR_SELECT,
        STAGE_SELECT,
        PLAYING,
        PAUSED,
        STAGE_CLEAR,
        GAME_OVER
    }

    companion object {
        private const val VIRTUAL_W = 960f
        private const val VIRTUAL_H = 540f
        private const val GRAVITY = 1550f
    }

    private var gameThread: Thread? = null
    @Volatile
    private var running = false

    private val configLoader = GameConfigLoader(context)
    private val spriteManager = SpriteManager(context)
    private val tileMapRenderer = TileMapRenderer(context, spriteManager)
    private val soundManager = SoundManager(context)
    private val touchControls = TouchControls(VIRTUAL_W, VIRTUAL_H, spriteManager)

    // Uniform 1:1 viewport transform (prevents horizontal stretching on wide phones)
    private var viewportScale = 1f
    private var viewportOffsetX = 0f
    private var viewportOffsetY = 0f

    private val characters: List<CharacterConfig> = configLoader.loadCharacters()
    private val enemiesCatalog: Map<String, EnemyConfig> = configLoader.loadEnemies()
    private val stages: List<StageConfig> = configLoader.loadStages()
    private val specials: SpecialsConfig = configLoader.loadSpecials()

    private var selectedCharIndex = 0
    private var selectedStageIndex = 0
    private var state = ScreenState.MAIN_MENU
    private var debugMode = false

    // Active mission state
    private lateinit var activeStage: StageConfig
    private lateinit var player: PlayerEntity
    private val enemies = mutableListOf<EnemyEntity>()
    private val slugs = mutableListOf<MetalSlugEntity>()
    private val prisoners = mutableListOf<PrisonerEntity>()
    private val pickups = mutableListOf<PickupItemEntity>()
    private val bullets = mutableListOf<Bullet>()
    private val grenades = mutableListOf<Grenade>()
    private val explosions = mutableListOf<Explosion>()
    private val floatingTexts = mutableListOf<FloatingText>()
    private var cameraX = 0f
    private var score = 0
    private var rescuedCount = 0
    private var totalPows = 0
    private var powDropIndex = 0
    private var missionTimeSec = 0f
    private var currentAreaIndex = 0
    private var activeAreaLength = 6400f
    private var activeGroundY = 486f
    private var areaBannerText = ""
    private var areaBannerTimer = 0f

    // Menu hitboxes
    private val startBtn = RectF(310f, 320f, 650f, 395f)
    private val charCards = mutableListOf<RectF>()
    private val stageCards = mutableListOf<RectF>()
    private val backBtn = RectF(24f, 20f, 150f, 68f)
    private val overlayPrimaryBtn = RectF(300f, 300f, 660f, 368f)
    private val overlaySecondaryBtn = RectF(300f, 386f, 660f, 454f)

    // Reusable paints
    private val bgPaint = Paint()
    private val pixelPaint = Paint().apply {
        isFilterBitmap = false
        isAntiAlias = false
    }
    private val rectPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        isFakeBoldText = true
    }
    private val debugPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }

    init {
        holder.addCallback(this)
        isFocusable = true
        buildMenuRects()
    }

    private fun buildMenuRects() {
        charCards.clear()
        val count = characters.size.coerceAtLeast(1)
        val maxCols = 4
        val rows = (count + maxCols - 1) / maxCols
        val gapX = 16f
        val gapY = 14f
        val marginX = 36f
        val topStart = 96f
        val bottomMargin = 20f
        val cardW = (VIRTUAL_W - marginX * 2 - gapX * (maxCols - 1)) / maxCols
        val cardH = if (rows == 1) 320f else (VIRTUAL_H - topStart - bottomMargin - gapY * (rows - 1)) / rows

        for (i in 0 until count) {
            val row = i / maxCols
            val col = i % maxCols
            val itemsInRow = if (row == rows - 1 && count % maxCols != 0) count % maxCols else maxCols
            val rowTotalW = itemsInRow * cardW + (itemsInRow - 1) * gapX
            val rowStartX = (VIRTUAL_W - rowTotalW) / 2f
            val left = rowStartX + col * (cardW + gapX)
            val top = topStart + row * (cardH + gapY)
            charCards.add(RectF(left, top, left + cardW, top + cardH))
        }

        stageCards.clear()
        val sCount = stages.size.coerceAtLeast(1)
        val sGap = 18f
        val sTopStart = 104f
        val sCardH = 122f
        for (i in 0 until sCount) {
            val top = sTopStart + i * (sCardH + sGap)
            stageCards.add(RectF(90f, top, VIRTUAL_W - 90f, top + sCardH))
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        resume()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        updateViewport(width.toFloat(), height.toFloat())
    }

    private fun updateViewport(screenW: Float, screenH: Float) {
        if (screenW <= 0f || screenH <= 0f) return
        val scale = min(screenW / VIRTUAL_W, screenH / VIRTUAL_H)
        viewportScale = scale
        viewportOffsetX = (screenW - VIRTUAL_W * scale) * 0.5f
        viewportOffsetY = (screenH - VIRTUAL_H * scale) * 0.5f
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        pause()
    }

    fun resume() {
        if (running) return
        running = true
        gameThread = Thread(this, "MetalSlugGameLoop").also { it.start() }
    }

    fun pause() {
        running = false
        soundManager.pauseBgm()
        try {
            gameThread?.join(500)
        } catch (_: InterruptedException) {
        }
        gameThread = null
    }

    fun release() {
        pause()
        soundManager.release()
        spriteManager.clear()
    }

    override fun run() {
        var lastTimeNs = System.nanoTime()
        while (running) {
            val nowNs = System.nanoTime()
            val dt = ((nowNs - lastTimeNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
            lastTimeNs = nowNs

            update(dt)
            render()

            val frameMs = (System.nanoTime() - nowNs) / 1_000_000L
            val sleepMs = 16L - frameMs
            if (sleepMs > 0) {
                try {
                    Thread.sleep(sleepMs)
                } catch (_: InterruptedException) {
                }
            }
        }
    }

    private fun startMission() {
        activeStage = stages[selectedStageIndex]
        val chosenChar = characters[selectedCharIndex]
        player = PlayerEntity(chosenChar, 100f, activeStage.groundY)
        score = 0
        rescuedCount = 0
        totalPows = activeStage.powSpawns.size * 3
        powDropIndex = 0
        missionTimeSec = 0f
        touchControls.reset()
        loadArea(0)
        state = ScreenState.PLAYING
    }

    private fun loadArea(areaIndex: Int) {
        currentAreaIndex = areaIndex
        val totalAreas = activeStage.tileMaps.size.coerceAtLeast(1)
        val isBossArea = (areaIndex == totalAreas - 1) && activeStage.bossId.isNotBlank()

        // Preserve Metal Slug if player is currently riding it!
        val carriedSlug = player.ridingSlug
        enemies.clear()
        slugs.clear()
        prisoners.clear()
        pickups.clear()
        bullets.clear()
        grenades.clear()
        explosions.clear()
        floatingTexts.clear()
        cameraX = 0f

        // Compute exact pixel length and ground alignment from the decoded tilemap
        val mapPath = activeStage.tileMaps.getOrNull(areaIndex) ?: ""
        activeGroundY = if (activeStage.groundRow > 0) {
            tileMapRenderer.getRowY(mapPath, activeStage.groundRow, VIRTUAL_H) ?: activeStage.groundY
        } else {
            activeStage.groundY
        }

        player.x = 100f
        player.y = activeGroundY
        player.vx = 0f
        player.vy = 0f
        if (carriedSlug != null && !carriedSlug.destroyed) {
            carriedSlug.x = 90f
            carriedSlug.y = activeGroundY
            carriedSlug.vx = 0f
            carriedSlug.vy = 0f
            slugs.add(carriedSlug)
        }

        if (isBossArea) {
            activeAreaLength = VIRTUAL_W
            areaBannerText = "WARNING! BOSS ARENA"
            areaBannerTimer = 2.4f
            if (activeStage.bossBgm.isNotBlank()) {
                soundManager.playBgm(activeStage.bossBgm, loop = true)
            }
            // Spawn a fresh Metal Slug in the Boss Arena if player isn't already riding one
            if (carriedSlug == null) {
                slugs.add(MetalSlugEntity(specials.metalSlug, 210f, activeGroundY))
            }
            val bossCfg = enemiesCatalog[activeStage.bossId]
            if (bossCfg != null) {
                val baseY = if (bossCfg.isFlying) activeGroundY - bossCfg.flyHeight else activeGroundY
                val bossX = (VIRTUAL_W - bossCfg.renderWidth - 36f).coerceAtLeast(520f)
                enemies.add(
                    EnemyEntity(
                        config = bossCfg,
                        spawnX = bossX,
                        patrolRange = 140f,
                        x = bossX,
                        y = baseY,
                        baseY = baseY
                    )
                )
            }
        } else {
            activeAreaLength = tileMapRenderer.getAreaPixelLength(mapPath, VIRTUAL_H) ?: activeStage.length

            areaBannerText = "AREA ${areaIndex + 1} / ${totalAreas - 1}"
            areaBannerTimer = 2.0f
            if (areaIndex == 0) {
                soundManager.playBgm(activeStage.bgm, loop = true)
            }

            if (carriedSlug == null) {
                for (slugX in activeStage.slugSpawns) {
                    if (slugX < activeAreaLength - 300f) {
                        slugs.add(MetalSlugEntity(specials.metalSlug, slugX, activeGroundY))
                    }
                }
            }

            for (powX in activeStage.powSpawns) {
                if (powX < activeAreaLength - 200f) {
                    prisoners.add(PrisonerEntity(specials.prisoner, powX, activeGroundY))
                }
            }

            for (spawn in activeStage.spawns) {
                if (spawn.x >= activeAreaLength - 180f) continue
                val cfg = enemiesCatalog[spawn.enemyId] ?: continue
                val baseY = if (cfg.isFlying) activeGroundY - cfg.flyHeight else activeGroundY
                enemies.add(
                    EnemyEntity(
                        config = cfg,
                        spawnX = spawn.x,
                        patrolRange = spawn.patrolRange,
                        x = spawn.x,
                        y = baseY,
                        baseY = baseY
                    )
                )
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val sw = width.toFloat()
        val sh = height.toFloat()
        if (sw <= 0f || sh <= 0f) return true
        updateViewport(sw, sh)

        if (state == ScreenState.PLAYING) {
            touchControls.handleTouchEvent(event, viewportOffsetX, viewportOffsetY, viewportScale)
            return true
        }

        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            val vx = (event.x - viewportOffsetX) / viewportScale
            val vy = (event.y - viewportOffsetY) / viewportScale
            handleMenuTap(vx, vy)
        }
        return true
    }

    private fun handleMenuTap(vx: Float, vy: Float) {
        when (state) {
            ScreenState.MAIN_MENU -> {
                if (startBtn.contains(vx, vy)) {
                    soundManager.playSfx("select")
                    soundManager.playBgm("audio/MSOrg1_BGM_Select.mid", loop = true)
                    state = ScreenState.CHAR_SELECT
                }
            }
            ScreenState.CHAR_SELECT -> {
                if (backBtn.contains(vx, vy)) {
                    soundManager.playSfx("select")
                    state = ScreenState.MAIN_MENU
                    return
                }
                charCards.forEachIndexed { idx, rect ->
                    if (rect.contains(vx, vy)) {
                        soundManager.playSfx("select")
                        selectedCharIndex = idx
                        state = ScreenState.STAGE_SELECT
                    }
                }
            }
            ScreenState.STAGE_SELECT -> {
                if (backBtn.contains(vx, vy)) {
                    soundManager.playSfx("select")
                    state = ScreenState.CHAR_SELECT
                    return
                }
                stageCards.forEachIndexed { idx, rect ->
                    if (rect.contains(vx, vy)) {
                        soundManager.playSfx("select")
                        selectedStageIndex = idx
                        startMission()
                    }
                }
            }
            ScreenState.PAUSED -> {
                if (overlayPrimaryBtn.contains(vx, vy)) {
                    touchControls.reset()
                    state = ScreenState.PLAYING
                } else if (overlaySecondaryBtn.contains(vx, vy)) {
                    state = ScreenState.STAGE_SELECT
                }
            }
            ScreenState.STAGE_CLEAR -> {
                if (overlayPrimaryBtn.contains(vx, vy)) {
                    selectedStageIndex = (selectedStageIndex + 1) % stages.size
                    startMission()
                } else if (overlaySecondaryBtn.contains(vx, vy)) {
                    state = ScreenState.STAGE_SELECT
                }
            }
            ScreenState.GAME_OVER -> {
                if (overlayPrimaryBtn.contains(vx, vy)) {
                    startMission()
                } else if (overlaySecondaryBtn.contains(vx, vy)) {
                    state = ScreenState.CHAR_SELECT
                }
            }
            ScreenState.PLAYING -> Unit
        }
    }

    private fun findNearbyEmptySlug(): MetalSlugEntity? {
        if (player.ridingSlug != null) return null
        val px = player.getHitbox().centerX()
        return slugs.firstOrNull { !it.destroyed && !it.occupied && abs(it.getHitbox().centerX() - px) < 95f }
    }

    private fun update(dt: Float) {
        if (state != ScreenState.PLAYING) return

        if (touchControls.consumeDebugToggle()) debugMode = !debugMode
        if (touchControls.consumePauseToggle()) {
            touchControls.reset()
            state = ScreenState.PAUSED
            return
        }

        missionTimeSec += dt
        if (areaBannerTimer > 0f) areaBannerTimer -= dt
        val nowMs = System.currentTimeMillis()

        // Handle Metal Slug board / eject
        if (touchControls.consumeSlugAction()) {
            val currentSlug = player.ridingSlug
            if (currentSlug != null) {
                ejectFromSlug(currentSlug)
            } else {
                val nearby = findNearbyEmptySlug()
                if (nearby != null) {
                    nearby.occupied = true
                    player.ridingSlug = nearby
                    player.x = nearby.x
                    player.y = nearby.y
                    soundManager.playSfx("slug_in")
                    floatingTexts.add(FloatingText(nearby.x + 40f, nearby.y - 120f, "METAL SLUG READY!", Color.CYAN))
                }
            }
        }

        updatePlayerAndSlug(dt, nowMs)
        updatePrisoners(dt)
        updatePickups(dt)
        updateEnemies(dt, nowMs)
        updateBullets(dt)
        updateGrenades(dt)
        updateExplosions(dt)
        updateFloatingTexts(dt)

        // Smooth camera follow clamped to current area bounds
        val focusX = player.ridingSlug?.x ?: player.x
        val targetCam = (focusX - VIRTUAL_W * 0.30f).coerceIn(0f, max(0f, activeAreaLength - VIRTUAL_W))
        cameraX += (targetCam - cameraX) * min(1f, dt * 8f)

        val totalAreas = activeStage.tileMaps.size.coerceAtLeast(1)
        val isBossArea = (currentAreaIndex == totalAreas - 1) && activeStage.bossId.isNotBlank()

        if (player.isDead) {
            touchControls.reset()
            soundManager.playBgm("audio/MSOrg1_JIN_GameOver.mid", loop = false)
            state = ScreenState.GAME_OVER
        } else if (isBossArea) {
            val bossAlive = enemies.any { !it.isDead && it.config.isBoss }
            if (!bossAlive && explosions.isEmpty()) {
                touchControls.reset()
                soundManager.playBgm("audio/MSOrg1_JIN_StgClear.mid", loop = false)
                state = ScreenState.STAGE_CLEAR
            }
        } else if (focusX >= activeAreaLength - 150f) {
            if (currentAreaIndex + 1 < totalAreas) {
                loadArea(currentAreaIndex + 1)
            } else {
                touchControls.reset()
                soundManager.playBgm("audio/MSOrg1_JIN_StgClear.mid", loop = false)
                state = ScreenState.STAGE_CLEAR
            }
        }
    }

    private fun ejectFromSlug(slug: MetalSlugEntity) {
        slug.occupied = false
        slug.vx = 0f
        player.ridingSlug = null
        player.x = slug.x + 20f
        player.y = slug.y - 20f
        player.vy = -420f
        player.onGround = false
        player.invulnerableTimer = 0.7f
    }

    private fun updatePlayerAndSlug(dt: Float, nowMs: Long) {
        player.animTime += dt
        player.legsAnimTime += dt
        if (player.invulnerableTimer > 0f) player.invulnerableTimer -= dt
        if (player.shootAnimTimer > 0f) player.shootAnimTimer -= dt

        // Update all slugs' idle timers
        for (s in slugs) {
            if (!s.destroyed) {
                s.animTime += dt
                if (s.shootAnimTimer > 0f) s.shootAnimTimer -= dt
            }
        }

        val slug = player.ridingSlug
        if (slug != null) {
            var moveDir = 0f
            if (touchControls.moveLeft) moveDir -= 1f
            if (touchControls.moveRight) moveDir += 1f
            if (moveDir != 0f) slug.facingRight = moveDir > 0f

            slug.vx = moveDir * slug.config.speed
            if (touchControls.consumeJump() && slug.onGround) {
                slug.vy = -slug.config.jumpForce
                slug.onGround = false
            }

            slug.vy += GRAVITY * dt
            slug.x = (slug.x + slug.vx * dt).coerceIn(0f, activeAreaLength - slug.config.renderWidth)
            slug.y += slug.vy * dt
            if (slug.y >= activeGroundY) {
                slug.y = activeGroundY
                slug.vy = 0f
                slug.onGround = true
            }

            // Keep player synced to tank position
            player.x = slug.x + 20f
            player.y = slug.y
            player.facingRight = slug.facingRight

            // Rapid Vulcan fire
            if (touchControls.firing && nowMs - player.lastShotTimeMs >= slug.config.vulcanRateMs) {
                player.lastShotTimeMs = nowMs
                slug.shootAnimTimer = 0.14f
                soundManager.playSfx("hmgun", 0.55f)
                val hb = slug.getHitbox()
                val dir = if (slug.facingRight) 1f else -1f
                val aimUp = touchControls.aimUp
                val bvx = if (aimUp) dir * 240f else dir * 760f
                val bvy = if (aimUp) -680f else 0f
                val bx = if (slug.facingRight) hb.right + 6f else hb.left - 6f
                val by = hb.centerY() - 10f
                bullets.add(Bullet(bx, by, bvx, bvy, fromPlayer = true, damage = 20, radius = 7f, bulletType = "vulcan"))
            }

            // Heavy Slug Cannon on BOMB button
            if (touchControls.consumeBomb() && nowMs - slug.lastCannonTimeMs >= slug.config.cannonRateMs) {
                slug.lastCannonTimeMs = nowMs
                slug.shootAnimTimer = 0.28f
                soundManager.playSfx("cannon")
                val hb = slug.getHitbox()
                val dir = if (slug.facingRight) 1f else -1f
                grenades.add(
                    Grenade(
                        x = if (slug.facingRight) hb.right + 6f else hb.left - 6f,
                        y = hb.centerY() - 16f,
                        vx = dir * 560f,
                        vy = -180f,
                        fuseSec = 1.6f,
                        blastRadius = 145f,
                        damage = 115,
                        isSlugCannon = true
                    )
                )
            }

            val slugAnim = when {
                slug.shootAnimTimer > 0f -> "shoot"
                !slug.onGround -> "jump"
                abs(slug.vx) > 5f -> "run"
                else -> "idle"
            }
            slug.setAnimation(slugAnim)
            return
        }

        // On-foot player controls
        player.crouching = touchControls.crouch && player.onGround
        player.aimUp = touchControls.aimUp && !player.crouching

        var moveDir = 0f
        if (touchControls.moveLeft) moveDir -= 1f
        if (touchControls.moveRight) moveDir += 1f
        if (moveDir != 0f) player.facingRight = moveDir > 0f

        val speedMultiplier = if (player.crouching) 0.45f else 1f
        player.vx = moveDir * player.config.speed * speedMultiplier

        if (touchControls.consumeJump() && player.onGround) {
            player.vy = -player.config.jumpForce
            player.onGround = false
            player.crouching = false
        }

        val prevY = player.y
        player.vy += GRAVITY * dt
        player.x = (player.x + player.vx * dt).coerceIn(0f, activeAreaLength - player.config.renderWidth)
        player.y += player.vy * dt
        player.onGround = false

        if (player.vy >= 0f) {
            val footLeft = player.x + 12f
            val footRight = player.x + player.config.renderWidth - 12f
            for (plat in activeStage.platforms) {
                val overlapsX = footRight > plat.x && footLeft < plat.x + plat.w
                if (overlapsX && prevY <= plat.y + 6f && player.y >= plat.y) {
                    player.y = plat.y
                    player.vy = 0f
                    player.onGround = true
                    break
                }
            }
        }

        if (player.y >= activeGroundY) {
            player.y = activeGroundY
            player.vy = 0f
            player.onGround = true
        }

        val activeFireRate = if (player.weapon == WeaponType.PISTOL) player.config.fireRateMs else player.weapon.fireRateMs
        if (touchControls.firing && nowMs - player.lastShotTimeMs >= activeFireRate) {
            player.lastShotTimeMs = nowMs
            player.shootAnimTimer = 0.16f
            firePlayerWeapon()
        }

        if (touchControls.consumeBomb() && player.grenades > 0) {
            player.grenades--
            val hb = player.getHitbox()
            val dir = if (player.facingRight) 1f else -1f
            grenades.add(
                Grenade(
                    x = hb.centerX(),
                    y = hb.top + 10f,
                    vx = dir * 320f,
                    vy = -440f
                )
            )
        }

        val desiredLegs = when {
            !player.onGround -> "legs_jump"
            abs(player.vx) > 5f -> "legs_run"
            else -> "legs_idle"
        }
        player.setLegsAnimation(desiredLegs)

        val desiredAnim = when {
            player.isDead -> "death"
            player.crouching && player.shootAnimTimer > 0f -> "crouch_shoot"
            player.crouching -> "crouch"
            player.shootAnimTimer > 0f && player.aimUp -> "shoot_up"
            player.shootAnimTimer > 0f -> "shoot"
            !player.config.twoPartSprite && !player.onGround -> "jump"
            !player.config.twoPartSprite && abs(player.vx) > 5f -> "run"
            else -> "idle"
        }
        player.setAnimation(desiredAnim)
    }

    private fun firePlayerWeapon() {
        val hb = player.getHitbox()
        val dir = if (player.facingRight) 1f else -1f
        val aimUp = player.aimUp
        val bx = if (aimUp) hb.centerX() else if (player.facingRight) hb.right + 6f else hb.left - 6f
        val by = if (aimUp) hb.top - 6f else hb.centerY() - 6f

        when (player.weapon) {
            WeaponType.PISTOL -> {
                soundManager.playSfx("hmgun", 0.45f)
                bullets.add(
                    Bullet(
                        bx, by,
                        vx = if (aimUp) 0f else dir * 680f,
                        vy = if (aimUp) -680f else 0f,
                        fromPlayer = true,
                        damage = player.weapon.damage,
                        radius = 7f,
                        bulletType = if (aimUp) "heavy_v" else "pistol"
                    )
                )
            }
            WeaponType.HEAVY -> {
                soundManager.playSfx("hmgun", 0.6f)
                val spread = ((missionTimeSec * 40f).toInt() % 3 - 1) * 48f
                bullets.add(
                    Bullet(
                        bx, by,
                        vx = if (aimUp) spread else dir * 780f,
                        vy = if (aimUp) -780f else spread,
                        fromPlayer = true,
                        damage = player.weapon.damage,
                        radius = 8f,
                        bulletType = if (aimUp) "heavy_v" else "heavy"
                    )
                )
            }
            WeaponType.ROCKET -> {
                soundManager.playSfx("rocket")
                bullets.add(
                    Bullet(
                        bx, by,
                        vx = if (aimUp) 0f else dir * 560f,
                        vy = if (aimUp) -560f else 0f,
                        fromPlayer = true,
                        damage = player.weapon.damage,
                        radius = 13f,
                        bulletType = "rocket",
                        explosiveRadius = 95f
                    )
                )
            }
            WeaponType.SHOTGUN -> {
                soundManager.playSfx("shotgun")
                bullets.add(
                    Bullet(
                        x = if (aimUp) bx else bx + dir * 28f,
                        y = if (aimUp) by - 20f else by,
                        vx = if (aimUp) 0f else dir * 240f,
                        vy = if (aimUp) -240f else 0f,
                        fromPlayer = true,
                        damage = player.weapon.damage,
                        lifeSec = 0.18f,
                        radius = 38f,
                        bulletType = "shotgun",
                        piercing = true
                    )
                )
            }
            WeaponType.FLAME -> {
                soundManager.playSfx("flame")
                bullets.add(
                    Bullet(
                        bx, by,
                        vx = if (aimUp) 0f else dir * 360f,
                        vy = if (aimUp) -360f else -25f,
                        fromPlayer = true,
                        damage = player.weapon.damage,
                        lifeSec = 0.52f,
                        radius = 22f,
                        bulletType = "flame",
                        piercing = true
                    )
                )
            }
            WeaponType.LASER -> {
                soundManager.playSfx("laser")
                bullets.add(
                    Bullet(
                        bx, by,
                        vx = if (aimUp) 0f else dir * 920f,
                        vy = if (aimUp) -920f else 0f,
                        fromPlayer = true,
                        damage = player.weapon.damage,
                        radius = 12f,
                        bulletType = "laser",
                        piercing = true
                    )
                )
            }
        }

        if (player.weapon != WeaponType.PISTOL) {
            player.weaponAmmo--
            if (player.weaponAmmo <= 0) {
                player.weapon = WeaponType.PISTOL
                player.weaponAmmo = -1
            }
        }
    }

    private fun rescuePrisoner(pow: PrisonerEntity) {
        if (pow.state != PrisonerEntity.PowState.TIED) return
        pow.state = PrisonerEntity.PowState.UNTYING
        pow.animTime = 0f
        pow.stateTimer = 0f
        rescuedCount++
        score += pow.config.scoreReward
        player.hp = (player.hp + pow.config.hpReward).coerceAtMost(player.config.maxHp)
        player.grenades += pow.config.grenadeReward
        soundManager.playSfx("thank")

        // Toss a classic Metal Slug weapon pickup crate!
        val weaponPool = listOf("H", "R", "S", "F", "L")
        val dropCode = weaponPool[powDropIndex % weaponPool.size]
        powDropIndex++
        pickups.add(PickupItemEntity(dropCode, pow.x + 26f, pow.y - 12f, vy = -260f))

        floatingTexts.add(
            FloatingText(
                pow.x + 20f,
                pow.y - 75f,
                "THANK YOU! [$dropCode]",
                Color.parseColor("#76FF03")
            )
        )
    }

    private fun updatePickups(dt: Float) {
        val pBox = player.getHitbox()
        for (item in pickups) {
            if (item.collected) continue
            item.vy += GRAVITY * 0.7f * dt
            item.y += item.vy * dt
            if (item.y >= activeGroundY) {
                item.y = activeGroundY
                item.vy = 0f
            }
            if (RectF.intersects(pBox, item.getRect())) {
                item.collected = true
                when (item.itemType) {
                    "H" -> equipWeapon(WeaponType.HEAVY, item)
                    "R" -> equipWeapon(WeaponType.ROCKET, item)
                    "S" -> equipWeapon(WeaponType.SHOTGUN, item)
                    "F" -> equipWeapon(WeaponType.FLAME, item)
                    "L" -> equipWeapon(WeaponType.LASER, item)
                    "BOMB" -> {
                        player.grenades += 10
                        floatingTexts.add(FloatingText(item.x, item.y - 54f, "+10 BOMBS!", Color.parseColor("#FF9800")))
                    }
                    "GAS" -> {
                        val slug = player.ridingSlug
                        if (slug != null) {
                            slug.hp = (slug.hp + 80).coerceAtMost(slug.config.maxHp)
                            floatingTexts.add(FloatingText(item.x, item.y - 54f, "SLUG REPAIRED!", Color.CYAN))
                        } else {
                            player.hp = (player.hp + 35).coerceAtMost(player.config.maxHp)
                            floatingTexts.add(FloatingText(item.x, item.y - 54f, "+35 HP!", Color.GREEN))
                        }
                    }
                }
            }
        }
        pickups.removeAll { it.collected }
    }

    private fun equipWeapon(w: WeaponType, item: PickupItemEntity) {
        if (player.weapon == w) {
            player.weaponAmmo += w.defaultAmmo
        } else {
            player.weapon = w
            player.weaponAmmo = w.defaultAmmo
        }
        score += 200
        soundManager.playSfx("item")
        floatingTexts.add(FloatingText(item.x, item.y - 56f, "${w.displayName}!", Color.YELLOW))
    }

    private fun updatePrisoners(dt: Float) {
        val pBox = player.getHitbox()
        for (pow in prisoners) {
            pow.animTime += dt
            when (pow.state) {
                PrisonerEntity.PowState.TIED -> {
                    if (RectF.intersects(pBox, pow.getHitbox())) {
                        rescuePrisoner(pow)
                    }
                }
                PrisonerEntity.PowState.UNTYING -> {
                    pow.stateTimer += dt
                    if (pow.stateTimer >= 0.55f) {
                        pow.state = PrisonerEntity.PowState.FLEEING
                        pow.animTime = 0f
                    }
                }
                PrisonerEntity.PowState.FLEEING -> {
                    pow.x -= 190f * dt
                    if (pow.x < cameraX - 120f) {
                        pow.state = PrisonerEntity.PowState.GONE
                    }
                }
                PrisonerEntity.PowState.GONE -> Unit
            }
        }
        prisoners.removeAll { it.state == PrisonerEntity.PowState.GONE }
    }

    private fun updateEnemies(dt: Float, nowMs: Long) {
        val pBox = player.getHitbox()
        for (enemy in enemies) {
            enemy.animTime += dt
            if (enemy.hitFlashTimer > 0f) enemy.hitFlashTimer -= dt

            if (enemy.isDead) {
                enemy.deathTimer += dt
                val removeDelay = if (enemy.config.isBoss) 1.1f else 0.55f
                if (enemy.deathTimer >= removeDelay) enemy.removed = true
                continue
            }

            // Flying enemies gently hover
            if (enemy.config.isFlying) {
                enemy.hoverPhase += dt * 2.6f
                enemy.y = enemy.baseY + sin(enemy.hoverPhase) * 18f
            }

            val eBox = enemy.getHitbox()
            val dx = pBox.centerX() - eBox.centerX()
            val dy = pBox.centerY() - eBox.centerY()
            val absDx = abs(dx)

            if (absDx <= enemy.config.detectRange) {
                enemy.facingRight = dx > 0f

                if (enemy.config.speed > 0f) {
                    if (enemy.config.isBoss) {
                        // Bosses oscillate around their arena area
                        enemy.vx = enemy.patrolDir * enemy.config.speed
                        enemy.x += enemy.vx * dt
                        if (enemy.x < enemy.spawnX - enemy.patrolRange) enemy.patrolDir = 1
                        if (enemy.x > enemy.spawnX + enemy.patrolRange * 0.4f) enemy.patrolDir = -1
                        enemy.setAnimation("run")
                    } else if (absDx > enemy.config.fireRange * 0.72f) {
                        val dir = if (dx > 0f) 1f else -1f
                        enemy.vx = dir * enemy.config.speed
                        enemy.x += enemy.vx * dt
                        enemy.setAnimation("run")
                    } else {
                        enemy.vx = 0f
                        enemy.setAnimation("idle")
                    }
                }

                if (absDx <= enemy.config.fireRange && nowMs - enemy.lastShotTimeMs >= enemy.config.fireCooldownMs) {
                    enemy.lastShotTimeMs = nowMs
                    enemy.setAnimation("shoot")
                    spawnEnemyProjectile(enemy, eBox, dx, dy)
                }
            } else if (enemy.config.speed > 0f && enemy.patrolRange > 0f) {
                enemy.vx = enemy.patrolDir * enemy.config.speed * 0.55f
                enemy.x += enemy.vx * dt
                enemy.facingRight = enemy.patrolDir > 0
                if (enemy.x < enemy.spawnX - enemy.patrolRange) enemy.patrolDir = 1
                if (enemy.x > enemy.spawnX + enemy.patrolRange) enemy.patrolDir = -1
                enemy.setAnimation("run")
            }

            if (player.invulnerableTimer <= 0f && RectF.intersects(pBox, enemy.getHitbox())) {
                damagePlayer(enemy.config.damage)
            }
        }
        enemies.removeAll { it.removed }
    }

    private fun spawnEnemyProjectile(enemy: EnemyEntity, eBox: RectF, dx: Float, dy: Float) {
        val dir = if (dx >= 0f) 1f else -1f
        val bx = if (enemy.config.isBoss || enemy.config.isFlying) eBox.centerX() else if (dir > 0f) eBox.right + 4f else eBox.left - 4f
        val by = if (enemy.config.isFlying) eBox.bottom - 12f else eBox.centerY() - 6f

        when (enemy.config.bulletType) {
            "mortar" -> {
                bullets.add(
                    Bullet(
                        x = bx,
                        y = eBox.top + 8f,
                        vx = dir * enemy.config.bulletSpeed,
                        vy = -430f,
                        fromPlayer = false,
                        damage = enemy.config.damage,
                        lifeSec = 2.6f,
                        radius = 8f,
                        bulletType = "mortar",
                        gravity = 680f
                    )
                )
            }
            "energy" -> {
                // Aimed spread shot for bosses!
                val dist = hypot(dx, dy).coerceAtLeast(1f)
                val ux = dx / dist
                val uy = dy / dist
                val spd = enemy.config.bulletSpeed
                bullets.add(Bullet(bx, by, ux * spd, uy * spd, false, enemy.config.damage, 2.8f, 11f, "energy"))
                if (enemy.config.isBoss) {
                    bullets.add(Bullet(bx, by, (ux * 0.92f - uy * 0.25f) * spd, (uy * 0.92f + ux * 0.25f) * spd, false, enemy.config.damage, 2.8f, 10f, "energy"))
                    bullets.add(Bullet(bx, by, (ux * 0.92f + uy * 0.25f) * spd, (uy * 0.92f - ux * 0.25f) * spd, false, enemy.config.damage, 2.8f, 10f, "energy"))
                }
            }
            else -> {
                if (enemy.config.isFlying) {
                    val dist = hypot(dx, dy).coerceAtLeast(1f)
                    bullets.add(
                        Bullet(
                            x = bx,
                            y = by,
                            vx = (dx / dist) * enemy.config.bulletSpeed,
                            vy = (dy / dist) * enemy.config.bulletSpeed,
                            fromPlayer = false,
                            damage = enemy.config.damage,
                            radius = 8f,
                            bulletType = enemy.config.bulletType
                        )
                    )
                } else {
                    bullets.add(
                        Bullet(
                            x = bx,
                            y = by,
                            vx = dir * enemy.config.bulletSpeed,
                            vy = 0f,
                            fromPlayer = false,
                            damage = enemy.config.damage,
                            radius = if (enemy.config.bulletType == "rocket") 9f else 7f,
                            bulletType = enemy.config.bulletType
                        )
                    )
                }
            }
        }
    }

    private fun updateBullets(dt: Float) {
        val pBox = player.getHitbox()
        val iter = bullets.iterator()
        while (iter.hasNext()) {
            val b = iter.next()
            b.age += dt
            b.vy += b.gravity * dt
            b.x += b.vx * dt
            b.y += b.vy * dt
            b.lifeSec -= dt

            if (b.lifeSec <= 0f || b.x < cameraX - 120f || b.x > cameraX + VIRTUAL_W + 120f || b.y < -80f || b.y > activeGroundY + 20f) {
                if (b.bulletType == "mortar" && b.y >= activeGroundY) {
                    explosions.add(Explosion(b.x, activeGroundY, 58f, isBig = false))
                }
                iter.remove()
                continue
            }

            val bRect = b.getRect()
            if (b.fromPlayer) {
                var hit = false
                // Shooting a tied POW frees them!
                for (pow in prisoners) {
                    if (pow.state == PrisonerEntity.PowState.TIED && RectF.intersects(bRect, pow.getHitbox())) {
                        rescuePrisoner(pow)
                        hit = true
                        break
                    }
                }
                if (!hit) {
                    for (enemy in enemies) {
                        if (!enemy.isDead && RectF.intersects(bRect, enemy.getHitbox())) {
                            if (b.explosiveRadius > 0f) {
                                explosions.add(Explosion(b.x, b.y, b.explosiveRadius, isBig = true))
                                for (other in enemies) {
                                    if (!other.isDead) {
                                        val d = hypot(other.getHitbox().centerX() - b.x, other.getHitbox().centerY() - b.y)
                                        if (d <= b.explosiveRadius + other.getHitbox().width() * 0.3f) {
                                            damageEnemy(other, b.damage)
                                        }
                                    }
                                }
                                hit = true
                                break
                            } else {
                                damageEnemy(enemy, b.damage)
                                if (!b.piercing) {
                                    hit = true
                                    break
                                }
                            }
                        }
                    }
                }
                if (hit) iter.remove()
            } else {
                if (player.invulnerableTimer <= 0f && RectF.intersects(bRect, pBox)) {
                    damagePlayer(b.damage)
                    iter.remove()
                }
            }
        }
    }

    private fun updateGrenades(dt: Float) {
        val iter = grenades.iterator()
        while (iter.hasNext()) {
            val g = iter.next()
            g.age += dt
            g.vy += GRAVITY * (if (g.isSlugCannon) 0.35f else 0.85f) * dt
            g.x += g.vx * dt
            g.y += g.vy * dt
            g.fuseSec -= dt

            var explode = g.fuseSec <= 0f
            if (g.y >= activeGroundY) {
                g.y = activeGroundY
                explode = true
            }

            if (!explode) {
                for (enemy in enemies) {
                    if (!enemy.isDead && enemy.getHitbox().contains(g.x, g.y)) {
                        explode = true
                        break
                    }
                }
            }

            if (explode) {
                explosions.add(Explosion(g.x, g.y, g.blastRadius))
                for (enemy in enemies) {
                    if (!enemy.isDead) {
                        val eBox = enemy.getHitbox()
                        val dist = hypot(eBox.centerX() - g.x, eBox.centerY() - g.y)
                        if (dist <= g.blastRadius + eBox.width() * 0.35f) {
                            damageEnemy(enemy, g.damage)
                        }
                    }
                }
                iter.remove()
            }
        }
    }

    private fun updateExplosions(dt: Float) {
        val iter = explosions.iterator()
        while (iter.hasNext()) {
            val ex = iter.next()
            ex.timer += dt
            if (ex.isFinished) iter.remove()
        }
    }

    private fun updateFloatingTexts(dt: Float) {
        val iter = floatingTexts.iterator()
        while (iter.hasNext()) {
            val ft = iter.next()
            ft.y -= 36f * dt
            ft.lifeSec -= dt
            if (ft.lifeSec <= 0f) iter.remove()
        }
    }

    private fun damageEnemy(enemy: EnemyEntity, amount: Int) {
        enemy.hp -= amount
        enemy.hitFlashTimer = 0.08f
        if (enemy.hp <= 0) {
            enemy.isDead = true
            enemy.setAnimation("death")
            score += enemy.config.scoreValue
            val hb = enemy.getHitbox()
            val isVehicleOrBoss = enemy.config.isBoss || enemy.config.hp >= 110
            soundManager.playSfx(if (isVehicleOrBoss) "exp_big" else "enemy_die")
            explosions.add(Explosion(hb.centerX(), hb.centerY(), if (enemy.config.isBoss) 165f else if (isVehicleOrBoss) 96f else 66f, isBig = isVehicleOrBoss))
            if (!enemy.config.isBoss && isVehicleOrBoss) {
                val drop = if (player.ridingSlug != null) "GAS" else "BOMB"
                pickups.add(PickupItemEntity(drop, hb.centerX(), hb.bottom - 10f, vy = -220f))
            }
            if (enemy.config.isBoss) {
                explosions.add(Explosion(hb.left + 30f, hb.centerY() - 20f, 115f, isBig = true))
                explosions.add(Explosion(hb.right - 30f, hb.centerY() + 20f, 115f, isBig = true))
                floatingTexts.add(FloatingText(hb.centerX(), hb.top, "BOSS DESTROYED! +${enemy.config.scoreValue}", Color.YELLOW))
            }
        }
    }

    private fun damagePlayer(amount: Int) {
        val slug = player.ridingSlug
        if (slug != null) {
            slug.hp = (slug.hp - amount).coerceAtLeast(0)
            player.invulnerableTimer = 0.45f
            if (slug.hp <= 0) {
                slug.destroyed = true
                explosions.add(Explosion(slug.getHitbox().centerX(), slug.getHitbox().centerY(), 130f))
                floatingTexts.add(FloatingText(slug.x + 30f, slug.y - 100f, "SLUG DESTROYED!", Color.RED))
                ejectFromSlug(slug)
            }
            return
        }
        player.hp = (player.hp - amount).coerceAtLeast(0)
        player.invulnerableTimer = 0.85f
    }

    private fun render() {
        val canvas = holder.lockCanvas() ?: return
        try {
            updateViewport(canvas.width.toFloat(), canvas.height.toFloat())
            bgPaint.color = Color.parseColor("#0B0E14")
            canvas.drawRect(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), bgPaint)

            canvas.save()
            canvas.translate(viewportOffsetX, viewportOffsetY)
            canvas.scale(viewportScale, viewportScale)
            canvas.clipRect(0f, 0f, VIRTUAL_W, VIRTUAL_H)

            when (state) {
                ScreenState.MAIN_MENU -> drawMainMenu(canvas)
                ScreenState.CHAR_SELECT -> drawCharSelect(canvas)
                ScreenState.STAGE_SELECT -> drawStageSelect(canvas)
                ScreenState.PLAYING -> drawGameplay(canvas)
                ScreenState.PAUSED -> {
                    drawGameplay(canvas)
                    drawOverlay(canvas, "MISSION PAUSED", "RESUME", "STAGE SELECT")
                }
                ScreenState.STAGE_CLEAR -> {
                    drawGameplay(canvas)
                    drawOverlay(canvas, "MISSION COMPLETE! SCORE: $score  POW: $rescuedCount/$totalPows", "NEXT STAGE", "STAGE SELECT")
                }
                ScreenState.GAME_OVER -> {
                    drawGameplay(canvas)
                    drawOverlay(canvas, "MISSION FAILED - SCORE: $score", "RETRY STAGE", "CHANGE SOLDIER")
                }
            }

            canvas.restore()
        } finally {
            holder.unlockCanvasAndPost(canvas)
        }
    }

    private fun drawMainMenu(canvas: Canvas) {
        bgPaint.color = Color.parseColor("#141923")
        canvas.drawRect(0f, 0f, VIRTUAL_W, VIRTUAL_H, bgPaint)

        rectPaint.color = Color.parseColor("#E53935")
        canvas.drawRect(0f, 80f, VIRTUAL_W, 90f, rectPaint)
        rectPaint.color = Color.parseColor("#FDD835")
        canvas.drawRect(0f, 94f, VIRTUAL_W, 100f, rectPaint)

        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = Color.parseColor("#FDD835")
        textPaint.textSize = 58f
        canvas.drawText("METAL SLUG MOBILE Z", VIRTUAL_W / 2f, 200f, textPaint)

        textPaint.color = Color.LTGRAY
        textPaint.textSize = 20f
        canvas.drawText("${characters.size} SOLDIERS  |  ${stages.size} MISSIONS  |  METAL SLUG SV-001", VIRTUAL_W / 2f, 250f, textPaint)

        drawMenuButton(canvas, startBtn, "START MISSION", Color.parseColor("#E53935"))
    }

    private fun drawCharSelect(canvas: Canvas) {
        bgPaint.color = Color.parseColor("#18202C")
        canvas.drawRect(0f, 0f, VIRTUAL_W, VIRTUAL_H, bgPaint)

        drawMenuButton(canvas, backBtn, "< BACK", Color.parseColor("#37474F"))

        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = Color.parseColor("#FDD835")
        textPaint.textSize = 34f
        canvas.drawText("SELECT YOUR SOLDIER (${characters.size})", VIRTUAL_W / 2f, 64f, textPaint)

        characters.forEachIndexed { idx, c ->
            val rect = charCards[idx]
            rectPaint.color = Color.parseColor("#202B3A")
            canvas.drawRoundRect(rect, 12f, 12f, rectPaint)

            val portraitH = rect.height() - 56f
            val portraitRect = RectF(rect.left + 8f, rect.top + 8f, rect.right - 8f, rect.top + 8f + portraitH)
            rectPaint.color = Color.parseColor("#101620")
            canvas.drawRoundRect(portraitRect, 8f, 8f, rectPaint)

            val drewPortrait = spriteManager.drawPortrait(canvas, c.selectPortrait, portraitRect)
            if (!drewPortrait) {
                rectPaint.color = c.accentColor
                canvas.drawRoundRect(portraitRect, 8f, 8f, rectPaint)
            }

            textPaint.textAlign = Paint.Align.CENTER
            textPaint.color = Color.WHITE
            textPaint.textSize = 20f
            canvas.drawText(c.name, rect.centerX(), rect.bottom - 26f, textPaint)

            textPaint.color = Color.LTGRAY
            textPaint.textSize = 12f
            canvas.drawText("HP:${c.maxHp}  SPD:${c.speed.toInt()}  BMB:${c.grenades}", rect.centerX(), rect.bottom - 8f, textPaint)

            strokePaint.color = c.accentColor
            canvas.drawRoundRect(rect, 12f, 12f, strokePaint)
        }
    }

    private fun drawStageSelect(canvas: Canvas) {
        bgPaint.color = Color.parseColor("#141923")
        canvas.drawRect(0f, 0f, VIRTUAL_W, VIRTUAL_H, bgPaint)

        drawMenuButton(canvas, backBtn, "< BACK", Color.parseColor("#37474F"))

        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = Color.parseColor("#FDD835")
        textPaint.textSize = 34f
        canvas.drawText("SELECT MISSION - ${characters[selectedCharIndex].name}", VIRTUAL_W / 2f, 68f, textPaint)

        stages.forEachIndexed { idx, s ->
            val rect = stageCards[idx]
            val bannerBmp = spriteManager.getBitmap(s.bannerImage)
            if (bannerBmp != null && s.bannerRect != null) {
                canvas.save()
                canvas.clipRect(rect)
                canvas.drawBitmap(bannerBmp, s.bannerRect.toRect(), rect, pixelPaint)
                rectPaint.color = Color.argb(135, 10, 14, 20)
                canvas.drawRect(rect, rectPaint)
                canvas.restore()
            } else {
                rectPaint.color = s.skyColor
                canvas.drawRoundRect(rect, 14f, 14f, rectPaint)
            }

            strokePaint.color = Color.parseColor("#FDD835")
            canvas.drawRoundRect(rect, 12f, 12f, strokePaint)

            textPaint.textAlign = Paint.Align.LEFT
            textPaint.color = Color.parseColor("#FDD835")
            textPaint.textSize = 28f
            canvas.drawText(s.name, rect.left + 26f, rect.top + 50f, textPaint)

            textPaint.color = Color.WHITE
            textPaint.textSize = 17f
            canvas.drawText("${s.subtitle}  |  POWs: ${s.powSpawns.size}  |  Slugs: ${s.slugSpawns.size}", rect.left + 26f, rect.top + 88f, textPaint)
        }
    }

    private fun drawGameplay(canvas: Canvas) {
        drawStageBackground(canvas)

        // Draw platforms
        for (plat in activeStage.platforms) {
            val sx = plat.x - cameraX
            if (sx + plat.w < 0f || sx > VIRTUAL_W) continue
            rectPaint.color = Color.parseColor("#4E342E")
            canvas.drawRect(sx, plat.y, sx + plat.w, plat.y + plat.h, rectPaint)
            rectPaint.color = Color.parseColor("#8D6E63")
            canvas.drawRect(sx, plat.y, sx + plat.w, plat.y + 5f, rectPaint)
        }

        // Draw POW prisoners
        for (pow in prisoners) {
            val drawRect = pow.getDrawRect()
            drawRect.offset(-cameraX, 0f)
            if (drawRect.right < -60f || drawRect.left > VIRTUAL_W + 60f) continue
            val animKey = when (pow.state) {
                PrisonerEntity.PowState.TIED -> "tied"
                PrisonerEntity.PowState.UNTYING -> "untie"
                else -> "flee"
            }
            val anim = pow.config.animations[animKey]
            val powScale = spriteManager.computeReferenceScale(
                pow.config.animations["tied"] ?: anim,
                pow.config.renderWidth,
                pow.config.renderHeight,
                pow.config.pixelScale
            )
            val drew = spriteManager.drawAnimationFrameFitBottom(
                canvas, pow.config.spriteSheet, anim, pow.animTime, drawRect, facingRight = true, fixedPixelScale = powScale
            )
            if (!drew) {
                rectPaint.color = Color.YELLOW
                canvas.drawRoundRect(drawRect, 6f, 6f, rectPaint)
            }
            if (pow.state == PrisonerEntity.PowState.TIED) {
                textPaint.textAlign = Paint.Align.CENTER
                textPaint.color = Color.YELLOW
                textPaint.textSize = 13f
                canvas.drawText("POW!", drawRect.centerX(), drawRect.top - 6f, textPaint)
            }
        }

        // Draw Metal Slug tanks
        val nearbySlug = findNearbyEmptySlug()
        for (slug in slugs) {
            if (slug.destroyed) continue
            val drawRect = slug.getDrawRect()
            drawRect.offset(-cameraX, 0f)
            if (drawRect.right < -80f || drawRect.left > VIRTUAL_W + 80f) continue
            val anim = slug.config.animations[slug.currentAnim] ?: slug.config.animations["idle"]
            val slugScale = spriteManager.computeReferenceScale(
                slug.config.animations["idle"] ?: anim,
                slug.config.renderWidth,
                slug.config.renderHeight,
                slug.config.pixelScale
            )
            val drew = spriteManager.drawAnimationFrameFitBottom(
                canvas, slug.config.spriteSheet, anim, slug.animTime, drawRect, slug.facingRight, fixedPixelScale = slugScale
            )
            if (!drew) {
                rectPaint.color = Color.LTGRAY
                canvas.drawRoundRect(drawRect, 10f, 10f, rectPaint)
            }

            // Draw authentic IN badge when player is near an empty tank
            if (slug == nearbySlug) {
                val badge = slug.config.inBadge
                val sheet = spriteManager.getBitmap(slug.config.spriteSheet)
                if (badge != null && sheet != null) {
                    val bDest = RectF(drawRect.centerX() - 22f, drawRect.top - 56f, drawRect.centerX() + 22f, drawRect.top - 6f)
                    canvas.drawBitmap(sheet, badge.toRect(), bDest, pixelPaint)
                }
            }
        }

        // Draw enemies & bosses
        var activeBoss: EnemyEntity? = null
        for (enemy in enemies) {
            if (enemy.config.isBoss && !enemy.isDead && abs(enemy.x - player.x) < 920f) {
                activeBoss = enemy
            }
            val drawRect = enemy.getDrawRect()
            drawRect.offset(-cameraX, 0f)
            if (drawRect.right < -100f || drawRect.left > VIRTUAL_W + 100f) continue

            val anim = enemy.config.animations[enemy.currentAnim] ?: enemy.config.animations["idle"]
            val flipForDraw = if (enemy.config.spriteFacesLeft) !enemy.facingRight else enemy.facingRight
            val enemyScale = spriteManager.computeReferenceScale(
                enemy.config.animations["idle"] ?: anim,
                enemy.config.renderWidth,
                enemy.config.renderHeight,
                enemy.config.pixelScale
            )
            val spriteDrawn = spriteManager.drawAnimationFrameFitBottom(
                canvas, enemy.config.spriteSheet, anim, enemy.animTime, drawRect, flipForDraw, fixedPixelScale = enemyScale
            )
            if (!spriteDrawn) {
                rectPaint.color = if (enemy.hitFlashTimer > 0f) Color.WHITE else enemy.config.accentColor
                canvas.drawRoundRect(drawRect, 8f, 8f, rectPaint)
            } else if (enemy.hitFlashTimer > 0f) {
                rectPaint.color = Color.argb(120, 255, 255, 255)
                canvas.drawRect(drawRect, rectPaint)
            }

            if (!enemy.isDead && !enemy.config.isBoss) {
                val hpRatio = (enemy.hp.toFloat() / enemy.config.hp).coerceIn(0f, 1f)
                rectPaint.color = Color.DKGRAY
                canvas.drawRect(drawRect.left, drawRect.top - 9f, drawRect.right, drawRect.top - 4f, rectPaint)
                rectPaint.color = Color.RED
                canvas.drawRect(drawRect.left, drawRect.top - 9f, drawRect.left + drawRect.width() * hpRatio, drawRect.top - 4f, rectPaint)
            }

            if (debugMode) {
                val hb = enemy.getHitbox()
                hb.offset(-cameraX, 0f)
                debugPaint.color = Color.MAGENTA
                canvas.drawRect(hb, debugPaint)
            }
        }

        // Draw player only when on foot (when inside Metal Slug, the tank is drawn above!)
        if (player.ridingSlug == null) {
            val blinkSkip = player.invulnerableTimer > 0f && ((player.invulnerableTimer * 18f).toInt() % 2 == 0)
            if (!blinkSkip) {
                val pDraw = player.getDrawRect()
                pDraw.offset(-cameraX, 0f)
                val isFullBodyState = player.currentAnim == "crouch" ||
                    player.currentAnim == "crouch_shoot" ||
                    player.currentAnim == "death"

                val spriteDrawn = if (player.config.twoPartSprite && !isFullBodyState) {
                    val legsAnim = player.config.animations[player.legsAnim] ?: player.config.animations["legs_idle"]
                    val torsoAnim = player.config.animations[player.currentAnim] ?: player.config.animations["idle"]
                    spriteManager.drawTwoPartHero(
                        canvas = canvas,
                        assetPath = player.config.spriteSheet,
                        legsAnim = legsAnim,
                        legsTimeSec = player.legsAnimTime,
                        torsoAnim = torsoAnim,
                        torsoTimeSec = player.animTime,
                        centerX = pDraw.centerX(),
                        bottomY = pDraw.bottom,
                        renderHeight = player.config.renderHeight,
                        facingRight = player.facingRight,
                        pixelScaleOverride = player.config.pixelScale,
                        waistRatio = player.config.waistRatio,
                        torsoOffsetX = player.config.torsoOffsetX,
                        torsoOffsetY = player.config.torsoOffsetY
                    )
                } else {
                    val anim = player.config.animations[player.currentAnim]
                        ?: player.config.animations["crouch"]
                        ?: player.config.animations["idle"]
                    val pixelScale = if (player.config.pixelScale > 0f) player.config.pixelScale else player.config.renderHeight / 84f
                    spriteManager.drawAnimationFrameBottomAnchored(
                        canvas = canvas,
                        assetPath = player.config.spriteSheet,
                        anim = anim,
                        animTimeSec = player.animTime,
                        centerX = pDraw.centerX(),
                        bottomY = pDraw.bottom,
                        pixelScale = pixelScale,
                        facingRight = player.facingRight
                    )
                }

                if (!spriteDrawn) {
                    rectPaint.color = player.config.accentColor
                    canvas.drawRoundRect(pDraw, 8f, 8f, rectPaint)
                }

                if (debugMode) {
                    val hb = player.getHitbox()
                    hb.offset(-cameraX, 0f)
                    debugPaint.color = Color.GREEN
                    canvas.drawRect(hb, debugPaint)
                    // Foot pivot crosshair (yellow) & waist line (orange) for sprite calibration
                    debugPaint.color = Color.YELLOW
                    canvas.drawLine(pDraw.centerX() - 8f, pDraw.bottom, pDraw.centerX() + 8f, pDraw.bottom, debugPaint)
                    canvas.drawLine(pDraw.centerX(), pDraw.bottom - 8f, pDraw.centerX(), pDraw.bottom + 8f, debugPaint)
                    if (player.config.twoPartSprite) {
                        val legsRef = player.config.animations["legs_idle"]?.frames?.firstOrNull()
                        if (legsRef != null) {
                            val ps = if (player.config.pixelScale > 0f) player.config.pixelScale else player.config.renderHeight / 84f
                            val waistY = pDraw.bottom - legsRef.h * ps * player.config.waistRatio
                            debugPaint.color = Color.rgb(255, 165, 0)
                            canvas.drawLine(pDraw.left, waistY, pDraw.right, waistY, debugPaint)
                        }
                    }
                }
            }
        }

        // Draw dropped weapon crates & items (item.png)
        val itemSheet = spriteManager.getBitmap(specials.effects.itemSheet)
        for (item in pickups) {
            val sx = item.x - cameraX
            if (sx < -50f || sx > VIRTUAL_W + 50f) continue
            val iconRect = specials.effects.itemIcons[item.itemType]
            val bob = sin(missionTimeSec * 7f) * 3f
            val dest = RectF(sx - 23f, item.y - 46f + bob, sx + 23f, item.y + bob)
            if (itemSheet != null && iconRect != null) {
                canvas.drawBitmap(itemSheet, iconRect.toRect(), dest, pixelPaint)
            } else {
                rectPaint.color = Color.YELLOW
                canvas.drawRoundRect(dest, 6f, 6f, rectPaint)
            }
        }

        // Draw bullets using bullet.png sprites
        val fx = specials.effects
        for (b in bullets) {
            val sx = b.x - cameraX
            val animKey = when {
                b.fromPlayer && b.bulletType == "vulcan" -> "heavy"
                b.fromPlayer -> b.bulletType
                b.bulletType == "rocket" -> "rocket"
                b.bulletType == "energy" -> "energy"
                b.bulletType == "mortar" -> "cannon"
                else -> "enemy"
            }
            val anim = fx.bulletAnimations[animKey]
            val facingR = if (abs(b.vx) > 1f) b.vx >= 0f else true
            val drawW = when (animKey) {
                "shotgun" -> 110f
                "rocket" -> 58f
                "cannon" -> 48f
                "laser" -> 64f
                "flame" -> 52f
                "heavy_v" -> 16f
                "pistol", "heavy" -> 40f
                else -> b.radius * 2.6f
            }
            val drawH = when (animKey) {
                "shotgun" -> 68f
                "rocket" -> 22f
                "cannon" -> 24f
                "laser" -> 24f
                "flame" -> 42f
                "heavy_v" -> 44f
                "pistol", "heavy" -> 15f
                else -> b.radius * 2.6f
            }
            val dest = RectF(sx - drawW / 2f, b.y - drawH / 2f, sx + drawW / 2f, b.y + drawH / 2f)
            val drew = spriteManager.drawAnimationFrame(canvas, fx.bulletSheet, anim, b.age, dest, facingR)
            if (!drew) {
                rectPaint.color = if (b.fromPlayer) Color.YELLOW else Color.parseColor("#FF5252")
                canvas.drawCircle(sx, b.y, b.radius, rectPaint)
            }
        }

        // Draw spinning grenades & Slug Cannon shells using bullet.png
        for (g in grenades) {
            val sx = g.x - cameraX
            val animKey = if (g.isSlugCannon) "cannon" else "grenade"
            val anim = fx.bulletAnimations[animKey]
            val w = if (g.isSlugCannon) 56f else 28f
            val h = if (g.isSlugCannon) 28f else 28f
            val dest = RectF(sx - w / 2f, g.y - h / 2f, sx + w / 2f, g.y + h / 2f)
            val drew = spriteManager.drawAnimationFrame(canvas, fx.bulletSheet, anim, g.age, dest, g.vx >= 0f)
            if (!drew) {
                rectPaint.color = if (g.isSlugCannon) Color.parseColor("#FF3D00") else Color.parseColor("#FF9800")
                canvas.drawCircle(sx, g.y, if (g.isSlugCannon) 12f else 9f, rectPaint)
            }
        }

        // Draw sprite explosions using expload.png
        for (ex in explosions) {
            val sx = ex.x - cameraX
            val anim = fx.explosions[if (ex.isBig) "big" else "small"]
            val size = ex.maxRadius * 1.55f
            val dest = RectF(sx - size * 0.5f, ex.y - size * 0.72f, sx + size * 0.5f, ex.y + size * 0.28f)
            val drew = spriteManager.drawAnimationFrame(canvas, fx.explosionSheet, anim, ex.timer, dest, facingRight = true)
            if (!drew) {
                val progress = (ex.timer / ex.duration).coerceIn(0f, 1f)
                val r = ex.maxRadius * progress
                val alpha = ((1f - progress) * 230f).toInt().coerceIn(0, 255)
                rectPaint.color = Color.argb(alpha, 255, 140, 0)
                canvas.drawCircle(sx, ex.y, r, rectPaint)
            }
        }

        // Flash classic GO! arrow when screen is clear of enemies and more area remains
        val anyEnemyOnScreen = enemies.any { !it.isDead && it.x > cameraX - 40f && it.x < cameraX + VIRTUAL_W + 80f }
        if (!anyEnemyOnScreen && cameraX < activeAreaLength - VIRTUAL_W - 80f && ((missionTimeSec * 4f).toInt() % 2 == 0)) {
            val goRect = fx.goBadge
            val exSheet = spriteManager.getBitmap(fx.explosionSheet)
            if (goRect != null && exSheet != null) {
                canvas.drawBitmap(exSheet, goRect.toRect(), RectF(VIRTUAL_W - 104f, 128f, VIRTUAL_W - 24f, 208f), pixelPaint)
            }
        }

        // Draw AREA / BOSS transition banner
        if (areaBannerTimer > 0f && areaBannerText.isNotBlank()) {
            rectPaint.color = Color.argb(175, 0, 0, 0)
            canvas.drawRect(0f, VIRTUAL_H * 0.38f, VIRTUAL_W, VIRTUAL_H * 0.56f, rectPaint)
            textPaint.textAlign = Paint.Align.CENTER
            textPaint.color = if (areaBannerText.contains("BOSS")) Color.parseColor("#FF5252") else Color.parseColor("#FDD835")
            textPaint.textSize = 44f
            canvas.drawText(areaBannerText, VIRTUAL_W / 2f, VIRTUAL_H * 0.50f, textPaint)
        }

        // Draw floating reward texts
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = 18f
        for (ft in floatingTexts) {
            textPaint.color = ft.color
            canvas.drawText(ft.text, ft.x - cameraX, ft.y, textPaint)
        }

        drawHud(canvas, activeBoss)

        val showSlugBtn = player.ridingSlug != null || nearbySlug != null
        val slugLabel = if (player.ridingSlug != null) "OUT" else "IN"
        touchControls.draw(canvas, debugMode, showSlugBtn = showSlugBtn, slugLabel = slugLabel)
    }

    private fun drawStageBackground(canvas: Canvas) {
        bgPaint.color = activeStage.skyColor
        canvas.drawRect(0f, 0f, VIRTUAL_W, VIRTUAL_H, bgPaint)

        val totalAreas = activeStage.tileMaps.size.coerceAtLeast(1)
        val isBossArea = (currentAreaIndex == totalAreas - 1) && activeStage.bossBg.isNotBlank()

        if (isBossArea) {
            val bossBgBmp = spriteManager.getBitmap(activeStage.bossBg)
            if (bossBgBmp != null) {
                val src = Rect(0, 0, bossBgBmp.width, bossBgBmp.height)
                canvas.drawBitmap(bossBgBmp, src, RectF(0f, 0f, VIRTUAL_W, VIRTUAL_H), pixelPaint)
            }
        } else {
            for (layer in activeStage.layers) {
                val bmp = spriteManager.getBitmap(layer.image) ?: continue
                val src = layer.srcRect?.toRect() ?: Rect(0, 0, bmp.width, bmp.height)
                val srcW = src.width().coerceAtLeast(1)
                val srcH = src.height().coerceAtLeast(1)
                val scale = VIRTUAL_H / srcH.toFloat()
                val tileW = srcW * scale
                val offset = -((cameraX * layer.scrollFactor) % tileW)
                var x = offset
                while (x < VIRTUAL_W) {
                    canvas.drawBitmap(bmp, src, RectF(x, 0f, x + tileW, VIRTUAL_H), pixelPaint)
                    x += tileW
                }
            }
        }

        // Render the active area's decoded Metal Slug tilemap (Part 1, Part 2, Part 3, or Part 4 Boss Arena)
        val activeMapPath = activeStage.tileMaps.getOrNull(currentAreaIndex) ?: ""
        val drewTileMap = tileMapRenderer.draw(
            canvas = canvas,
            mapAssetPath = activeMapPath,
            tileSetAssetPath = activeStage.tileSet,
            cameraX = cameraX,
            virtualW = VIRTUAL_W,
            virtualH = VIRTUAL_H
        )

        if (!drewTileMap) {
            rectPaint.color = activeStage.groundColor
            canvas.drawRect(0f, activeGroundY, VIRTUAL_W, VIRTUAL_H, rectPaint)
            rectPaint.color = Color.argb(90, 0, 0, 0)
            canvas.drawRect(0f, activeGroundY, VIRTUAL_W, activeGroundY + 7f, rectPaint)
        }
    }

    private fun drawHud(canvas: Canvas, activeBoss: EnemyEntity?) {
        // Top-left player, weapon, POW icons & Slug status
        val hudH = if (player.ridingSlug != null) 114f else 94f
        rectPaint.color = Color.argb(170, 0, 0, 0)
        canvas.drawRoundRect(RectF(14f, 12f, 395f, 12f + hudH), 10f, 10f, rectPaint)

        val areaLabel = if (currentAreaIndex >= activeStage.tileMaps.size - 1) "BOSS" else "AREA ${currentAreaIndex + 1}/3"
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = Color.parseColor("#FDD835")
        textPaint.textSize = 16f
        canvas.drawText("${player.config.name}  $areaLabel  SCORE:$score", 24f, 34f, textPaint)

        // Player HP bar
        val hpRatio = (player.hp.toFloat() / player.config.maxHp).coerceIn(0f, 1f)
        rectPaint.color = Color.DKGRAY
        canvas.drawRect(24f, 42f, 194f, 56f, rectPaint)
        rectPaint.color = if (hpRatio > 0.35f) Color.parseColor("#43A047") else Color.RED
        canvas.drawRect(24f, 42f, 24f + 170f * hpRatio, 56f, rectPaint)

        // Active Weapon badge + Ammo + Bombs
        val ammoLabel = if (player.weapon == WeaponType.PISTOL) "INF" else "${player.weaponAmmo}"
        textPaint.color = Color.WHITE
        textPaint.textSize = 14f
        canvas.drawText("ARMS:${player.weapon.code}($ammoLabel)  BMB:${player.grenades}", 204f, 55f, textPaint)

        // Weapon icon box if holding a special weapon
        val itemSheet = spriteManager.getBitmap(specials.effects.itemSheet)
        val wIcon = specials.effects.itemIcons[player.weapon.code]
        if (itemSheet != null && wIcon != null) {
            canvas.drawBitmap(itemSheet, wIcon.toRect(), RectF(352f, 18f, 386f, 50f), pixelPaint)
        }

        // Rescued POW icons (font.png) row!
        textPaint.color = Color.parseColor("#FDD835")
        textPaint.textSize = 13f
        canvas.drawText("POW:", 24f, 82f, textPaint)
        val powIconBmp = spriteManager.getBitmap(specials.prisoner.hudIcon)
        if (powIconBmp != null) {
            val src = Rect(0, 0, powIconBmp.width, powIconBmp.height)
            for (i in 0 until totalPows) {
                val ix = 68f + i * 24f
                val dest = RectF(ix, 65f, ix + 20f, 85f)
                if (i < rescuedCount) {
                    canvas.drawBitmap(powIconBmp, src, dest, pixelPaint)
                } else {
                    rectPaint.color = Color.argb(90, 255, 255, 255)
                    canvas.drawRect(dest, rectPaint)
                }
            }
        } else {
            canvas.drawText("$rescuedCount/$totalPows", 68f, 82f, textPaint)
        }

        // Metal Slug armor bar if piloting
        player.ridingSlug?.let { slug ->
            val slugRatio = (slug.hp.toFloat() / slug.config.maxHp).coerceIn(0f, 1f)
            textPaint.color = Color.CYAN
            textPaint.textSize = 13f
            canvas.drawText("SLUG ARMOR", 24f, 108f, textPaint)
            rectPaint.color = Color.DKGRAY
            canvas.drawRect(118f, 96f, 350f, 109f, rectPaint)
            rectPaint.color = Color.CYAN
            canvas.drawRect(118f, 96f, 118f + 232f * slugRatio, 109f, rectPaint)
        }

        // Boss HP bar at top-center
        if (activeBoss != null) {
            val barRect = RectF(405f, 14f, 745f, 54f)
            rectPaint.color = Color.argb(180, 20, 0, 0)
            canvas.drawRoundRect(barRect, 8f, 8f, rectPaint)

            textPaint.textAlign = Paint.Align.CENTER
            textPaint.color = Color.parseColor("#FF5252")
            textPaint.textSize = 13f
            canvas.drawText(activeBoss.config.name, barRect.centerX(), 30f, textPaint)

            val bRatio = (activeBoss.hp.toFloat() / activeBoss.config.hp).coerceIn(0f, 1f)
            rectPaint.color = Color.DKGRAY
            canvas.drawRect(barRect.left + 10f, 36f, barRect.right - 10f, 48f, rectPaint)
            rectPaint.color = Color.parseColor("#FF1744")
            canvas.drawRect(barRect.left + 10f, 36f, barRect.left + 10f + (barRect.width() - 20f) * bRatio, 48f, rectPaint)
        }

        if (debugMode) {
            val activeMapPath = activeStage.tileMaps.getOrNull(currentAreaIndex) ?: ""
            tileMapRenderer.drawDebugGrid(canvas, activeMapPath, cameraX, VIRTUAL_W, VIRTUAL_H)
            textPaint.textAlign = Paint.Align.LEFT
            textPaint.color = Color.GREEN
            textPaint.textSize = 14f
            canvas.drawText(
                "DBG | X:${player.x.toInt()} Y:${player.y.toInt()} CAM:${cameraX.toInt()} SCALE:${"%.2f".format(viewportScale)} ANIM:${player.currentAnim}",
                16f,
                122f,
                textPaint
            )
            debugPaint.color = Color.CYAN
            canvas.drawLine(0f, activeGroundY, VIRTUAL_W, activeGroundY, debugPaint)
        }
    }

    private fun drawOverlay(canvas: Canvas, title: String, primaryLabel: String, secondaryLabel: String) {
        bgPaint.color = Color.argb(185, 0, 0, 0)
        canvas.drawRect(0f, 0f, VIRTUAL_W, VIRTUAL_H, bgPaint)

        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = Color.parseColor("#FDD835")
        textPaint.textSize = 30f
        canvas.drawText(title, VIRTUAL_W / 2f, 220f, textPaint)

        drawMenuButton(canvas, overlayPrimaryBtn, primaryLabel, Color.parseColor("#E53935"))
        drawMenuButton(canvas, overlaySecondaryBtn, secondaryLabel, Color.parseColor("#37474F"))
    }

    private fun drawMenuButton(canvas: Canvas, rect: RectF, label: String, color: Int) {
        rectPaint.color = color
        canvas.drawRoundRect(rect, 14f, 14f, rectPaint)
        strokePaint.color = Color.WHITE
        canvas.drawRoundRect(rect, 14f, 14f, strokePaint)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = Color.WHITE
        textPaint.textSize = 24f
        canvas.drawText(label, rect.centerX(), rect.centerY() + 8f, textPaint)
    }
}
