package com.atian.gaugeroulette.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.atian.gaugeroulette.game.GameMode
import com.atian.gaugeroulette.game.GameState
import com.atian.gaugeroulette.game.LogKind
import com.atian.gaugeroulette.game.LogLine
import com.atian.gaugeroulette.game.Phase
import com.atian.gaugeroulette.game.Rules
import com.atian.gaugeroulette.game.ShellType
import com.atian.gaugeroulette.game.Turn
import com.pico.spatial.core.ecs.AttachmentPanelComponent
import androidx.compose.foundation.text.BasicText
import com.pico.spatial.ui.foundation.content.AttachmentPanelStyle
import com.pico.spatial.ui.foundation.content.attachmentPanelComponent
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import com.pico.spatial.ui.platform.Material
import com.pico.spatial.ui.platform.MaterialHighlight

/* ==========================================================================
 * PICO OS 6 设计体系对齐
 *
 * 配色：取自 PICO 官方 ColorScheme / ColorTokens 语义色
 *   interaction #0079FF（品牌蓝，可交互）· error #FF3543 · alert #FFBC00 · passable #9BFF44
 * 字号：官方五级 Display / Headline / Title / Label / Body（空间面板按 1.25 倍比例放大）
 * 行高：125%（官方排版规范，单/双行文本）
 * 容器：AttachmentPanelStyle + Material 磨砂材质 + 28dp 圆角，取消自绘描边
 * ========================================================================== */

private val PicoBrand = Color(0xFF0079FF)
private val PicoBrandLight = Color(0xFF4DA3FF)
private val PicoError = Color(0xFFFF3543)
private val PicoAlert = Color(0xFFFFBC00)
private val PicoPass = Color(0xFF9BFF44)

/** 表面层级：面板底 → 卡片 → 卡片高亮层 */
private val SurfacePanel = Color(0xFF0B0D12)
private val SurfaceCard = Color(0xFF161A21)
private val SurfaceCardHi = Color(0xFF1E232D)

/** 文本层级 */
private val TextPrimary = Color(0xFFF2F4F7)
private val TextSecondary = Color(0xFFA9B0BC)
private val TextTertiary = Color(0xFF6C7482)

/** 细分隔线（12% 白）与面板边缘描边（14% 白） */
private val Hairline = Color(0x1FFFFFFF)
private val HairlineEdge = Color(0x24FFFFFF)

/**
 * PICO 官方字号（Display/Headline/Title/Label/Body）。
 * 空间面板的物理换算是 1m = 1250dp，因此 21sp ≈ 17mm 物理高度，
 * 与 PICO 规范中 14–16dmm 的正文字高一致，故整体取官方字号的 1.3 倍。
 */
private val TDisplay = 42.sp      // Display/Small 28sp
private val THeadline = 26.sp     // Headline/Small 16sp
private val TTitle = 23.sp        // Title/Medium 16sp
private val TBody = 21.sp         // Body/Medium 14sp
private val TBodySmall = 18.sp    // Body/Small 12sp
private val TLabel = 21.sp        // Label/Large 14sp

/**
 * 文本封装：基于 Compose 官方 BasicText，行高统一 125%，
 * 中文字号 ≤17sp 时使用 Medium 字重（官方规范：CJK 小字避免 Bold 导致笔画粘连）。
 */
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = TextPrimary,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = androidx.compose.ui.text.TextStyle(
            color = color,
            fontSize = fontSize,
            fontWeight = fontWeight,
            letterSpacing = letterSpacing,
            textAlign = textAlign ?: TextAlign.Unspecified,
            lineHeight = if (fontSize != TextUnit.Unspecified) fontSize * 1.25f else TextUnit.Unspecified,
        ),
        maxLines = maxLines,
        overflow = overflow,
    )
}

/**
 * 用物理米指定空间面板尺寸。
 * 重要约束（PICO OS 6 真机实测）：每个 AttachmentPanelComponent 背后的 Android 窗口
 * 最大只有 2560×1440 px。1m ≈ 1250.dp（density=2.0，即 1m ≈ 2500px），
 * 因此面板物理宽高必须控制在 ≤ 1.02m × ≤ 0.57m 以内，超出部分会被窗口居中偏移并裁剪！
 */
