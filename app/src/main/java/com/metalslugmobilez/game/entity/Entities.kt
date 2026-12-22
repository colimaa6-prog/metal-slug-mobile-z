package com.metalslugmobilez.game.entity

import android.graphics.Color
import android.graphics.RectF
import com.metalslugmobilez.game.model.CharacterConfig
import com.metalslugmobilez.game.model.EnemyConfig
import com.metalslugmobilez.game.model.MetalSlugConfig
import com.metalslugmobilez.game.model.PrisonerConfig

enum class WeaponType(
    val code: String,
    val displayName: String,
    val fireRateMs: Long,
    val damage: Int,
    val defaultAmmo: Int
) {
    PISTOL("P", "PISTOL", 170L, 16, -1),
    HEAVY("H", "HEAVY MACHINE GUN", 85L, 18, 140),
    ROCKET("R", "ROCKET LAUNCHER", 320L, 55, 25),
    SHOTGUN("S", "SHOTGUN", 420L, 70, 20),
    FLAME("F", "FLAME SHOT", 180L, 34, 40),
    LASER("L", "LASER GUN", 110L, 28, 70)
}

class PlayerEntity(
    val config: CharacterConfig,
    var x: Float,
    var y: Float
) {
    var vx: Float = 0f
    var vy: Float = 0f
    var hp: Int = config.maxHp
    var grenades: Int = config.grenades
    var weapon: WeaponType = WeaponType.PISTOL
    var weaponAmmo: Int = -1
    var facingRight: Boolean = true
    var onGround: Boolean = true
    var crouching: Boolean = false
    var aimUp: Boolean = false
    var ridingSlug: MetalSlugEntity? = null

    var currentAnim: String = "idle"
    var animTime: Float = 0f
    var legsAnim: String = "legs_idle"
    var legsAnimTime: Float = 0f
    var lastShotTimeMs: Long = 0L
    var shootAnimTimer: Float = 0f
    var invulnerableTimer: Float = 0f

    val isDead: Boolean get() = hp <= 0

    fun currentHeight(): Float = if (crouching && onGround) config.renderHeight * 0.65f else config.renderHeight

    fun getHitbox(): RectF {
        ridingSlug?.let { return it.getHitbox() }
        val h = currentHeight()
        val padX = config.renderWidth * 0.18f
        return RectF(x + padX, y - h, x + config.renderWidth - padX, y)
    }

    fun getDrawRect(): RectF {
        val h = currentHeight()
        return RectF(x, y - h, x + config.renderWidth, y)
    }

    fun setAnimation(name: String) {
        if (currentAnim != name) {
            currentAnim = name
            animTime = 0f
        }
    }

    fun setLegsAnimation(name: String) {
        if (legsAnim != name) {
            legsAnim = name
            legsAnimTime = 0f
        }
    }
}

class MetalSlugEntity(
    val config: MetalSlugConfig,
    var x: Float,
    var y: Float
) {
    var vx: Float = 0f
    var vy: Float = 0f
    var hp: Int = config.maxHp
    var facingRight: Boolean = true
    var onGround: Boolean = true
    var occupied: Boolean = false
    var destroyed: Boolean = false
    var currentAnim: String = "idle"
    var animTime: Float = 0f
    var shootAnimTimer: Float = 0f
    var lastCannonTimeMs: Long = 0L

    fun getHitbox(): RectF = RectF(x + 10f, y - config.renderHeight + 10f, x + config.renderWidth - 10f, y)

    fun getDrawRect(): RectF = RectF(x, y - config.renderHeight, x + config.renderWidth, y)

    fun setAnimation(name: String) {
        if (currentAnim != name) {
            currentAnim = name
            animTime = 0f
        }
    }
}

class PrisonerEntity(
    val config: PrisonerConfig,
    var x: Float,
    var y: Float
) {
    enum class PowState { TIED, UNTYING, FLEEING, GONE }

    var state: PowState = PowState.TIED
    var animTime: Float = 0f
    var stateTimer: Float = 0f

    fun getHitbox(): RectF = RectF(x + 6f, y - config.renderHeight, x + config.renderWidth - 6f, y)

    fun getDrawRect(): RectF = RectF(x, y - config.renderHeight, x + config.renderWidth, y)
}

class EnemyEntity(
    val config: EnemyConfig,
    val spawnX: Float,
    val patrolRange: Float,
    var x: Float,
    var y: Float,
    val baseY: Float
) {
    var vx: Float = 0f
    var hp: Int = config.hp
    var facingRight: Boolean = false
    var patrolDir: Int = -1
    var currentAnim: String = "idle"
    var animTime: Float = 0f
    var hoverPhase: Float = (spawnX % 100f) / 15f
    var lastShotTimeMs: Long = 0L
    var hitFlashTimer: Float = 0f
    var deathTimer: Float = 0f
    var isDead: Boolean = false
    var removed: Boolean = false

    fun getHitbox(): RectF {
        val padX = config.renderWidth * 0.12f
        val padY = config.renderHeight * 0.08f
        return RectF(x + padX, y - config.renderHeight + padY, x + config.renderWidth - padX, y)
    }

    fun getDrawRect(): RectF {
        return RectF(x, y - config.renderHeight, x + config.renderWidth, y)
    }

    fun setAnimation(name: String) {
        if (currentAnim != name) {
            currentAnim = name
            animTime = 0f
        }
    }
}

data class Bullet(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val fromPlayer: Boolean,
    val damage: Int,
    var lifeSec: Float = 2.0f,
    val radius: Float = 6f,
    val bulletType: String = "pistol",
    val gravity: Float = 0f,
    val piercing: Boolean = false,
    val explosiveRadius: Float = 0f,
    var age: Float = 0f
) {
    fun getRect(): RectF = RectF(x - radius, y - radius, x + radius, y + radius)
}

data class Grenade(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var fuseSec: Float = 1.4f,
    val blastRadius: Float = 115f,
    val damage: Int = 70,
    val isSlugCannon: Boolean = false,
    var age: Float = 0f
)

data class Explosion(
    val x: Float,
    val y: Float,
    val maxRadius: Float,
    var timer: Float = 0f,
    val duration: Float = 0.42f,
    val isBig: Boolean = true
) {
    val isFinished: Boolean get() = timer >= duration
}

data class PickupItemEntity(
    val itemType: String,
    var x: Float,
    var y: Float,
    var vy: Float = -240f,
    var collected: Boolean = false
) {
    fun getRect(): RectF = RectF(x - 24f, y - 46f, x + 24f, y)
}

data class FloatingText(
    var x: Float,
    var y: Float,
    val text: String,
    val color: Int = Color.YELLOW,
    var lifeSec: Float = 1.3f
)
