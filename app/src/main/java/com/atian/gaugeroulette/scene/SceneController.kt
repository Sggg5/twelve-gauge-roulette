package com.atian.gaugeroulette.scene

import com.atian.gaugeroulette.game.ItemType
import com.atian.gaugeroulette.game.LogKind
import com.atian.gaugeroulette.game.LogLine
import com.atian.gaugeroulette.game.ShellType
import com.atian.gaugeroulette.game.ShotInfo
import com.atian.gaugeroulette.game.GameState
import com.atian.gaugeroulette.game.Turn
import android.util.Log
import com.atian.gaugeroulette.sound.SoundManager
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.AttachmentPanelComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.tracking.hmd.HMDTrackingProvider
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class Pose(
    val pos: Vector3,
    val pitch: Float = 0f,
    val yaw: Float = 0f,
    val roll: Float = 0f,
)

/**
 * 管理 SpatialView 内的全部 3D 实体、面板挂载与射击/道具动画。
 * 所有方法都在主线程（Compose 协程）调用。
 */
class SceneController(
    private val sound: SoundManager,
) {
    private var content: SpatialViewContent? = null
    private lateinit var room: RoomRefs
    private lateinit var dealer: DealerRig
    private lateinit var gun: ShotgunRig

    private val itemSlots = arrayOfNulls<Entity>(8)
    private val slotTypes = arrayOfNulls<ItemType>(8)
    private val liveShells = mutableListOf<Entity>()
    private val blankShells = mutableListOf<Entity>()

    private val panelAnchors = HashMap<String, Entity>()
    private val panelBasePos = HashMap<String, Triple<Vector3, Float, Float>>()
    private val attachedPanelIds = HashSet<String>()
    private lateinit var worldRoot: Entity
    private var hmdProvider: HMDTrackingProvider? = null

    private var initialized = false

    companion object {
        /** 玩家双眼在场景局部坐标中的舒适视高（桌面 y=0.82 位于其下方约 0.54m） */
        const val EYE_LOCAL_Y = 1.36f
        const val OVERHEAD_BASE_LUMEN = 7600f
        const val RIM_BASE_LUMEN = 1800f

        val GUN_REST = Pose(Vector3(0f, 0.89f, -1.24f), 0f, 78f, 0f)
        val GUN_PLAYER_AT_DEALER = Pose(Vector3(0.04f, 1.03f, -0.80f), 8f, 0f, 0f)
        val GUN_PLAYER_AT_SELF = Pose(Vector3(0f, 1.18f, -0.42f), 0f, 180f, 0f)
        val GUN_DEALER_AT_PLAYER = Pose(Vector3(0f, 1.12f, -1.52f), 12f, 180f, 0f)
        val GUN_DEALER_AT_SELF = Pose(Vector3(0f, 1.36f, -1.50f), 0f, 0f, 0f)
    }

    /** 在 SpatialView initial 回调中调用 */
    fun build(content: SpatialViewContent) {
        if (initialized) return
        initialized = true
        this.content = content

        // 官方 HMD 位姿跟踪（Full Space 下可用）
        hmdProvider = runCatching {
            HMDTrackingProvider().also {
                it.start()
                Log.i("GRAlign", "HMDTrackingProvider start -> state=${it.state} support=${it.supportState}")
            }
        }.onFailure { Log.w("GRAlign", "HMDTrackingProvider init failed: ${it.message}") }.getOrNull()

        // 所有场景内容与面板统一挂在 worldRoot 下，可按玩家当前位置与水平视线整体对齐
        worldRoot = Entity()
        content.addEntity(worldRoot)

        room = RoomAndDealer.buildRoom(worldRoot)
        dealer = RoomAndDealer.buildDealer()
        worldRoot.addChild(dealer.root)
        gun = RoomAndDealer.buildShotgun()
        gun.root.place(GUN_REST.pos.x, GUN_REST.pos.y, GUN_REST.pos.z, GUN_REST.pitch, GUN_REST.yaw, GUN_REST.roll)
        worldRoot.addChild(gun.root)
        worldRoot.addChild(gun.flashShell)

        // 桌面 8 个玩家道具槽位（2 排 × 4 列）
        for (i in 0 until 8) {
            val slot = Entity().interactive("item:$i", Vector3(0.19f, 0.15f, 0.18f))
            val p = slotPos(i)
            slot.place(p.x, p.y, p.z)
            slot.enabled = false
            worldRoot.addChild(slot)
            itemSlots[i] = slot
        }

        // 桌面剩余弹种展示：实弹红壳、空包弹蓝壳各 6 颗池
        for (i in 0 until 6) {
            val ls = ItemModels.shellShell(true)
            ls.enabled = false
            worldRoot.addChild(ls)
            liveShells += ls
            val bs = ItemModels.shellShell(false)
            bs.enabled = false
            worldRoot.addChild(bs)
            blankShells += bs
        }
    }

    /**
     * 根据相机锚点的实时位姿，把 worldRoot 摆到玩家正前方：
     * - 玩家眼睛位于场景局部坐标 (0, EYE_LOCAL_Y, 0)
     * - worldRoot 水平朝向与玩家当前水平视线方向一致（忽略抬头/低头与侧倾，避免眩晕）
     */
    /** 没有跟踪数据时的兜底站位：把场景摆到默认观众正前方，避免整个场景不可见 */
    fun alignToDefaultSpot(): Boolean {
        if (!initialized) return false
        return runCatching {
            worldRoot.place(0f, -EYE_LOCAL_Y, 0f, pitch = 0f, yaw = 0f, roll = 0f)
            Log.i("GRAlign", "fallback: no HMD tracking, using default spot")
            true
        }.getOrDefault(false)
    }

    fun alignWorldToCamera(): Boolean {
        if (!initialized) return false
        val provider = hmdProvider ?: return alignToDefaultSpot()
        val data = provider.latestData
        if (data == null) {
            Log.i("GRAlign", "hmd latestData null, state=${provider.state}")
            alignToDefaultSpot()
            return false
        }
        val hmdPos = data.hmdPose.position
        val hmdRot = data.hmdPose.rotation
        if (hmdPos.x == 0f && hmdPos.y == 0f && hmdPos.z == 0f) {
            Log.i("GRAlign", "hmd pos still zero, state=${provider.state}")
            alignToDefaultSpot()
            return false
        }
        return runCatching {
            // worldRoot.position 定义在其父实体的坐标空间（SpatialView 根空间）中
            val ref = worldRoot.getParent() ?: return false
            val camPos = ref.convertPositionFrom(hmdPos, null)
            val camRot = ref.convertRotationFrom(hmdRot, null)
            val fwd = camRot.rotateVector(Vector3(0f, 0f, -1f))
            val horiz = sqrt((fwd.x * fwd.x + fwd.z * fwd.z).toDouble()).toFloat()
            val yawDeg = if (horiz > 0.0001f) {
                Math.toDegrees(atan2((-fwd.x).toDouble(), (-fwd.z).toDouble())).toFloat()
            } else 0f
            worldRoot.place(camPos.x, camPos.y - EYE_LOCAL_Y, camPos.z, pitch = 0f, yaw = yawDeg, roll = 0f)
            Log.i(
                "GRAlign",
                "HMD worldPos=(${"%.2f".format(hmdPos.x)},${"%.2f".format(hmdPos.y)},${"%.2f".format(hmdPos.z)}) " +
                    "rootLocalPos=(${"%.2f".format(camPos.x)},${"%.2f".format(camPos.y)},${"%.2f".format(camPos.z)}) " +
                    "fwd=(${"%.2f".format(fwd.x)},${"%.2f".format(fwd.y)},${"%.2f".format(fwd.z)}) yawDeg=${"%.1f".format(yawDeg)}"
            )
            true
        }.onFailure { Log.w("GRAlign", "align failed: ${it.message}") }.getOrDefault(false)
    }

    fun releaseTracking() {
        runCatching { hmdProvider?.stop() }
        hmdProvider = null
    }

    fun slotPos(index: Int): Vector3 {
        val row = index / 4
        val col = index % 4
        val x = -0.39f + col * 0.26f
        val z = -0.80f - row * 0.20f
        return Vector3(x, 0.895f, z)
    }

    /** 挂载面板组件到世界坐标锚点（panelKey -> 组件） */
    fun bindPanel(
        key: String,
        component: AttachmentPanelComponent,
        pos: Vector3,
        yawDeg: Float = 0f,
        pitchDeg: Float = 0f,
        visible: Boolean = true,
    ) {
        if (!initialized) return
        panelBasePos[key] = Triple(pos, pitchDeg, yawDeg)
        val anchor = panelAnchors.getOrPut(key) {
            Entity().also {
                worldRoot.addChild(it)
            }
        }
        if (visible) {
            anchor.place(pos.x, pos.y, pos.z, pitchDeg, yawDeg, 0f)
            anchor.enabled = true
        } else {
            anchor.enabled = false
            anchor.place(pos.x, -30f, pos.z, pitchDeg, yawDeg, 0f)
        }
        if (attachedPanelIds.add(key)) {
            anchor.components.set(component)
        }
    }

    fun setPanelVisible(key: String, visible: Boolean) {
        val anchor = panelAnchors[key] ?: return
        val base = panelBasePos[key]
        anchor.enabled = visible
        if (base != null) {
            if (visible) {
                anchor.place(base.first.x, base.first.y, base.first.z, base.second, base.third, 0f)
            } else {
                // 同时移出视野，确保不依赖面板组件对 enabled 的实现细节
                anchor.place(base.first.x, -30f, base.first.z, base.second, base.third, 0f)
            }
        }
    }

    /** 同步道具模型、弹壳模型、手铐、锯短枪管等视觉状态（在动作间隙调用） */
    fun syncWorld(state: GameState) {
        if (!initialized) return
        val items = state.player.items
        for (i in 0 until 8) {
            val slot = itemSlots[i] ?: continue
            if (i < items.size) {
                val type = items[i]
                if (slotTypes[i] != type) {
                    slot.getChildren().forEach { child ->
                        slot.removeChild(child)
                        child.destroy(true)
                    }
                    // 碰撞体与交互组件挂在 slot 自身上，不受子实体销毁影响
                    slot.interactive("item:$i", Vector3(0.19f, 0.15f, 0.18f))
                    slot.addChild(ItemModels.build(type))
                    slotTypes[i] = type
                }
                slot.setName("act:item:$i")
                val p = slotPos(i)
                slot.tc().position = Vector3(p.x, p.y, p.z)
                slot.enabled = true
            } else {
                slot.enabled = false
                slotTypes[i] = null
            }
        }

        // 剩余弹壳展示（排在前方右侧空地）
        val liveN = state.remainingLive.coerceAtMost(6)
        val blankN = state.remainingBlank.coerceAtMost(6)
        for (i in 0 until 6) {
            val ls = liveShells[i]
            ls.enabled = i < liveN
            if (ls.enabled) ls.place(-0.05f + i * 0.032f, 0.84f, -1.40f, roll = 90f)
            val bs = blankShells[i]
            bs.enabled = i < blankN
            if (bs.enabled) bs.place(-0.05f + i * 0.032f, 0.84f, -1.50f, roll = 90f)
        }

        dealer.cuffGroup.enabled = state.dealer.cuffed
        val sawed = state.sawedFor != null
        gun.barrelGroup.tc().scaleVector = Vector3(1f, 1f, if (sawed) 0.62f else 1f)
    }

    // ------------------------------------------------------------------ 动画工具

    private suspend fun tween(
        durationMs: Long,
        onUpdate: (Float) -> Unit,
    ) {
        if (durationMs <= 0) {
            onUpdate(1f)
            return
        }
        val start = System.currentTimeMillis()
        while (true) {
            val elapsed = System.currentTimeMillis() - start
            val raw = (elapsed.toFloat() / durationMs).coerceIn(0f, 1f)
            val eased = raw * raw * (3f - 2f * raw)
            onUpdate(eased)
            if (raw >= 1f) break
            delay(16)
        }
    }

    private fun poseOf(e: Entity): Pose {
        val p = e.tc().position
        val r = e.tc().eulerAngles
        return Pose(Vector3(p.x, p.y, p.z), r.pitch, r.yaw, r.roll)
    }

    private suspend fun moveGunTo(target: Pose, durationMs: Long = 420) {
        val start = poseOf(gun.root)
        // 将 yaw 插值放在 [-180,180] 最短路径内避免绕远路
        val dy = ((target.yaw - start.yaw + 540f) % 360f) - 180f
        val adjusted = target.copy(yaw = start.yaw + dy)
        tween(durationMs) { t ->
            gun.root.tc().apply {
                position = Vector3(
                    start.pos.x + (adjusted.pos.x - start.pos.x) * t,
                    start.pos.y + (adjusted.pos.y - start.pos.y) * t,
                    start.pos.z + (adjusted.pos.z - start.pos.z) * t,
                )
                eulerAngles = EulerAngles(
                    start.pitch + (adjusted.pitch - start.pitch) * t,
                    start.yaw + (adjusted.yaw - start.yaw) * t,
                    start.roll + (adjusted.roll - start.roll) * t,
                )
            }
        }
    }

    // ------------------------------------------------------------------ 射击动画

    suspend fun animateShot(shot: ShotInfo, onImpact: () -> Unit) {
        if (!initialized) return
        val aimPose = when {
            shot.byPlayer && !shot.atSelf -> GUN_PLAYER_AT_DEALER
            shot.byPlayer && shot.atSelf -> GUN_PLAYER_AT_SELF
            !shot.byPlayer && !shot.atSelf -> GUN_DEALER_AT_PLAYER
            else -> GUN_DEALER_AT_SELF
        }
        sound.play(SoundManager.Sfx.PUMP, volume = 0.5f, rate = 1.15f)
        moveGunTo(aimPose, 430)
        // 瞄准停顿，制造紧张感
        delay(320)

        if (shot.live) {
            gun.muzzleFlash.enabled = true
            gun.muzzleLight.intensity = 6500f
            sound.play(SoundManager.Sfx.SHOT_LIVE, volume = 1f)
            onImpact()

            // 弹壳抛出动画起点
            val gp = gun.root.tc().position
            gun.flashShell.enabled = true
            gun.flashShell.place(gp.x, gp.y + 0.04f, gp.z, roll = 90f)

            val recoilDirX = sin(aimPose.yaw * PI / 180.0).toFloat()
            val recoilDirZ = cos(aimPose.yaw * PI / 180.0).toFloat()

            // 枪身后坐 + 枪口上跳 + 弹壳飞落
            val shellStart = Vector3(gp.x + 0.03f, gp.y + 0.04f, gp.z)
            val shellLandX = if (shot.byPlayer) gp.x + 0.35f else gp.x - 0.35f
            val shellLandZ = (gp.z + if (shot.byPlayer) 0.35f else -0.3f).coerceIn(-1.5f, -0.55f)
            val overhead = room.overheadLight

            tween(130) { t ->
                gun.muzzleFlash.enabled = t < 0.85f
                gun.muzzleLight.intensity = 6500f * (1f - t)
                val back = 0.13f * t
                gun.root.tc().apply {
                    position = Vector3(
                        aimPose.pos.x + recoilDirX * back,
                        aimPose.pos.y + 0.03f * t,
                        aimPose.pos.z + recoilDirZ * back,
                    )
                    eulerAngles = EulerAngles(aimPose.pitch + 24f * t, aimPose.yaw, aimPose.roll)
                }
                overhead.intensity = OVERHEAD_BASE_LUMEN - 3400f * sin(t * PI.toFloat())
            }
            gun.muzzleFlash.enabled = false
            gun.muzzleLight.intensity = 0f

            // 弹壳飞行 + 后坐复位
            tween(520) { t ->
                val x = shellStart.x + (shellLandX - shellStart.x) * t
                val z = shellStart.z + (shellLandZ - shellStart.z) * t
                val y = if (t < 0.4f) {
                    shellStart.y + 0.35f * (t / 0.4f) * (0.6f + 0.4f * t / 0.4f)
                } else {
                    val f = (t - 0.4f) / 0.6f
                    (shellStart.y + 0.21f) * (1f - f) + 0.845f * f
                }
                gun.flashShell.place(x, maxOf(0.84f, y), z, pitch = t * 320f, roll = 90f + t * 180f)

                val back = 0.13f * (1f - t)
                gun.root.tc().apply {
                    position = Vector3(
                        aimPose.pos.x + recoilDirX * back,
                        aimPose.pos.y,
                        aimPose.pos.z + recoilDirZ * back,
                    )
                    eulerAngles = EulerAngles(aimPose.pitch + 24f * (1f - t), aimPose.yaw, aimPose.roll)
                }
            }
            gun.flashShell.enabled = false
        } else {
            // 空包弹：咔哒 + 轻微震动
            sound.play(SoundManager.Sfx.SHOT_BLANK, volume = 1f)
            onImpact()
            val p0 = poseOf(gun.root)
            tween(160) { t ->
                val jolt = sin(t * PI.toFloat()) * 0.025f
                gun.root.tc().apply {
                    position = Vector3(p0.pos.x, p0.pos.y, p0.pos.z)
                    eulerAngles = EulerAngles(p0.pitch + jolt * 300f, p0.yaw, p0.roll)
                }
            }
        }

        // 受害者反馈：庄家被打中头部后仰、眼睛闪红；玩家被打中灯光闪烁
        val playerIsVictim = (shot.byPlayer && shot.atSelf) || (!shot.byPlayer && !shot.atSelf)
        if (shot.live) {
            if (playerIsVictim) {
                val rim = room.rimLight
                tween(420) { t ->
                    rim.intensity = RIM_BASE_LUMEN + 2600f * (1f - t)
                }
                rim.intensity = RIM_BASE_LUMEN
            } else {
                tween(240) { t ->
                    dealer.headGroup.tc().eulerAngles = EulerAngles(-28f * sin(t * PI.toFloat()), 0f, 0f)
                }
                tween(320) { t ->
                    dealer.headGroup.tc().eulerAngles = EulerAngles(-28f * (1f - t), 0f, 0f)
                }
                dealer.headGroup.tc().eulerAngles = EulerAngles(0f, 0f, 0f)
            }
            // 泵动退壳上膛
            delay(160)
            sound.play(SoundManager.Sfx.PUMP, volume = 0.9f)
            val pumpStartZ = gun.pumpGroup.tc().position.z
            tween(240) { t ->
                val k = if (t < 0.5f) t * 2f else (1f - t) * 2f
                val p = gun.pumpGroup.tc().position
                gun.pumpGroup.tc().position = Vector3(p.x, p.y, pumpStartZ + 0.055f * k)
            }
            gun.pumpGroup.tc().position = Vector3(0f, 0.006f, pumpStartZ)
        } else {
            delay(350)
        }

        moveGunTo(GUN_REST, 420)
    }

    // ------------------------------------------------------------------ 道具动画

    suspend fun animateItem(item: ItemType, byPlayer: Boolean = true, onApplied: () -> Unit) {
        if (!initialized) return
        sound.play(ItemModels.sfxFor(item), volume = 0.95f)
        // 取一个模型飞到桌面上方做使用动作（挂在 worldRoot 下，与场景局部坐标一致）
        val prop = ItemModels.build(item)
        worldRoot.addChild(prop)
        val startPos = if (byPlayer) Vector3(-0.25f, 0.95f, -0.72f) else Vector3(0f, 1.02f, -1.5f)
        val usePos = if (byPlayer) {
            when (item) {
                ItemType.MAGNIFIER, ItemType.HANDSAW, ItemType.INVERTER -> Vector3(0f, 1.06f, -1.0f)
                ItemType.CIGARETTE -> Vector3(-0.12f, 1.18f, -0.55f)
                ItemType.HANDCUFFS -> Vector3(0f, 0.95f, -1.5f)
                else -> Vector3(0f, 1.05f, -0.68f)
            }
        } else {
            when (item) {
                ItemType.MAGNIFIER, ItemType.HANDSAW, ItemType.INVERTER -> Vector3(0f, 1.08f, -1.45f)
                ItemType.CIGARETTE -> Vector3(0.1f, 1.42f, -1.78f)
                ItemType.HANDCUFFS -> Vector3(0f, 0.95f, -0.85f)
                else -> Vector3(0f, 1.06f, -1.58f)
            }
        }
        prop.place(startPos.x, startPos.y, startPos.z, scale = 1.6f)
        tween(260) { t ->
            prop.place(
                startPos.x + (usePos.x - startPos.x) * t,
                startPos.y + (usePos.y - startPos.y) * t + sin(t * PI.toFloat()) * 0.12f,
                startPos.z + (usePos.z - startPos.z) * t,
                pitch = t * 40f,
                yaw = t * 90f,
                scale = 1.6f,
            )
        }
        onApplied()

        // 使用中的小效果
        when (item) {
            ItemType.MAGNIFIER -> {
                // 凑近枪膛端详
                tween(420) { t ->
                    prop.place(usePos.x, usePos.y + 0.05f * sin(t * PI.toFloat()), usePos.z, pitch = 25f * t, yaw = 90f + 40f * t, scale = 1.6f)
                }
            }
            ItemType.BEER -> {
                tween(500) { t ->
                    prop.place(usePos.x, usePos.y + 0.06f * sin(t * PI.toFloat()), usePos.z, pitch = -70f * sin(t * PI.toFloat()), scale = 1.6f)
                }
            }
            ItemType.HANDSAW -> {
                val baseX = usePos.x
                tween(600) { t ->
                    val saw = sin(t * 9f * PI.toFloat()) * 0.06f
                    prop.place(baseX + saw, usePos.y, usePos.z, pitch = 20f, scale = 1.5f)
                }
                // 锯完直接缩短枪管视觉
                gun.barrelGroup.tc().scaleVector = Vector3(1f, 1f, 0.62f)
            }
            ItemType.INVERTER -> {
                room.rimLight.intensity = 3600f
                delay(320)
                room.rimLight.intensity = RIM_BASE_LUMEN
            }
            else -> delay(380)
        }

        // 收回并移除临时展示模型
        tween(220) { t ->
            prop.tc().scaleVector = Vector3(1.6f * (1f - t), 1.6f * (1f - t), 1.6f * (1f - t))
        }
        prop.removeFromParent()
        prop.destroy()
    }

    fun setDealerEyesRed(red: Boolean) {
        if (!initialized) return
        if (red) {
            dealer.eyeMat.setBaseColor(rgb(0xFF2222))
            dealer.eyeMat.setEmissiveColor(rgb(0xFF0000))
        } else {
            // 平时眼窝只留一点暗红血丝，保持图标里的纯黑洞观感
            dealer.eyeMat.setBaseColor(rgb(0x5A140E))
            dealer.eyeMat.setEmissiveColor(rgb(0x3A0806))
        }
    }

    suspend fun pulseDealerAnger() {
        setDealerEyesRed(true)
        delay(700)
        setDealerEyesRed(false)
    }

    fun playReloadFx() {
        sound.play(SoundManager.Sfx.SHELL_LOAD, volume = 0.95f)
    }
}