@Composable
fun MeterSpatialPanel(
    widthMeters: Float,
    heightMeters: Float,
    material: Material = Material.None,
    cornerRadiusDp: Float = 28f,
    content: @Composable () -> Unit,
): AttachmentPanelComponent {
    val converter = LocalPhysicalLengthConverter.current
    val wDp = converter.lengthToDp(widthMeters, LengthUnit.Meters)
    val hDp = converter.lengthToDp(heightMeters, LengthUnit.Meters)
    val style = AttachmentPanelStyle(
        backgroundMaterial = material,
        cornerRadius = cornerRadiusDp.dp,
        highlight = MaterialHighlight.Automatic,
    )
    return attachmentPanelComponent(
        style = style,
        alignment = AttachmentPanelComponent.Alignment.CENTER,
    ) {
        Box(
            modifier = Modifier.requiredSize(width = wDp, height = hDp),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

/* --------------------------------- 基础组件 --------------------------------- */

/**
 * 面板外壳：深色表面 + 圆角 + 细描边（PICO 系统窗口观感）。
 * 背景材质统一用 Material.None，避免浅色磨砂玻璃与浅色文字叠加导致对比度不足。
 */
@Composable
fun PanelSurface(
    modifier: Modifier = Modifier,
    radiusDp: Int = 26,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(radiusDp.dp))
            .background(SurfacePanel)
            .border(1.5.dp, HairlineEdge, RoundedCornerShape(radiusDp.dp)),
        content = content,
    )
}

/** 卡片：次级表面，用于信息分组 */
@Composable
fun Card(
    modifier: Modifier = Modifier,
    radiusDp: Int = 16,
    color: Color = SurfaceCard,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(radiusDp.dp))
            .background(color)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        content = content,
    )
}

/** 细分隔线 */
@Composable
fun HairDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Hairline)
    )
}

/** 状态胶囊（PICO Chip 风格：圆角胶囊 + 低透明底 + 语义色文字） */
@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (filled) color.copy(alpha = 0.18f) else Color.Transparent)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = color, fontSize = TBodySmall, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** 操作按钮：胶囊填充 + 悬停/按压反馈，无描边 */
@Composable
fun ActionButton(
    label: String,
    modifier: Modifier = Modifier,
    sub: String? = null,
    container: Color,
    content: Color = Color.White,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (enabled) container else SurfaceCardHi)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = com.pico.spatial.ui.design.PicoIndication { content.copy(alpha = 0.55f) },
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = label,
                color = if (enabled) content else TextTertiary,
                fontSize = TLabel,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
            if (!sub.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = sub,
                    color = if (enabled) content.copy(alpha = 0.75f) else TextTertiary,
                    fontSize = TBodySmall,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** 生命条：分段式（PICO 风格），低饱和底 + 语义色前景 */
@Composable
fun HpBar(label: String, hp: Int, maxHp: Int, accent: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = TextSecondary, fontSize = TBody, fontWeight = FontWeight.Medium, maxLines = 1)
        Text("$hp / $maxHp", color = accent, fontSize = TTitle, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        repeat(maxHp.coerceAtMost(6)) { i ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (i < hp) accent else Color(0x26FFFFFF))
            )
        }
    }
}

// ---------------------------------------------------------------------- 左面板：庄家与射击操作

