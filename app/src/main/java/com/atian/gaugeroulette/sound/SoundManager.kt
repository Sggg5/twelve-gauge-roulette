package com.atian.gaugeroulette.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.atian.gaugeroulette.R

/** 游戏音效封装：基于 SoundPool 的低延迟本地 PCM 音效。 */
class SoundManager(context: Context) {
    enum class Sfx { SHOT_LIVE, SHOT_BLANK, PUMP, SHELL_LOAD, ITEM, BEER, SAW, CUFFS, MAGNIFIER, INVERTER, PHONE, ADRENALINE, CIGARETTE, WIN, LOSE }

    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(8)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val ids: Map<Sfx, Int> = mapOf(
        Sfx.SHOT_LIVE to pool.load(context, R.raw.shot_live, 1),
        Sfx.SHOT_BLANK to pool.load(context, R.raw.shot_blank, 1),
        Sfx.PUMP to pool.load(context, R.raw.pump, 1),
        Sfx.SHELL_LOAD to pool.load(context, R.raw.shell_load, 1),
        Sfx.ITEM to pool.load(context, R.raw.item_generic, 1),
        Sfx.BEER to pool.load(context, R.raw.beer, 1),
        Sfx.SAW to pool.load(context, R.raw.saw, 1),
        Sfx.CUFFS to pool.load(context, R.raw.cuffs, 1),
        Sfx.MAGNIFIER to pool.load(context, R.raw.magnifier, 1),
        Sfx.INVERTER to pool.load(context, R.raw.inverter, 1),
        Sfx.PHONE to pool.load(context, R.raw.phone, 1),
        Sfx.ADRENALINE to pool.load(context, R.raw.adrenaline, 1),
        Sfx.CIGARETTE to pool.load(context, R.raw.cigarette, 1),
        Sfx.WIN to pool.load(context, R.raw.win, 1),
        Sfx.LOSE to pool.load(context, R.raw.lose, 1),
    )

    @Volatile
    var enabled: Boolean = true

    fun play(sfx: Sfx, volume: Float = 1f, rate: Float = 1f) {
        if (!enabled) return
        val id = ids[sfx] ?: return
        runCatching { pool.play(id, volume, volume, 1, 0, rate) }
    }

    fun release() {
        runCatching { pool.release() }
    }
}
