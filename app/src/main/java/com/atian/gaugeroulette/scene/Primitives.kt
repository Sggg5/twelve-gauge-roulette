package com.atian.gaugeroulette.scene

import androidx.compose.ui.graphics.Color
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3

/** 把 0xRRGGBB 转为 Color4（0..1 分量） */
fun rgb(hex: Int, alpha: Float = 1f): Color4 {
    val r = ((hex shr 16) and 0xFF) / 255f
    val g = ((hex shr 8) and 0xFF) / 255f
    val b = (hex and 0xFF) / 255f
    return Color4(r, g, b, alpha)
}

fun composeColor(hex: Int, alpha: Float = 1f): Color {
    val r = ((hex shr 16) and 0xFF)
    val g = ((hex shr 8) and 0xFF)
    val b = (hex and 0xFF)
    return Color(r, g, b, (alpha * 255).toInt())
}

object MatCache {
    private val pbrCache = HashMap<String, PhysicallyBasedMaterial>()
    private val unlitCache = HashMap<Int, UnlitMaterial>()

    @Synchronized
    fun pbr(
        hex: Int,
        metallic: Float = 0f,
        roughness: Float = 0.7f,
        emissiveHex: Int? = null,
    ): PhysicallyBasedMaterial {
        val key = "$hex|$metallic|$roughness|$emissiveHex"
        return pbrCache.getOrPut(key) {
            PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
                // 缓存共享材质必须转为全局资源，否则临时道具实体 destroy() 会把共享材质一并 close
                toGlobal()
                setBaseColor(rgb(hex))
                setMetallic(metallic)
                setRoughness(roughness)
                if (emissiveHex != null) setEmissiveColor(rgb(emissiveHex))
            }
        }
    }

    @Synchronized
    fun unlit(hex: Int): UnlitMaterial =
        unlitCache.getOrPut(hex) {
            UnlitMaterial.create(BlendingMode.OPAQUE).apply {
                toGlobal()
                setBaseColor(rgb(hex))
            }
        }
}

// 常用材质预设
object Palette {
    val woodDark by lazy { MatCache.pbr(0x3B2416, metallic = 0f, roughness = 0.58f) }
    val woodMid by lazy { MatCache.pbr(0x5A3620, metallic = 0f, roughness = 0.62f) }
    val feltGreen by lazy { MatCache.pbr(0x1E523B, metallic = 0f, roughness = 0.95f) }
    val steelDark by lazy { MatCache.pbr(0x30353D, metallic = 0.82f, roughness = 0.35f) }
    val steelBright by lazy { MatCache.pbr(0xC4CCD6, metallic = 0.88f, roughness = 0.22f) }
    val gunmetal by lazy { MatCache.pbr(0x262B33, metallic = 0.75f, roughness = 0.40f) }
    val brass by lazy { MatCache.pbr(0xD4B056, metallic = 0.85f, roughness = 0.28f) }
    val redPlastic by lazy { MatCache.pbr(0xD42B2B, metallic = 0.05f, roughness = 0.38f) }
    val bluePlastic by lazy { MatCache.pbr(0x3B8FD9, metallic = 0.05f, roughness = 0.38f) }
    val bone by lazy { MatCache.pbr(0xDDD5C3, metallic = 0.0f, roughness = 0.68f) }
    val suit by lazy { MatCache.pbr(0x262932, metallic = 0.05f, roughness = 0.80f) }
    val suitLapel by lazy { MatCache.pbr(0x383C48, metallic = 0.05f, roughness = 0.75f) }
    val concrete by lazy { MatCache.pbr(0x3B3844, metallic = 0.0f, roughness = 0.9f) }
    val concreteDark by lazy { MatCache.pbr(0x17171B, metallic = 0.0f, roughness = 0.96f) }
    val blackLeather by lazy { MatCache.pbr(0x101014, metallic = 0.1f, roughness = 0.55f) }
    val tieRed by lazy { MatCache.pbr(0x7E1418, metallic = 0.0f, roughness = 0.6f) }
}

fun Entity.tc(): TransformComponent =
    components.get<TransformComponent>() ?: TransformComponent().also { components.set(it) }

