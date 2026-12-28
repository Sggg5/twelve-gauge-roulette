package com.atian.gaugeroulette.scene

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.PointLightComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.math.Vector3

data class RoomRefs(
    val overheadLight: PointLightComponent,
    val rimLight: PointLightComponent,
    val redButtonCap: Entity,
    val selfButtonCap: Entity,
)

data class DealerRig(
    val root: Entity,
    val bodyGroup: Entity,
    val headGroup: Entity,
    val eyeMat: PhysicallyBasedMaterial,
    val cuffGroup: Entity,
)

data class ShotgunRig(
    val root: Entity,
    val barrelGroup: Entity,
    val pumpGroup: Entity,
    val muzzleFlash: Entity,
    val muzzleLight: PointLightComponent,
    val flashShell: Entity,
)

object RoomAndDealer {

    /** 构建房间并挂到 sceneRoot 下（坐标为场景局部坐标，便于随 worldRoot 一起对齐头显） */
    fun buildRoom(sceneRoot: Entity): RoomRefs {
        val room = Entity()
        // 地板与四面墙、天花板（紧凑的地下包间，6m 宽、后墙距庄家约 1.2m）
        room.box(7f, 0.12f, 8f, Palette.concreteDark, y = -0.06f, z = -0.4f)
        room.box(7f, 3.1f, 0.2f, Palette.concrete, y = 1.55f, z = -3.2f)
        room.box(0.2f, 3.1f, 8f, Palette.concrete, x = -3.0f, y = 1.55f, z = -0.4f)
        room.box(0.2f, 3.1f, 8f, Palette.concrete, x = 3.0f, y = 1.55f, z = -0.4f)
        room.box(7f, 3.1f, 0.2f, Palette.concreteDark, y = 1.55f, z = 3.2f)
        room.box(7f, 0.12f, 8f, Palette.concreteDark, y = 3.08f, z = -0.4f)

        // 墙面装饰立柱与管道
        for (x in listOf(-2.4f, -1.5f, 1.5f, 2.4f)) {
            room.box(0.24f, 3.0f, 0.22f, Palette.concreteDark, x = x, y = 1.5f, z = -3.05f)
        }
        for (x in listOf(-1.9f, 1.9f)) {
            room.cyl(3.0f, 0.04f, Palette.steelDark, x = x, y = 1.5f, z = -3.02f)
        }
        // 墙上横向铁管（避开顶部霓虹框）
        room.cyl(5.6f, 0.035f, Palette.steelDark, x = 0f, y = 2.26f, z = -3.02f, roll = 90f)

        // 后墙暗红霓虹灯管框（围绕 (0, 2.72) 的墙面招牌；墙面内表面在 z=-3.10，灯管前移避免嵌墙）
        val neonRed = MatCache.unlit(0x9E1C16)
        room.box(1.14f, 0.03f, 0.03f, neonRed, x = 0f, y = 2.88f, z = -3.07f)
        room.box(1.14f, 0.03f, 0.03f, neonRed, x = 0f, y = 2.56f, z = -3.07f)
        room.box(0.03f, 0.32f, 0.03f, neonRed, x = -0.57f, y = 2.72f, z = -3.07f)
        room.box(0.03f, 0.32f, 0.03f, neonRed, x = 0.57f, y = 2.72f, z = -3.07f)

        // 角落杂物木箱与铁桶
        room.box(0.55f, 0.45f, 0.55f, Palette.woodDark, x = -2.4f, y = 0.225f, z = -2.7f)
        room.box(0.45f, 0.38f, 0.45f, Palette.woodMid, x = -2.3f, y = 0.64f, z = -2.65f, yaw = 18f)
        room.cyl(0.88f, 0.29f, Palette.gunmetal, x = 2.4f, y = 0.44f, z = -2.7f)

        // ---- 牌桌：中心 (0, y, -1.05)，桌面顶 y = 0.82（脏黄旧布 + 血污，对应图标） ----
        room.box(1.9f, 0.06f, 1.2f, Palette.woodDark, x = 0f, y = 0.79f, z = -1.05f)
        room.box(1.68f, 0.012f, 0.98f, Palette.tableOchre, x = 0f, y = 0.825f, z = -1.05f)
        // 桌面脏污与干涸血泊（扁平薄片，不遮挡按钮与道具）
        val stains = listOf(
            floatArrayOf(-0.46f, -1.32f, 0.16f, 0.11f),
            floatArrayOf(0.48f, -0.82f, 0.19f, 0.12f),
        )
        for (s in stains) {
            room.part(MeshResource.createCylinder(0.004f, 1f), Palette.tableStain,
                x = s[0], y = 0.832f, z = s[1], sx = s[2], sy = 1f, sz = s[3])
        }
        val bloodPools = listOf(
            floatArrayOf(0.34f, -1.32f, 0.11f, 0.08f),
            floatArrayOf(0.41f, -1.28f, 0.06f, 0.05f),
            floatArrayOf(-0.18f, -0.78f, 0.07f, 0.05f),
        )
        for (i in bloodPools.indices) {
            val b = bloodPools[i]
            room.part(MeshResource.createCylinder(0.004f, 1f),
                if (i == 1) Palette.blood else Palette.bloodDark,
                x = b[0], y = 0.833f, z = b[1], sx = b[2], sy = 1f, sz = b[3])
        }
        // 桌面金属包边
        val trimMat = Palette.steelDark
        room.box(1.92f, 0.022f, 0.025f, trimMat, x = 0f, y = 0.818f, z = -0.452f)
        room.box(1.92f, 0.022f, 0.025f, trimMat, x = 0f, y = 0.818f, z = -1.648f)
        room.box(0.025f, 0.022f, 1.2f, trimMat, x = -0.95f, y = 0.818f, z = -1.05f)
        room.box(0.025f, 0.022f, 1.2f, trimMat, x = 0.95f, y = 0.818f, z = -1.05f)
        for (lx in listOf(-0.82f, 0.82f)) {
            for (lz in listOf(-0.6f, -1.5f)) {
                room.box(0.09f, 0.76f, 0.09f, Palette.woodMid, x = lx, y = 0.38f, z = lz)
            }
        }

        // 桌面道具：烟灰缸、散落的几颗弹壳、弹药木盒
        room.cyl(0.03f, 0.07f, Palette.steelDark, x = -0.55f, y = 0.835f, z = -1.38f)
        room.cyl(0.012f, 0.055f, Palette.concreteDark, x = -0.55f, y = 0.848f, z = -1.38f)
        room.box(0.34f, 0.11f, 0.22f, Palette.woodMid, x = 0.62f, y = 0.875f, z = -1.38f, yaw = -14f)
        room.box(0.035f, 0.03f, 0.012f, Palette.brass, x = 0.60f, y = 0.88f, z = -1.265f, yaw = -14f)
        val loose1 = ItemModels.shellShell(true)
        loose1.place(-0.36f, 0.838f, -1.36f, roll = 90f, yaw = 32f)
        room.addChild(loose1)
        val loose2 = ItemModels.shellShell(false)
        loose2.place(-0.30f, 0.838f, -1.40f, roll = 90f, yaw = -24f)
        room.addChild(loose2)

        // ---- 吊灯（上移，避开招牌与战况面板的视线层） ----
        room.cyl(0.52f, 0.008f, Palette.steelDark, x = 0f, y = 2.80f, z = -1.05f)
        room.cone(0.16f, 0.23f, Palette.gunmetal, x = 0f, y = 2.50f, z = -1.05f)
        room.sphere(0.042f, MatCache.unlit(0xE8B25A), x = 0f, y = 2.43f, z = -1.05f)

        val overheadEntity = Entity()
        overheadEntity.place(0f, 2.28f, -1.05f)
        // 脏黄顶灯：压暗整体，让恶魔面具从阴影里浮出来
        val overheadLight = PointLightComponent(rgb(0xE8B86A), 5200f, 9.5f)
        overheadEntity.components.set(overheadLight)
        sceneRoot.addChild(overheadEntity)

        // 庄家背后血红轮廓光
        val rimEntity = Entity()
        rimEntity.place(0f, 2.05f, -2.55f)
        val rimLight = PointLightComponent(rgb(0xB81E16), 2200f, 7.5f)
        rimEntity.components.set(rimLight)
        sceneRoot.addChild(rimEntity)

        // 玩家侧暖白补光（保证庄家正面、桌上道具与枪身金属清晰可读）
        val fillEntity = Entity()
        fillEntity.place(0f, 1.68f, 0.22f)
        fillEntity.components.set(PointLightComponent(rgb(0xD9C39C), 3800f, 9.5f))
        sceneRoot.addChild(fillEntity)

        // 后墙暗红洗墙光（取代原来的冷蓝，统一暗黑俱乐部氛围）
        val washEntity = Entity()
        washEntity.place(0f, 2.45f, -2.85f)
        washEntity.components.set(PointLightComponent(rgb(0x66120E), 950f, 5.8f))
        sceneRoot.addChild(washEntity)

        // 两侧墙面壁灯（贴墙安装，旧钨丝暖橙）
        for (x in listOf(-2.75f, 2.75f)) {
            val wl = Entity()
            wl.place(x, 2.05f, -2.3f)
            wl.components.set(PointLightComponent(rgb(0xC86328), 620f, 4.8f))
            sceneRoot.addChild(wl)
            room.box(0.08f, 0.24f, 0.14f, MatCache.unlit(0xC86328), x = if (x < 0) -2.89f else 2.89f, y = 2.05f, z = -2.3f)
        }

        // ---- 桌面两个实体射击按钮（放在前缘正中两侧，正对玩家视野） ----
        // 左：红色「轰向庄家」
        room.box(0.17f, 0.024f, 0.17f, Palette.gunmetal, x = -0.30f, y = 0.835f, z = -0.56f)
        val redBtnCap = room.cyl(0.032f, 0.055f, Palette.redPlastic, x = -0.30f, y = 0.862f, z = -0.56f)
        val redBtnRoot = Entity().interactive("shoot_dealer", Vector3(0.20f, 0.10f, 0.20f))
        redBtnRoot.place(-0.30f, 0.86f, -0.56f)
        sceneRoot.addChild(redBtnRoot)

        // 右：骨白色「对准自己」
        room.box(0.17f, 0.024f, 0.17f, Palette.gunmetal, x = 0.30f, y = 0.835f, z = -0.56f)
        val selfBtnCap = room.cyl(0.032f, 0.055f, Palette.bone, x = 0.30f, y = 0.862f, z = -0.56f)
        val selfBtnRoot = Entity().interactive("shoot_self", Vector3(0.20f, 0.10f, 0.20f))
        selfBtnRoot.place(0.30f, 0.86f, -0.56f)
        sceneRoot.addChild(selfBtnRoot)

        sceneRoot.addChild(room)
        return RoomRefs(
            overheadLight = overheadLight,
            rimLight = rimLight,
            redButtonCap = redBtnCap,
            selfButtonCap = selfBtnCap,
        )
    }

