package com.atian.gaugeroulette.scene

import com.atian.gaugeroulette.game.ItemType
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.resource.UnlitMaterial

/** 九种道具与霰弹的 3D 微缩模型构建器（全部程序化建模，无外部版权资源） */
object ItemModels {

    /** 构建一颗 12 号霰弹：底火黄铜底座 + 彩色弹壳 */
    fun shellShell(live: Boolean): Entity {
        val root = Entity()
        val mat = if (live) Palette.redPlastic else Palette.bluePlastic
        root.cyl(0.016f, 0.011f, Palette.brass, y = 0.008f)
        root.cyl(0.045f, 0.0105f, mat, y = 0.038f)
        return root
    }

    /** 构建道具模型；根节点原点在碰撞中心，方便直接挂 Box 碰撞体 */
    fun build(type: ItemType): Entity {
        val root = Entity()
        when (type) {
            ItemType.MAGNIFIER -> {
                // 黄铜手柄 + 铜圈 + 玻璃镜片
                root.cyl(0.085f, 0.010f, Palette.woodMid, x = -0.055f, y = -0.01f, roll = -48f)
                root.cyl(0.018f, 0.011f, Palette.brass, x = -0.02f, y = 0.012f, roll = -48f)
                root.torus(0.048f, 0.036f, Palette.brass, x = 0.03f, y = 0.03f)
                val glass = MatCache.pbr(0x9AD8E8, metallic = 0.2f, roughness = 0.08f, emissiveHex = 0x15333A)
                root.cyl(0.006f, 0.038f, glass, x = 0.03f, y = 0.03f)
                // 玻璃默认水平圆片（绕 Y 轴厚度），与平放的铜圈一致
            }

            ItemType.BEER -> {
                val canMat = MatCache.pbr(0x1F6B43, metallic = 0.45f, roughness = 0.32f)
                root.cyl(0.115f, 0.034f, canMat, y = 0f)
                root.cyl(0.006f, 0.033f, Palette.steelBright, y = 0.058f)
                root.cyl(0.006f, 0.033f, Palette.steelBright, y = -0.058f)
                root.box(0.025f, 0.004f, 0.012f, Palette.steelBright, y = 0.062f)
                root.box(0.04f, 0.035f, 0.071f, Palette.brass, y = 0.012f) // 标签条
            }

            ItemType.CIGARETTE -> {
                val packWhite = MatCache.pbr(0xE8E4D8, roughness = 0.65f)
                root.box(0.062f, 0.09f, 0.026f, packWhite)
                root.box(0.064f, 0.022f, 0.028f, Palette.redPlastic, y = 0.032f)
                root.box(0.03f, 0.022f, 0.028f, Palette.tieRed, y = -0.008f)
                // 露出一根烟
                root.cyl(0.075f, 0.0045f, packWhite, x = 0.014f, y = 0.075f, roll = -10f)
            }

            ItemType.HANDSAW -> {
                root.box(0.09f, 0.045f, 0.032f, Palette.woodMid, x = -0.11f)
                root.box(0.05f, 0.018f, 0.034f, Palette.gunmetal, x = -0.11f)
                root.box(0.24f, 0.042f, 0.004f, Palette.steelBright, x = 0.04f)
                // 锯齿感小齿
                for (i in 0 until 12) {
                    root.box(0.012f, 0.009f, 0.004f, Palette.steelBright, x = -0.05f + i * 0.018f, y = -0.023f)
                }
            }

            ItemType.HANDCUFFS -> {
                root.torus(0.042f, 0.032f, Palette.steelBright, x = -0.05f, pitch = 90f)
                root.torus(0.042f, 0.032f, Palette.steelBright, x = 0.05f, pitch = 90f)
                root.box(0.025f, 0.018f, 0.016f, Palette.steelBright, x = -0.01f)
                root.box(0.025f, 0.018f, 0.016f, Palette.steelBright, x = 0.01f)
            }

            ItemType.INVERTER -> {
                val bodyMat = MatCache.pbr(0x252B35, metallic = 0.4f, roughness = 0.45f)
                root.box(0.10f, 0.06f, 0.075f, bodyMat)
                root.cyl(0.026f, 0.024f, Palette.steelDark, x = 0.02f, y = 0.042f)
                val glowBlue = MatCache.unlit(0x3EC6FF)
                root.cyl(0.008f, 0.016f, glowBlue, x = 0.02f, y = 0.057f)
                root.box(0.018f, 0.025f, 0.03f, Palette.brass, x = -0.03f, y = 0.04f)
                root.box(0.012f, 0.012f, 0.012f, glowBlue, x = -0.03f, z = 0.02f, y = 0.035f)
            }

            ItemType.EXPIRED_MEDS -> {
                val amber = MatCache.pbr(0xB8641C, metallic = 0.1f, roughness = 0.25f)
                val label = MatCache.pbr(0xEDE6D2, roughness = 0.8f)
                root.cyl(0.082f, 0.032f, amber)
                root.cyl(0.032f, 0.028f, label)
                root.cyl(0.03f, 0.032f, MatCache.pbr(0xE8E8E8, roughness = 0.4f), y = 0.054f)
            }

            ItemType.BURNER_PHONE -> {
                val plastic = MatCache.pbr(0x1A1C20, metallic = 0.2f, roughness = 0.5f)
                val screen = MatCache.unlit(0x6BCB77)
                root.box(0.058f, 0.12f, 0.024f, plastic, pitch = 70f)
                root.box(0.042f, 0.042f, 0.006f, screen, y = 0.008f, z = -0.012f, pitch = 70f)
                root.box(0.04f, 0.04f, 0.005f, Palette.steelDark, y = -0.022f, z = -0.022f, pitch = 70f)
                root.cyl(0.05f, 0.004f, plastic, x = -0.022f, y = 0.04f, z = 0.04f, pitch = 70f)
            }

            ItemType.ADRENALINE -> {
                val syringeMat = MatCache.pbr(0xE06A1B, metallic = 0.2f, roughness = 0.3f, emissiveHex = 0x3A1500)
                root.cyl(0.095f, 0.013f, syringeMat, pitch = 90f, x = 0.01f)
                root.cyl(0.07f, 0.0025f, Palette.steelBright, pitch = 90f, x = -0.07f)
                root.box(0.036f, 0.004f, 0.025f, syringeMat, x = 0.06f)
                root.cyl(0.03f, 0.004f, Palette.steelDark, pitch = 90f, x = 0.07f)
            }

            ItemType.REMOTE -> {
                // 黑色遥控器 + 红色电源键 + 蓝色按键
                val shell = MatCache.pbr(0x16181D, metallic = 0.25f, roughness = 0.55f)
                root.box(0.062f, 0.115f, 0.022f, shell, pitch = 72f)
                root.cyl(0.014f, 0.006f, MatCache.unlit(0xFF4438), y = 0.045f, z = -0.008f, pitch = 72f)
                root.box(0.024f, 0.012f, 0.006f, MatCache.unlit(0x3EC6FF), y = 0.005f, z = -0.011f, pitch = 72f)
                root.box(0.024f, 0.012f, 0.006f, MatCache.unlit(0x3EC6FF), y = -0.02f, z = -0.011f, pitch = 72f)
            }
        }
        return root
    }