@Composable
fun DealerPanelContent(
    state: GameState,
    busy: Boolean,
    hitFlash: Boolean,
    swap: Boolean = false,
    opponentName: String = "庄家",
    shootOpponentLabel: String = "轰向庄家",
    shootSelfLabel: String = "对准自己",
    shootOpponentSub: String = "实弹换手",
    shootSelfSub: String = "空包保回合",
    waitingPartner: Boolean = false,
    onShootOpponent: () -> Unit,
    onShootSelf: () -> Unit,
    onRecenter: () -> Unit,
) {
    // 双人同机时左右面板会互换：swap = true 表示左边显示的是「你」
    val opponent = if (swap) state.player else state.dealer
    PanelSurface(radiusDp = 26) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(opponentName, color = TextPrimary, fontSize = THeadline, fontWeight = FontWeight.Bold, maxLines = 1)
                StatusPill(
                    text = when {
                        waitingPartner -> "等待对方"
                        state.mode == GameMode.VERSUS ->
                            if (state.phase == Phase.DEALER_TURN) "玩家 2 回合"
                            else if (state.phase == Phase.PLAYER_TURN) "玩家 1 回合"
                            else "等待开始"
                        state.phase == Phase.DEALER_TURN -> "对方回合"
                        state.phase == Phase.PLAYER_TURN -> if (busy) "结算中" else "你的回合"
                        else -> "等待开始"
                    },
                    color = when {
                        state.phase == Phase.DEALER_TURN -> PicoError
                        state.phase == Phase.PLAYER_TURN -> PicoPass
                        else -> TextTertiary
                    },
                    filled = true,
                )
            }
            Spacer(Modifier.height(12.dp))
            HpBar("${opponentName}生命", opponent.hp, opponent.maxHp, PicoError)

            if (opponent.cuffed) {
                Spacer(Modifier.height(8.dp))
                Text("手铐生效 · 下一回合跳过", color = PicoAlert, fontSize = TBodySmall, fontWeight = FontWeight.Medium, maxLines = 1)
            }

            Spacer(Modifier.height(12.dp))
            HairDivider()
            Spacer(Modifier.height(12.dp))

            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (state.mode.isEndless) "生存中 · 已补货 ${state.wavesSurvived} 次" else "第 ${state.roundNumber} 局 · ${state.mode.cn}",
                    color = TextSecondary,
                    fontSize = TBodySmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(if (state.mode.isEndless) "存活状态" else "比分", color = TextSecondary, fontSize = TBody, fontWeight = FontWeight.Medium, maxLines = 1)
                    Text(
                        if (state.mode.isEndless) "${state.player.hp} 点生命" else "你 ${state.winsPlayer} : ${state.winsDealer} $opponentName",
                        color = TextPrimary,
                        fontSize = TTitle,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("本批装填", color = TextTertiary, fontSize = TBodySmall, maxLines = 1)
                    Text(
                        "${state.totalLive} 实弹 · ${state.totalBlank} 空包",
                        color = TextSecondary,
                        fontSize = TBodySmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("剩余", color = TextTertiary, fontSize = TBodySmall, maxLines = 1)
                    Text(
                        "实弹 ${state.remainingLive} · 空包 ${state.remainingBlank}",
                        color = TextPrimary,
                        fontSize = TBodySmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }

            if (state.sawedFor != null) {
                Spacer(Modifier.height(8.dp))
                StatusPill(
                    text = if (state.sawedFor == Turn.PLAYER) "你的枪管已锯短 · 伤害 ×2" else "危险 · 对方枪管已锯短",
                    color = if (state.sawedFor == Turn.PLAYER) PicoPass else PicoError,
                    filled = true,
                )
            }

            Spacer(Modifier.weight(1f))

            if (waitingPartner) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SurfaceCard)
                        .padding(vertical = 12.dp, horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "把头显交给对方，等他扣扳机……",
                        color = TextSecondary,
                        fontSize = TBody,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else if (state.phase == Phase.PLAYER_TURN || state.phase == Phase.DEALER_TURN) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton(
                        label = shootOpponentLabel,
                        sub = shootOpponentSub,
                        container = PicoError,
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        onClick = onShootOpponent,
                    )
                    ActionButton(
                        label = shootSelfLabel,
                        sub = shootSelfSub,
                        container = SurfaceCardHi,
                        content = TextPrimary,
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        onClick = onShootSelf,
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SurfaceCard)
                        .padding(vertical = 12.dp, horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = when (state.phase) {
                            Phase.DEALER_TURN -> "$opponentName 正在行动，屏住呼吸……"
                            Phase.ROUND_OVER -> "本局结束 · 请在中央面板继续"
                            Phase.MATCH_OVER -> "整场对决已结束"
                            else -> "点击中央按钮开始对决"
                        },
                        color = TextSecondary,
                        fontSize = TBody,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            ActionButton(
                label = "重新对齐视线",
                container = Color.Transparent,
                content = TextTertiary,
                modifier = Modifier.fillMaxWidth(),
                onClick = onRecenter,
            )
        }
    }
}

