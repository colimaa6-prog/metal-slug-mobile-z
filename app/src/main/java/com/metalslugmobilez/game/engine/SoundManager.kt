package com.metalslugmobilez.game.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool

class SoundManager(private val context: Context) {

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(10)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val sfxMap = mutableMapOf<String, Int>()
    private var bgmPlayer: MediaPlayer? = null
    private var currentBgm: String = ""

    init {
        loadSfx("hmgun", "audio/MSOrg1_SE_HMGun.ogg")
        loadSfx("rocket", "audio/MSOrg1_SE_RLnch.ogg")
        loadSfx("shotgun", "audio/MSOrg1_SE_StGun.ogg")
        loadSfx("flame", "audio/MSOrg1_SE_Flame.ogg")
        loadSfx("laser", "audio/MSOrg1_SE_Laser.ogg")
        loadSfx("cannon", "audio/MSOrg1_SE_Can.ogg")
        loadSfx("slug_in", "audio/MSOrg1_SE_MSIn.ogg")
        loadSfx("exp_big", "audio/MS_exp_a.ogg")
        loadSfx("exp_small", "audio/MS_exp_b.ogg")
        loadSfx("thank", "audio/MS_thank.ogg")
        loadSfx("item", "audio/MS_item.ogg")
        loadSfx("enemy_die", "audio/MS_enmdet_a.ogg")
        loadSfx("select", "audio/MS_ent.ogg")
    }

    private fun loadSfx(key: String, assetPath: String) {
        try {
            val afd = context.assets.openFd(assetPath)
            sfxMap[key] = soundPool.load(afd, 1)
            afd.close()
        } catch (_: Exception) {
        }
    }

    fun playSfx(key: String, volume: Float = 0.75f) {
        val id = sfxMap[key] ?: return
        try {
            soundPool.play(id, volume, volume, 1, 0, 1.0f)
        } catch (_: Exception) {
        }
    }

    fun playBgm(assetPath: String, loop: Boolean = true) {
        if (assetPath.isBlank() || assetPath == currentBgm) return
        stopBgm()
        try {
            val afd = context.assets.openFd(assetPath)
            val mp = MediaPlayer()
            mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            mp.isLooping = loop
            mp.setVolume(0.45f, 0.45f)
            mp.prepare()
            mp.start()
            bgmPlayer = mp
            currentBgm = assetPath
        } catch (_: Exception) {
            currentBgm = ""
        }
    }

    fun stopBgm() {
        try {
            bgmPlayer?.stop()
            bgmPlayer?.release()
        } catch (_: Exception) {
        }
        bgmPlayer = null
        currentBgm = ""
    }

    fun pauseBgm() {
        try {
            if (bgmPlayer?.isPlaying == true) bgmPlayer?.pause()
        } catch (_: Exception) {
        }
    }

    fun resumeBgm() {
        try {
            bgmPlayer?.start()
        } catch (_: Exception) {
        }
    }

    fun release() {
        stopBgm()
        soundPool.release()
    }
}