    fun buildDealer(): DealerRig {
        val root = Entity()
        // 椅子
        root.box(0.56f, 0.08f, 0.52f, Palette.blackLeather, y = 0.52f, z = -0.05f)
        root.box(0.56f, 0.72f, 0.08f, Palette.blackLeather, y = 0.88f, z = -0.28f)
        root.box(0.06f, 0.52f, 0.06f, Palette.gunmetal, y = 0.26f, z = -0.05f)

        val bodyGroup = root.group()

        // 黑斗篷与西装躯干（旧骨白衬衫 + 干血红领带，整体压黑对应图标里的兜帽轮廓）
        bodyGroup.box(0.62f, 0.14f, 0.34f, Palette.suit, y = 1.30f, z = -0.01f)
        for (side in listOf(-1f, 1f)) {
            bodyGroup.box(0.10f, 0.52f, 0.28f, Palette.suit,
                x = side * 0.27f, y = 1.04f, z = -0.02f, roll = side * 6f)
        }
        bodyGroup.box(0.46f, 0.56f, 0.27f, Palette.suit, y = 1.03f, z = 0f, pitch = 6f)
        bodyGroup.box(0.13f, 0.36f, 0.02f, Palette.boneDirty, y = 1.13f, z = 0.135f, pitch = 6f)
        bodyGroup.box(0.035f, 0.30f, 0.024f, Palette.tieRed, y = 1.11f, z = 0.145f, pitch = 6f)
        bodyGroup.box(0.085f, 0.38f, 0.03f, Palette.suitLapel, x = -0.07f, y = 1.13f, z = 0.142f, roll = -8f)
        bodyGroup.box(0.085f, 0.38f, 0.03f, Palette.suitLapel, x = 0.07f, y = 1.13f, z = 0.142f, roll = 8f)
        bodyGroup.box(0.50f, 0.12f, 0.29f, Palette.suit, y = 1.29f, z = 0.01f)

        // 双臂搭在桌沿（桌面背边 z=-1.625，庄家原点 z=-1.98，本地 z=+0.355 为桌沿）
        for (side in listOf(-1f, 1f)) {
            val sx = side * 0.28f
            bodyGroup.box(0.115f, 0.44f, 0.115f, Palette.suit, x = sx * 1.05f, y = 1.08f, z = 0.13f, pitch = 137f)
            bodyGroup.box(0.105f, 0.09f, 0.31f, Palette.suit, x = sx * 0.95f, y = 0.87f, z = 0.35f, yaw = -side * 8f)
            // 袖口与苍白骨节手
            bodyGroup.box(0.098f, 0.075f, 0.035f, Palette.boneDirty, x = sx * 0.88f, y = 0.87f, z = 0.50f)
            bodyGroup.box(0.095f, 0.06f, 0.11f, Palette.bone, x = sx * 0.88f, y = 0.86f, z = 0.56f)
            for (f in -1..1) {
                bodyGroup.box(0.018f, 0.026f, 0.065f, Palette.boneDirty,
                    x = sx * 0.88f + f * 0.029f, y = 0.855f, z = 0.61f)
            }
        }

        // 脖子
        bodyGroup.cyl(0.10f, 0.062f, Palette.boneDirty, y = 1.37f, z = 0.02f)

        // 头部组（原点设在颈部上方便于转动/抽动）—— 暗黑手绘恶魔面具
        val headGroup = root.group(x = 0f, y = 1.44f, z = 0.03f)
        // 兜帽背板与脏骨白面具（扁平椭球 + 下颌，保留手绘感的不规则轮廓）
        headGroup.box(0.30f, 0.32f, 0.06f, Palette.suit, y = 0.09f, z = -0.10f)
        headGroup.sphere(0.118f, Palette.bone, y = 0.088f, sx = 1.04f, sy = 1.16f, sz = 0.80f)
        headGroup.box(0.165f, 0.095f, 0.13f, Palette.bone, y = 0.018f, z = 0.018f)
        // 面具两侧脏阴影与裂纹
        val socketMat = MatCache.pbr(0x050403, roughness = 0.96f)
        for (side in listOf(-1f, 1f)) {
            headGroup.box(0.012f, 0.14f, 0.012f, Palette.maskCrack,
                x = side * 0.096f, y = 0.115f, z = 0.078f, roll = side * 12f)
        }
        headGroup.box(0.004f, 0.034f, 0.004f, Palette.maskCrack, x = -0.084f, y = 0.158f, z = 0.088f, roll = -14f)
        headGroup.box(0.004f, 0.028f, 0.004f, Palette.maskCrack, x = 0.082f, y = 0.160f, z = 0.088f, roll = 16f)

        // 巨大不对称黑洞眼窝（图标的核心辨识特征）
        val eyeMat = PhysicallyBasedMaterial.create().apply {
            toGlobal()
            setBaseColor(rgb(0x5A140E))
            setEmissiveColor(rgb(0x3A0806))
            setRoughness(0.35f)
        }
        for ((ex, ey, er) in listOf(Triple(-0.049f, 0.112f, 0.038f), Triple(0.051f, 0.116f, 0.041f))) {
            // 眼窝外圈脏棕凹陷
            headGroup.sphere(er + 0.008f, Palette.boneDirty, x = ex, y = ey, z = 0.083f,
                sx = 1.04f, sy = 1.12f, sz = 0.34f)
            // 纯黑深洞
            headGroup.sphere(er, socketMat, x = ex, y = ey, z = 0.095f,
                sx = 1.02f, sy = 1.14f, sz = 0.46f)
            // 眼窝深处一点暗红血丝（运行时开枪会由 SceneController 改为亮红）
            headGroup.part(MeshResource.createSphere(0.0065f), eyeMat, x = ex + 0.010f, y = ey - 0.006f, z = 0.117f)
            // 血泪痕
            headGroup.cyl(0.038f, 0.0028f, Palette.bloodDark, x = ex - 0.012f, y = ey - er - 0.012f, z = 0.108f)
        }

        // 小三角鼻孔
        headGroup.part(MeshResource.createCone(0.024f, 0.011f), socketMat,
            x = 0f, y = 0.058f, z = 0.108f, pitch = 180f)

        // 咧到耳根的锯齿笑口（黑口腔 + 交错上下尖牙）
        headGroup.box(0.168f, 0.050f, 0.018f, socketMat, y = 0.018f, z = 0.101f)
        headGroup.box(0.028f, 0.020f, 0.016f, socketMat, x = -0.088f, y = 0.028f, z = 0.101f, roll = 22f)
        headGroup.box(0.028f, 0.020f, 0.016f, socketMat, x = 0.088f, y = 0.028f, z = 0.101f, roll = -22f)
        // 嘴角血迹
        headGroup.cyl(0.026f, 0.0024f, Palette.blood, x = -0.092f, y = 0.008f, z = 0.106f, roll = -10f)
        headGroup.cyl(0.026f, 0.0024f, Palette.blood, x = 0.092f, y = 0.008f, z = 0.106f, roll = 10f)
        // 上排尖牙（尖端朝下）
        for (i in 0 until 11) {
            val tx = -0.074f + i * 0.0148f
            val center = 1f - kotlin.math.abs(tx) / 0.095f
            val th = 0.014f + 0.014f * center
            headGroup.part(MeshResource.createCone(th, 0.0064f),
                if (i % 3 == 0) Palette.boneDirty else Palette.bone,
                x = tx, y = 0.040f - th * 0.5f, z = 0.113f, pitch = 180f)
        }
        // 下排尖牙（尖端朝上，与上排交错）
        for (i in 0 until 10) {
            val tx = -0.066f + i * 0.0148f
            val center = 1f - kotlin.math.abs(tx) / 0.095f
            val th = 0.012f + 0.013f * center
            headGroup.part(MeshResource.createCone(th, 0.0060f),
                if (i % 2 == 0) Palette.boneDirty else Palette.bone,
                x = tx, y = -0.006f + th * 0.5f, z = 0.113f)
        }

        // 右嘴角叼着的香烟与一点火星
        headGroup.part(MeshResource.createCylinder(0.082f, 0.0034f), Palette.bone,
            x = 0.128f, y = -0.002f, z = 0.140f, pitch = 78f, yaw = -32f)
        headGroup.part(MeshResource.createCylinder(0.020f, 0.0038f), Palette.woodMid,
            x = 0.097f, y = 0.001f, z = 0.118f, pitch = 78f, yaw = -32f)
        headGroup.sphere(0.0042f, MatCache.unlit(0xE8501C), x = 0.158f, y = -0.005f, z = 0.160f)
        headGroup.cyl(0.042f, 0.0025f, MatCache.pbr(0x8A877E, roughness = 1f),
            x = 0.170f, y = 0.020f, z = 0.165f, roll = -14f)

        // 宽檐破旧高礼帽（压住额头，带干血红帽带）
        headGroup.part(MeshResource.createCylinder(0.013f, 0.19f), Palette.suit,
            x = 0f, y = 0.195f, z = -0.01f, sx = 1.22f, sy = 1f, sz = 0.90f)
        headGroup.cyl(0.235f, 0.098f, Palette.suit, y = 0.300f, z = -0.01f, pitch = -4f)
        headGroup.cyl(0.028f, 0.102f, Palette.tieRed, y = 0.214f, z = -0.01f)

        // 手铐视觉（套在两个手腕处）
        val cuffGroup = root.group()
        cuffGroup.torus(0.046f, 0.034f, Palette.steelBright, x = -0.246f, y = 0.87f, z = 0.50f, roll = 90f)
        cuffGroup.torus(0.046f, 0.034f, Palette.steelBright, x = 0.246f, y = 0.87f, z = 0.50f, roll = 90f)
        cuffGroup.box(0.43f, 0.012f, 0.014f, Palette.steelDark, x = 0f, y = 0.88f, z = 0.52f)
        cuffGroup.enabled = false

        // 点击庄家 = 轰向庄家
        root.interactive("dealer", Vector3(0.62f, 0.85f, 0.55f))
        // 注意：interactive 碰撞盒居中在根原点 (0,0,0) —— 用子碰撞节点更精准，因此移除根碰撞改放躯干高度处
        root.components.remove(com.pico.spatial.core.ecs.CollisionComponent::class.java)
        root.components.remove(com.pico.spatial.core.ecs.InteractableComponent::class.java)
        root.components.remove(com.pico.spatial.core.ecs.HoverEffectComponent::class.java)
        val dealerHitBox = Entity().interactive("dealer", Vector3(0.68f, 0.90f, 0.60f))
        dealerHitBox.place(0f, 1.25f, 0.05f)
        root.addChild(dealerHitBox)

        root.place(0f, 0f, -1.98f)
        return DealerRig(
            root = root,
            bodyGroup = bodyGroup,
            headGroup = headGroup,
            eyeMat = eyeMat,
            cuffGroup = cuffGroup,
        )
    }