fun Entity.place(
    x: Float = 0f,
    y: Float = 0f,
    z: Float = 0f,
    pitch: Float = 0f,
    yaw: Float = 0f,
    roll: Float = 0f,
    scale: Float = 1f,
): Entity {
    tc().apply {
        position = Vector3(x, y, z)
        eulerAngles = EulerAngles(pitch, yaw, roll)
        scaleVector = Vector3(scale, scale, scale)
    }
    return this
}

fun Entity.posVec(): Vector3 = tc().position
fun Entity.rotEuler(): EulerAngles = tc().eulerAngles

fun Entity.part(
    mesh: MeshResource,
    mat: Material,
    x: Float = 0f,
    y: Float = 0f,
    z: Float = 0f,
    pitch: Float = 0f,
    yaw: Float = 0f,
    roll: Float = 0f,
    sx: Float = 1f,
    sy: Float = sx,
    sz: Float = sx,
): Entity {
    val e = ModelEntity(mesh, mat)
    e.tc().apply {
        position = Vector3(x, y, z)
        eulerAngles = EulerAngles(pitch, yaw, roll)
        scaleVector = Vector3(sx, sy, sz)
    }
    addChild(e)
    return e
}

fun Entity.box(
    w: Float,
    h: Float,
    d: Float,
    mat: Material,
    x: Float = 0f,
    y: Float = 0f,
    z: Float = 0f,
    pitch: Float = 0f,
    yaw: Float = 0f,
    roll: Float = 0f,
): Entity = part(MeshResource.createBox(Vector3(w, h, d), 0f), mat, x, y, z, pitch, yaw, roll)

fun Entity.sphere(
    r: Float,
    mat: Material,
    x: Float = 0f,
    y: Float = 0f,
    z: Float = 0f,
    sx: Float = 1f,
    sy: Float = sx,
    sz: Float = sx,
): Entity = part(MeshResource.createSphere(r), mat, x, y, z, sx = sx, sy = sy, sz = sz)

/** 默认沿 Y 轴的圆柱；pitch=90 转为沿 Z 轴，roll=90 转为沿 X 轴 */
fun Entity.cyl(
    h: Float,
    r: Float,
    mat: Material,
    x: Float = 0f,
    y: Float = 0f,
    z: Float = 0f,
    pitch: Float = 0f,
    yaw: Float = 0f,
    roll: Float = 0f,
): Entity = part(MeshResource.createCylinder(h, r), mat, x, y, z, pitch, yaw, roll)

fun Entity.cone(
    h: Float,
    r: Float,
    mat: Material,
    x: Float = 0f,
    y: Float = 0f,
    z: Float = 0f,
    pitch: Float = 0f,
    yaw: Float = 0f,
    roll: Float = 0f,
): Entity = part(MeshResource.createCone(h, r), mat, x, y, z, pitch, yaw, roll)

fun Entity.torus(
    outerR: Float,
    innerR: Float,
    mat: Material,
    x: Float = 0f,
    y: Float = 0f,
    z: Float = 0f,
    pitch: Float = 0f,
    yaw: Float = 0f,
    roll: Float = 0f,
): Entity = part(MeshResource.createTorus(outerR, innerR), mat, x, y, z, pitch, yaw, roll)

fun Entity.group(
    x: Float = 0f,
    y: Float = 0f,
    z: Float = 0f,
    pitch: Float = 0f,
    yaw: Float = 0f,
    roll: Float = 0f,
): Entity = Entity().also {
    addChild(it)
    it.place(x, y, z, pitch, yaw, roll)
}

/** 将一个组根节点设为可点击 3D 目标（只在此根上加碰撞与交互组件，子零件纯视觉） */
fun Entity.interactive(actionId: String, size: Vector3, offset: Vector3 = Vector3(0f, 0f, 0f)): Entity {
    setName("act:$actionId")
    val wrap = if (offset.x == 0f && offset.y == 0f && offset.z == 0f) {
        this
    } else {
        // 碰撞体始终居中于根节点：用偏移组包裹视觉件较麻烦，因此模型根本身应对齐碰撞中心
        this
    }
    wrap.components.set(
        CollisionComponent(
            collisionShape = listOf(ShapeResource.createBox(size)),
            physicsMaterial = PhysicsMaterialResource(),
        )
    )
    wrap.components.set(InteractableComponent())
    wrap.components.set(HoverEffectComponent())
    return wrap
}
