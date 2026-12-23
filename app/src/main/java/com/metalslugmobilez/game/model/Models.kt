package com.metalslugmobilez.game.model

import android.graphics.Color
import android.graphics.Rect

data class FrameRect(
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
    val ox: Int = 0,
    val oy: Int = 0
) {
    fun toRect(): Rect = Rect(x, y, x + w, y + h)
}

data class AnimationDef(
    val fps: Float,
    val loop: Boolean,
    val frames: List<FrameRect>
)

data class CharacterConfig(
    val id: String,
    val name: String,
    val role: String,
    val accentColor: Int,
    val speed: Float,
    val jumpForce: Float,
    val maxHp: Int,
    val fireRateMs: Long,
    val grenades: Int,
    val renderWidth: Float,
    val renderHeight: Float,
    val twoPartSprite: Boolean,
    val pixelScale: Float = 0f,
    val waistRatio: Float = 0.56f,
    val torsoOffsetX: Float = 0f,
    val torsoOffsetY: Float = 0f,
    val selectPortrait: String,
    val spriteSheet: String,
    val animations: Map<String, AnimationDef>
)

data class EnemyConfig(
    val id: String,
    val name: String,
    val accentColor: Int,
    val hp: Int,
    val speed: Float,
    val detectRange: Float,
    val fireRange: Float,
    val fireCooldownMs: Long,
    val bulletSpeed: Float,
    val damage: Int,
    val scoreValue: Int,
    val renderWidth: Float,
    val renderHeight: Float,
    val pixelScale: Float = 0f,
    val spriteFacesLeft: Boolean,
    val isFlying: Boolean,
    val flyHeight: Float,
    val isBoss: Boolean,
    val bulletType: String,
    val spriteSheet: String,
    val animations: Map<String, AnimationDef>
)

data class ParallaxLayerConfig(
    val image: String,
    val scrollFactor: Float,
    val srcRect: FrameRect? = null
)

data class PlatformConfig(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float
)

data class EnemySpawnConfig(
    val enemyId: String,
    val x: Float,
    val patrolRange: Float
)

data class StageConfig(
    val id: String,
    val name: String,
    val subtitle: String,
    val length: Float,
    val groundY: Float,
    val groundRow: Int = -1,
    val skyColor: Int,
    val midColor: Int,
    val groundColor: Int,
    val bannerImage: String,
    val bannerRect: FrameRect?,
    val tileMaps: List<String>,
    val tileSet: String,
    val bgm: String,
    val bossBgm: String,
    val bossId: String,
    val bossBg: String,
    val layers: List<ParallaxLayerConfig>,
    val platforms: List<PlatformConfig>,
    val slugSpawns: List<Float>,
    val powSpawns: List<Float>,
    val spawns: List<EnemySpawnConfig>
)

data class MetalSlugConfig(
    val spriteSheet: String,
    val maxHp: Int,
    val speed: Float,
    val jumpForce: Float,
    val vulcanRateMs: Long,
    val cannonRateMs: Long,
    val renderWidth: Float,
    val renderHeight: Float,
    val pixelScale: Float = 0f,
    val inBadge: FrameRect?,
    val outBadge: FrameRect?,
    val animations: Map<String, AnimationDef>
)

data class PrisonerConfig(
    val spriteSheet: String,
    val hudIcon: String,
    val renderWidth: Float,
    val renderHeight: Float,
    val pixelScale: Float = 0f,
    val scoreReward: Int,
    val hpReward: Int,
    val grenadeReward: Int,
    val animations: Map<String, AnimationDef>
)

data class EffectsConfig(
    val bulletSheet: String,
    val explosionSheet: String,
    val itemSheet: String,
    val goBadge: FrameRect?,
    val itemIcons: Map<String, FrameRect>,
    val bulletAnimations: Map<String, AnimationDef>,
    val explosions: Map<String, AnimationDef>
)

data class SpecialsConfig(
    val metalSlug: MetalSlugConfig,
    val prisoner: PrisonerConfig,
    val effects: EffectsConfig
)

fun parseHexColor(hex: String, fallback: Int = Color.GRAY): Int {
    return try {
        Color.parseColor(hex)
    } catch (_: IllegalArgumentException) {
        fallback
    }
}