// ---------------------------------------------------------------------- 右面板：玩家状态、情报与道具

@Composable
fun PlayerPanelContent(
    state: GameState,
    busy: Boolean,
    swap: Boolean = false,
    selfName: String = "你",
    onUseItem: (Int) -> Unit,
) {
    // 双人同机时左右面板互换：swap = true 表示右边显示的是「玩家 2」
    val self = if (swap) state.dealer else state.player
    val selfKnown = if (swap) state.dealerKnown else state.playerKnown
    val canAct = (state.phase == Phase.PLAYER_TURN && !swap) || (state.phase == Phase.DEALER_TURN && swap)
    PanelSurface(radiusDp = 26) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(selfName, color = TextPrimary, fontSize = THeadline, fontWeight = FontWeight.Bold, maxLines = 1)
                StatusPill(text = "道具 ${self.items.size}/${Rules.MAX_ITEMS}", color = TextSecondary, filled = true)
            }
            Spacer(Modifier.height(12.dp))
            HpBar("${selfName}生命", self.hp, self.maxHp, PicoPass)

            if (self.cuffed) {
                Spacer(Modifier.height(8.dp))
                Text("手铐生效 · 下一回合跳过", color = PicoError, fontSize = TBodySmall, fontWeight = FontWeight.Medium, maxLines = 1)
            }

            Spacer(Modifier.height(12.dp))
            HairDivider()
            Spacer(Modifier.height(12.dp))

            val topKnown = selfKnown.top
            val secondKnown = selfKnown.second
            val probPct = (state.liveProbability * 100).toInt()
            Card(modifier = Modifier.fillMaxWidth(), color = SurfaceCardHi) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("弹仓情报", color = TextSecondary, fontSize = TBodySmall, fontWeight = FontWeight.Medium, maxLines = 1)
                    if (topKnown == null) {
                        Text("实弹率 $probPct%", color = TextTertiary, fontSize = TBodySmall, maxLines = 1)
                    }
                }
                Spacer(Modifier.height(6.dp))
                if (topKnown != null) {
                    Text(
                        "第 1 发 · ${topKnown.cn}",
                        color = if (topKnown == ShellType.LIVE) PicoError else PicoBrandLight,
                        fontSize = TTitle,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                } else {
                    Text(
                        "第 1 发未知 · 可用放大镜查看",
                        color = TextPrimary,
                        fontSize = TBody,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
                if (secondKnown != null) {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("电话情报", color = TextTertiary, fontSize = TBodySmall, maxLines = 1)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "第 2 发 · ${secondKnown.cn}",
                            color = if (secondKnown == ShellType.LIVE) PicoError else PicoBrandLight,
                            fontSize = TBodySmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${selfName}的道具", color = TextSecondary, fontSize = TBody, fontWeight = FontWeight.Medium, maxLines = 1)
                Text(if (canAct) "点击使用" else "等待回合", color = TextTertiary, fontSize = TBodySmall, maxLines = 1)
            }
            Spacer(Modifier.height(8.dp))

            if (self.items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SurfaceCard)
                        .padding(vertical = 18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (state.mode.isEndless) "道具已用完 · 下次补货会补给" else "道具已用完 · 下一局重新发放",
                        color = TextTertiary,
                        fontSize = TBody,
                        maxLines = 1,
                    )
                }
            } else {
                val rows = self.items.chunked(2)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEachIndexed { rIdx, pair ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEachIndexed { cIdx, item ->
                                val index = rIdx * 2 + cIdx
                                val usable = canAct && !busy
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(78.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (usable) SurfaceCardHi else SurfaceCard)
                                        .clickable(enabled = usable) { onUseItem(index) }
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                ) {
                                    Column {
                                        Text(
                                            item.cn,
                                            color = if (usable) TextPrimary else TextTertiary,
                                            fontSize = TBody,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            item.desc,
                                            color = if (usable) TextSecondary else TextTertiary,
                                            fontSize = 15.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------- 顶部战况条

@Composable
fun LogPanelContent(state: GameState, logs: List<LogLine>) {
    PanelSurface(radiusDp = 22) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(state.mode.cn, color = PicoBrandLight, fontSize = TTitle, fontWeight = FontWeight.Bold, maxLines = 1)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        when {
                            state.mode.isEndless -> "已补货 ${state.wavesSurvived} 次"
                            state.mode == GameMode.VERSUS -> "第 ${state.roundNumber}/3 局 · 玩家 1 ${state.winsPlayer} : ${state.winsDealer} 玩家 2"
                            else -> "第 ${state.roundNumber}/3 局 · 你 ${state.winsPlayer} : ${state.winsDealer}"
                        },
                        color = TextSecondary,
                        fontSize = TBodySmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
                StatusPill(
                    text = when (state.phase) {
                        Phase.TITLE -> "等待开局"
                        Phase.PLAYER_TURN -> if (state.mode == GameMode.VERSUS) "玩家 1 回合" else "你的回合"
                        Phase.DEALER_TURN -> if (state.mode == GameMode.VERSUS) "玩家 2 回合" else "对方行动"
                        Phase.ROUND_OVER -> "本局结束"
                        Phase.MATCH_OVER -> "对决落幕"
                    },
                    color = when (state.phase) {
                        Phase.PLAYER_TURN -> PicoPass
                        Phase.DEALER_TURN -> PicoError
                        else -> TextTertiary
                    },
                    filled = true,
                )
            }
            Spacer(Modifier.height(8.dp))
            HairDivider()
            Spacer(Modifier.height(8.dp))
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                logs.takeLast(3).forEach { line ->
                    val color = when (line.kind) {
                        LogKind.SYSTEM -> TextSecondary
                        LogKind.PLAYER_ACTION -> PicoBrandLight
                        LogKind.DEALER_ACTION -> PicoAlert
                        LogKind.DEALER_TALK -> PicoAlert
                        LogKind.SHOT -> if (line.shot?.live == true) PicoError else PicoBrandLight
                        LogKind.RESULT -> TextPrimary
                        LogKind.GOOD -> PicoPass
                        LogKind.BAD -> PicoError
                    }
                    Text(
                        text = line.text,
                        color = color,
                        fontSize = TBodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------- 中央开始 / 结算面板

@Composable
fun CenterModalContent(
    state: GameState,
    selectedMode: GameMode,
    onSelectMode: (GameMode) -> Unit,
    onStartMatch: () -> Unit,
    onNextRound: () -> Unit,
) {
    PanelSurface(radiusDp = 26) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp)) {
            when (state.phase) {
                Phase.TITLE -> {
                    Text(
                        "十二号轮盘",
                        color = TextPrimary,
                        fontSize = TDisplay,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "PICO OS 6 原生 · 霰弹轮盘赌",
                        color = TextTertiary,
                        fontSize = TBodySmall,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(8.dp))
                    HairDivider()
                    Spacer(Modifier.height(8.dp))
                    Text("选择玩法", color = TextSecondary, fontSize = TBody, fontWeight = FontWeight.Medium, maxLines = 1)
                    Spacer(Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        GameMode.entries.chunked(2).forEach { pair ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { mode ->
                                    ModeCard(
                                        mode = mode,
                                        selected = mode == selectedMode,
                                        modifier = if (pair.size == 1) Modifier.fillMaxWidth() else Modifier.weight(1f),
                                        onClick = { onSelectMode(mode) },
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        selectedMode.desc,
                        color = TextSecondary,
                        fontSize = TBodySmall,
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.weight(1f))
                    ActionButton(
                        label = "坐下 · 开始对决",
                        sub = "当前玩法：${selectedMode.cn} · ${selectedMode.tagline}",
                        container = PicoBrand,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onStartMatch,
                    )
                }

                Phase.ROUND_OVER -> {
                    val playerName = if (state.mode == GameMode.VERSUS) "玩家 1" else "你"
                    val opponentName = if (state.mode == GameMode.VERSUS) "玩家 2" else "庄家"
                    Text(
                        "第 ${state.roundNumber} 局结束",
                        color = TextPrimary,
                        fontSize = TDisplay,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "$playerName ${state.winsPlayer} : ${state.winsDealer} $opponentName",
                        color = TextPrimary,
                        fontSize = TTitle,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(6.dp))
                    val nextCfg = Rules.configFor(state.mode, state.roundIndex + 1)
                    Text(
                        "下一局 · 生命 ${nextCfg.maxHp} · ${nextCfg.live} 实弹 + ${nextCfg.blank} 空包 · ${nextCfg.itemsPerSide} 件道具",
                        color = TextSecondary,
                        fontSize = TBodySmall,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.weight(1f))
                    ActionButton(
                        label = "进入第 ${state.roundIndex + 2} 局",
                        container = PicoBrand,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onNextRound,
                    )
                }

                Phase.MATCH_OVER -> {
                    val won = if (state.mode.isEndless) state.lastWinner == Turn.PLAYER
                    else state.winsPlayer > state.winsDealer
                    val playerName = if (state.mode == GameMode.VERSUS) "玩家 1" else "你"
                    val opponentName = if (state.mode == GameMode.VERSUS) "玩家 2" else "庄家"
                    Text(
                        when {
                            state.mode.isEndless -> if (won) "你撑到了最后" else "你倒在了牌桌前"
                            state.mode == GameMode.VERSUS -> if (won) "$playerName 赢得整场" else "$opponentName 赢得整场"
                            won -> "你活着走了出去"
                            else -> "你倒在了牌桌前"
                        },
                        color = if (won) PicoPass else PicoError,
                        fontSize = TDisplay,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        if (state.mode.isEndless) "生存 ${state.wavesSurvived} 次补货"
                        else "最终比分 · $playerName ${state.winsPlayer} : ${state.winsDealer} $opponentName",
                        color = TextPrimary,
                        fontSize = TTitle,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (won) "这一局，命运站在你这边。" else "枪声散去，再来一次把命赢回来。",
                        color = TextSecondary,
                        fontSize = TBodySmall,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                    Spacer(Modifier.weight(1f))
                    ActionButton(
                        label = "再来一场",
                        sub = "重置比分，从第 1 局开始",
                        container = PicoBrand,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onStartMatch,
                    )
                }

                else -> {}
            }
        }
    }
}

/** 玩法选择卡片 */
@Composable
private fun ModeCard(
    mode: GameMode,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) PicoBrand.copy(alpha = 0.16f) else SurfaceCard)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) PicoBrand else HairlineEdge,
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(
                interactionSource = interactionSource,
                indication = com.pico.spatial.ui.design.PicoIndication { PicoBrand.copy(alpha = 0.45f) },
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Column {
            Text(
                mode.cn,
                color = if (selected) TextPrimary else TextSecondary,
                fontSize = TBody,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                mode.tagline,
                color = if (selected) PicoBrandLight else TextTertiary,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RuleLine(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(PicoBrand)
        )
        Spacer(Modifier.width(10.dp))
        Text(text, color = TextSecondary, fontSize = TBody, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

// ---------------------------------------------------------------------- 桌上小标签与墙面霓虹

@Composable
fun SmallTag(text: String, color: Color, onClick: (() -> Unit)? = null) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(50))
            .background(Color(0xCC12151B))
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = com.pico.spatial.ui.design.PicoIndication { color.copy(alpha = 0.5f) },
                        onClick = onClick,
                    )
                } else Modifier
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = color, fontSize = TBody, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1)
    }
}

/**
 * 墙面招牌：透明材质，文字直接悬浮在 3D 霓虹灯框内，
 * 背后一层偏移的暗红光晕模拟霓虹辉光。
 */
@Composable
fun WallNeonContent() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "地下俱乐部 · 第12号桌",
            color = Color(0xFFFF2A1E),
            fontSize = 92.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.offset(y = 4.dp),
        )
        Text(
            text = "地下俱乐部 · 第12号桌",
            color = Color(0xFFFF8A7A),
            fontSize = 92.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}