    fun buildShotgun(): ShotgunRig {
        val root = Entity()
        // 枪管组（可整体缩 Z 表现「锯短枪管」）
        val barrelGroup = root.group()
        barrelGroup.cyl(0.46f, 0.013f, Palette.gunmetal, y = 0.035f, z = -0.21f, pitch = 90f)
        barrelGroup.cyl(0.40f, 0.0105f, Palette.steelDark, y = 0.013f, z = -0.19f, pitch = 90f)
        barrelGroup.cyl(0.014f, 0.0155f, Palette.steelBright, y = 0.035f, z = -0.437f, pitch = 90f)
        barrelGroup.sphere(0.004f, Palette.brass, y = 0.05f, z = -0.43f)

        // 机匣、胡桃木枪托、护木泵柄、扳机护圈
        root.box(0.044f, 0.052f, 0.15f, Palette.gunmetal, y = 0.022f, z = 0.02f)
        root.box(0.003f, 0.022f, 0.055f, Palette.steelBright, x = 0.023f, y = 0.026f, z = -0.01f)
        root.box(0.04f, 0.08f, 0.23f, Palette.woodMid, y = -0.012f, z = 0.19f, pitch = 8f)
        root.box(0.044f, 0.092f, 0.025f, Palette.gunmetal, y = -0.032f, z = 0.305f, pitch = 8f)
        root.box(0.01f, 0.026f, 0.055f, Palette.steelDark, y = -0.024f, z = 0.05f)
        root.box(0.006f, 0.022f, 0.008f, Palette.steelBright, y = -0.016f, z = 0.052f)

        val pumpGroup = root.group(x = 0f, y = 0.006f, z = -0.17f)
        pumpGroup.box(0.05f, 0.046f, 0.13f, Palette.woodMid)
        for (i in 0 until 5) {
            pumpGroup.box(0.053f, 0.048f, 0.006f, Palette.woodDark, z = -0.048f + i * 0.024f)
        }

        // 枪口火光组（默认隐藏）
        val muzzleFlash = root.group(x = 0f, y = 0.035f, z = -0.46f)
        val flashMat = MatCache.unlit(0xFFD66B)
        val flashCore = MatCache.unlit(0xFFF6D0)
        muzzleFlash.cone(0.22f, 0.065f, flashMat, z = -0.11f, pitch = -90f)
        muzzleFlash.sphere(0.06f, flashCore, z = -0.02f, sz = 1.6f)
        muzzleFlash.box(0.22f, 0.03f, 0.03f, flashMat, z = -0.06f, yaw = 25f)
        muzzleFlash.box(0.22f, 0.03f, 0.03f, flashMat, z = -0.06f, yaw = -25f)
        muzzleFlash.enabled = false

        val muzzleLight = PointLightComponent(rgb(0xFFC266), 0f, 5f)
        muzzleFlash.components.set(muzzleLight)

        // 抛出的弹壳
        val flashShell = ItemModels.shellShell(true)
        flashShell.enabled = false

        // 点击枪身 = 轰向庄家（方便手柄射线玩家）
        val gunHit = Entity().interactive("shoot_dealer", Vector3(0.11f, 0.11f, 0.66f))
        gunHit.place(0f, 0.01f, -0.07f)
        root.addChild(gunHit)

        return ShotgunRig(
            root = root,
            barrelGroup = barrelGroup,
            pumpGroup = pumpGroup,
            muzzleFlash = muzzleFlash,
            muzzleLight = muzzleLight,
            flashShell = flashShell,
        )
    }
}