    /** 道具专属音效 */
    fun sfxFor(type: ItemType): com.atian.gaugeroulette.sound.SoundManager.Sfx = when (type) {
        ItemType.MAGNIFIER -> com.atian.gaugeroulette.sound.SoundManager.Sfx.MAGNIFIER
        ItemType.BEER -> com.atian.gaugeroulette.sound.SoundManager.Sfx.BEER
        ItemType.CIGARETTE -> com.atian.gaugeroulette.sound.SoundManager.Sfx.CIGARETTE
        ItemType.HANDSAW -> com.atian.gaugeroulette.sound.SoundManager.Sfx.SAW
        ItemType.HANDCUFFS -> com.atian.gaugeroulette.sound.SoundManager.Sfx.CUFFS
        ItemType.INVERTER -> com.atian.gaugeroulette.sound.SoundManager.Sfx.INVERTER
        ItemType.EXPIRED_MEDS -> com.atian.gaugeroulette.sound.SoundManager.Sfx.ITEM
        ItemType.BURNER_PHONE -> com.atian.gaugeroulette.sound.SoundManager.Sfx.PHONE
        ItemType.ADRENALINE -> com.atian.gaugeroulette.sound.SoundManager.Sfx.ADRENALINE
        ItemType.REMOTE -> com.atian.gaugeroulette.sound.SoundManager.Sfx.INVERTER
    }
}
