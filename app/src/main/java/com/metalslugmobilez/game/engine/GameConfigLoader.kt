package com.metalslugmobilez.game.engine

import android.content.Context
import com.metalslugmobilez.game.model.AnimationDef
import com.metalslugmobilez.game.model.CharacterConfig
import com.metalslugmobilez.game.model.EffectsConfig
import com.metalslugmobilez.game.model.EnemyConfig
import com.metalslugmobilez.game.model.EnemySpawnConfig
import com.metalslugmobilez.game.model.FrameRect
import com.metalslugmobilez.game.model.MetalSlugConfig
import com.metalslugmobilez.game.model.ParallaxLayerConfig
import com.metalslugmobilez.game.model.PlatformConfig
import com.metalslugmobilez.game.model.PrisonerConfig
import com.metalslugmobilez.game.model.SpecialsConfig
import com.metalslugmobilez.game.model.StageConfig
import com.metalslugmobilez.game.model.parseHexColor
import org.json.JSONObject

class GameConfigLoader(private val context: Context) {

    fun loadCharacters(): List<CharacterConfig> {
        val root = JSONObject(readAssetText("config/characters.json"))
        val arr = root.getJSONArray("characters")
        val list = mutableListOf<CharacterConfig>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            list.add(
                CharacterConfig(
                    id = obj.getString("id"),
                    name = obj.getString("name"),
                    role = obj.optString("role", "Soldier"),
                    accentColor = parseHexColor(obj.optString("accentColor", "#E53935")),
                    speed = obj.optDouble("speed", 250.0).toFloat(),
                    jumpForce = obj.optDouble("jumpForce", 620.0).toFloat(),
                    maxHp = obj.optInt("maxHp", 100),
                    fireRateMs = obj.optLong("fireRateMs", 170L),
                    grenades = obj.optInt("grenades", 10),
                    renderWidth = obj.optDouble("renderWidth", 64.0).toFloat(),
                    renderHeight = obj.optDouble("renderHeight", 78.0).toFloat(),
                    twoPartSprite = obj.optBoolean("twoPartSprite", false),
                    pixelScale = obj.optDouble("pixelScale", 0.0).toFloat(),
                    waistRatio = obj.optDouble("waistRatio", 0.76).toFloat(),
                    torsoOffsetX = obj.optDouble("torsoOffsetX", 4.0).toFloat(),
                    torsoOffsetY = obj.optDouble("torsoOffsetY", 0.0).toFloat(),
                    selectPortrait = obj.optString("selectPortrait", ""),
                    spriteSheet = obj.optString("spriteSheet", ""),
                    animations = parseAnimations(obj.optJSONObject("animations"))
                )
            )
        }
        return list
    }

    fun loadEnemies(): Map<String, EnemyConfig> {
        val root = JSONObject(readAssetText("config/enemies.json"))
        val arr = root.getJSONArray("enemies")
        val map = mutableMapOf<String, EnemyConfig>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val enemy = EnemyConfig(
                id = obj.getString("id"),
                name = obj.getString("name"),
                accentColor = parseHexColor(obj.optString("accentColor", "#558B2F")),
                hp = obj.optInt("hp", 30),
                speed = obj.optDouble("speed", 100.0).toFloat(),
                detectRange = obj.optDouble("detectRange", 520.0).toFloat(),
                fireRange = obj.optDouble("fireRange", 380.0).toFloat(),
                fireCooldownMs = obj.optLong("fireCooldownMs", 1400L),
                bulletSpeed = obj.optDouble("bulletSpeed", 340.0).toFloat(),
                damage = obj.optInt("damage", 12),
                scoreValue = obj.optInt("scoreValue", 100),
                renderWidth = obj.optDouble("renderWidth", 58.0).toFloat(),
                renderHeight = obj.optDouble("renderHeight", 72.0).toFloat(),
                pixelScale = obj.optDouble("pixelScale", 0.0).toFloat(),
                spriteFacesLeft = obj.optBoolean("spriteFacesLeft", false),
                isFlying = obj.optBoolean("isFlying", false),
                flyHeight = obj.optDouble("flyHeight", 0.0).toFloat(),
                isBoss = obj.optBoolean("isBoss", false),
                bulletType = obj.optString("bulletType", "bullet"),
                spriteSheet = obj.optString("spriteSheet", ""),
                animations = parseAnimations(obj.optJSONObject("animations"))
            )
            map[enemy.id] = enemy
        }
        return map
    }

    fun loadStages(): List<StageConfig> {
        val root = JSONObject(readAssetText("config/stages.json"))
        val arr = root.getJSONArray("stages")
        val list = mutableListOf<StageConfig>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)

            val layers = mutableListOf<ParallaxLayerConfig>()
            val layersArr = obj.optJSONArray("layers")
            if (layersArr != null) {
                for (j in 0 until layersArr.length()) {
                    val lObj = layersArr.getJSONObject(j)
                    layers.add(
                        ParallaxLayerConfig(
                            image = lObj.getString("image"),
                            scrollFactor = lObj.optDouble("scrollFactor", 0.5).toFloat(),
                            srcRect = parseFrameRect(lObj.optJSONObject("srcRect"))
                        )
                    )
                }
            }

            val platforms = mutableListOf<PlatformConfig>()
            val platArr = obj.optJSONArray("platforms")
            if (platArr != null) {
                for (j in 0 until platArr.length()) {
                    val pObj = platArr.getJSONObject(j)
                    platforms.add(
                        PlatformConfig(
                            x = pObj.getDouble("x").toFloat(),
                            y = pObj.getDouble("y").toFloat(),
                            w = pObj.getDouble("w").toFloat(),
                            h = pObj.optDouble("h", 18.0).toFloat()
                        )
                    )
                }
            }

            val slugSpawns = mutableListOf<Float>()
            val slugArr = obj.optJSONArray("slugSpawns")
            if (slugArr != null) {
                for (j in 0 until slugArr.length()) {
                    slugSpawns.add(slugArr.getJSONObject(j).getDouble("x").toFloat())
                }
            }

            val powSpawns = mutableListOf<Float>()
            val powArr = obj.optJSONArray("powSpawns")
            if (powArr != null) {
                for (j in 0 until powArr.length()) {
                    powSpawns.add(powArr.getJSONObject(j).getDouble("x").toFloat())
                }
            }

            val spawns = mutableListOf<EnemySpawnConfig>()
            val spawnArr = obj.optJSONArray("spawns")
            if (spawnArr != null) {
                for (j in 0 until spawnArr.length()) {
                    val sObj = spawnArr.getJSONObject(j)
                    spawns.add(
                        EnemySpawnConfig(
                            enemyId = sObj.getString("enemyId"),
                            x = sObj.getDouble("x").toFloat(),
                            patrolRange = sObj.optDouble("patrolRange", 120.0).toFloat()
                        )
                    )
                }
            }

            val tileMaps = mutableListOf<String>()
            val tmArr = obj.optJSONArray("tileMaps")
            if (tmArr != null) {
                for (j in 0 until tmArr.length()) {
                    tileMaps.add(tmArr.getString(j))
                }
            } else {
                val single = obj.optString("tileMap", "")
                if (single.isNotBlank()) tileMaps.add(single)
            }

            list.add(
                StageConfig(
                    id = obj.getString("id"),
                    name = obj.getString("name"),
                    subtitle = obj.optString("subtitle", ""),
                    length = obj.optDouble("length", 3200.0).toFloat(),
                    groundY = obj.optDouble("groundY", 440.0).toFloat(),
                    groundRow = obj.optInt("groundRow", -1),
                    skyColor = parseHexColor(obj.optString("skyColor", "#264653")),
                    midColor = parseHexColor(obj.optString("midColor", "#2A9D8F")),
                    groundColor = parseHexColor(obj.optString("groundColor", "#3E5641")),
                    bannerImage = obj.optString("bannerImage", ""),
                    bannerRect = parseFrameRect(obj.optJSONObject("bannerRect")),
                    tileMaps = tileMaps,
                    tileSet = obj.optString("tileSet", ""),
                    bgm = obj.optString("bgm", ""),
                    bossBgm = obj.optString("bossBgm", ""),
                    bossId = obj.optString("bossId", ""),
                    bossBg = obj.optString("bossBg", ""),
                    layers = layers,
                    platforms = platforms,
                    slugSpawns = slugSpawns,
                    powSpawns = powSpawns,
                    spawns = spawns
                )
            )
        }
        return list
    }

    fun loadSpecials(): SpecialsConfig {
        val root = JSONObject(readAssetText("config/specials.json"))
        val slugObj = root.getJSONObject("metalSlug")
        val powObj = root.getJSONObject("prisoner")

        val metalSlug = MetalSlugConfig(
            spriteSheet = slugObj.getString("spriteSheet"),
            maxHp = slugObj.optInt("maxHp", 180),
            speed = slugObj.optDouble("speed", 295.0).toFloat(),
            jumpForce = slugObj.optDouble("jumpForce", 560.0).toFloat(),
            vulcanRateMs = slugObj.optLong("vulcanRateMs", 95L),
            cannonRateMs = slugObj.optLong("cannonRateMs", 650L),
            renderWidth = slugObj.optDouble("renderWidth", 134.0).toFloat(),
            renderHeight = slugObj.optDouble("renderHeight", 106.0).toFloat(),
            pixelScale = slugObj.optDouble("pixelScale", 0.0).toFloat(),
            inBadge = parseFrameRect(slugObj.optJSONObject("inBadge")),
            outBadge = parseFrameRect(slugObj.optJSONObject("outBadge")),
            animations = parseAnimations(slugObj.optJSONObject("animations"))
        )

        val prisoner = PrisonerConfig(
            spriteSheet = powObj.getString("spriteSheet"),
            hudIcon = powObj.optString("hudIcon", ""),
            renderWidth = powObj.optDouble("renderWidth", 58.0).toFloat(),
            renderHeight = powObj.optDouble("renderHeight", 64.0).toFloat(),
            pixelScale = powObj.optDouble("pixelScale", 0.0).toFloat(),
            scoreReward = powObj.optInt("scoreReward", 500),
            hpReward = powObj.optInt("hpReward", 25),
            grenadeReward = powObj.optInt("grenadeReward", 4),
            animations = parseAnimations(powObj.optJSONObject("animations"))
        )

        val fxObj = root.getJSONObject("effects")
        val itemIconsMap = mutableMapOf<String, FrameRect>()
        val iconsJson = fxObj.optJSONObject("itemIcons")
        if (iconsJson != null) {
            val keys = iconsJson.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                parseFrameRect(iconsJson.optJSONObject(k))?.let { itemIconsMap[k] = it }
            }
        }
        val effects = EffectsConfig(
            bulletSheet = fxObj.getString("bulletSheet"),
            explosionSheet = fxObj.getString("explosionSheet"),
            itemSheet = fxObj.getString("itemSheet"),
            goBadge = parseFrameRect(fxObj.optJSONObject("goBadge")),
            itemIcons = itemIconsMap,
            bulletAnimations = parseAnimations(fxObj.optJSONObject("bulletAnimations")),
            explosions = parseAnimations(fxObj.optJSONObject("explosions"))
        )

        return SpecialsConfig(metalSlug = metalSlug, prisoner = prisoner, effects = effects)
    }

    private fun parseFrameRect(obj: JSONObject?): FrameRect? {
        if (obj == null) return null
        return FrameRect(
            x = obj.getInt("x"),
            y = obj.getInt("y"),
            w = obj.getInt("w"),
            h = obj.getInt("h"),
            ox = obj.optInt("ox", 0),
            oy = obj.optInt("oy", 0)
        )
    }

    private fun parseAnimations(animObj: JSONObject?): Map<String, AnimationDef> {
        val result = mutableMapOf<String, AnimationDef>()
        if (animObj == null) return result
        val keys = animObj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val defObj = animObj.getJSONObject(key)
            val fps = defObj.optDouble("fps", 8.0).toFloat()
            val loop = defObj.optBoolean("loop", true)
            val framesArr = defObj.optJSONArray("frames")
            val frames = mutableListOf<FrameRect>()
            if (framesArr != null) {
                for (i in 0 until framesArr.length()) {
                    val f = framesArr.getJSONObject(i)
                    frames.add(
                        FrameRect(
                            x = f.getInt("x"),
                            y = f.getInt("y"),
                            w = f.getInt("w"),
                            h = f.getInt("h"),
                            ox = f.optInt("ox", 0),
                            oy = f.optInt("oy", 0)
                        )
                    )
                }
            }
            if (frames.isNotEmpty()) {
                result[key] = AnimationDef(fps = fps, loop = loop, frames = frames)
            }
        }
        return result
    }

    private fun readAssetText(assetPath: String): String {
        return context.assets.open(assetPath).bufferedReader().use { it.readText() }
    }
}
