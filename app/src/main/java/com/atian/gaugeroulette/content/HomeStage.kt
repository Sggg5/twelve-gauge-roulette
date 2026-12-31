package com.atian.gaugeroulette.content

import android.content.pm.ApplicationInfo
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import com.atian.gaugeroulette.game.GameEngine
import com.atian.gaugeroulette.game.GameMode
import com.atian.gaugeroulette.game.GameState
import com.atian.gaugeroulette.game.LogKind
import com.atian.gaugeroulette.game.LogLine
import com.atian.gaugeroulette.game.Phase
import com.atian.gaugeroulette.game.Turn
import com.atian.gaugeroulette.platform.DebugBridge
import com.atian.gaugeroulette.scene.SceneController
import com.atian.gaugeroulette.sound.SoundManager
import com.atian.gaugeroulette.ui.CenterModalContent
import com.atian.gaugeroulette.ui.DealerPanelContent
import com.atian.gaugeroulette.ui.LogPanelContent
import com.atian.gaugeroulette.ui.MeterSpatialPanel
import com.atian.gaugeroulette.ui.PlayerPanelContent
import com.atian.gaugeroulette.ui.SmallTag
import com.atian.gaugeroulette.ui.WallNeonContent
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import com.pico.spatial.ui.platform.HandController
import com.pico.spatial.ui.platform.HandControllerHapticType
import com.pico.spatial.ui.platform.LocalHandControllerHaptic
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun HomeStage() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = remember { GameEngine() }
    val sound = remember { SoundManager(context.applicationContext) }
    val scene = remember { SceneController(sound) }
    val haptic = LocalHandControllerHaptic.current

    // 读取 PICO 官方设计令牌（配色 / 字号 / 间距），用于对齐设计体系

    val hudStateState = remember { mutableStateOf(engine.snapshot()) }
    val visibleLogsState = remember { mutableStateOf<List<LogLine>>(emptyList()) }
    val busyState = remember { mutableStateOf(false) }
    val hitFlashState = remember { mutableStateOf(false) }
    val modeState = remember { mutableStateOf(GameMode.DUEL) }

    // 启动后轮询直到拿到有效头显位姿并完成对齐（Full Space 下 HMD Tracking 就绪需要短暂时间）
    LaunchedEffect(Unit) {
        repeat(24) {
            delay(300)
            if (scene.alignWorldToCamera()) return@LaunchedEffect
        }
    }

    fun buzz(level: Int, freq: Int, ms: Int, both: Boolean = false) {
        runCatching {
            val type = HandControllerHapticType(level.coerceIn(0, 255), freq.coerceIn(40, 500), ms.coerceIn(0, 1000))
            haptic.feedback(type, HandController.Right)
            if (both) haptic.feedback(type, HandController.Left)
        }
    }

    fun logState(tag: String, s: GameState) {
        Log.i(
            "GRState",
            "$tag mode=${s.mode} phase=${s.phase} round=${s.roundNumber} hpP=${s.player.hp}/${s.player.maxHp} hpD=${s.dealer.hp}/${s.dealer.maxHp} " +
                "live=${s.remainingLive} blank=${s.remainingBlank} wins=${s.winsPlayer}:${s.winsDealer} waves=${s.wavesSurvived} " +
                "winner=${s.lastWinner} turn=${s.turn} cuffP=${s.player.cuffed} cuffD=${s.dealer.cuffed} saw=${s.sawedFor} " +
                "items=[${s.player.items.joinToString(",") { it.cn }}] busy=${busyState.value}"
        )
    }

    /** 当前该由谁行动：双人同机时第二位玩家也由真人操作 */
    fun actorOf(s: GameState): Turn =
        if (s.mode.secondPlayerIsHuman) (s.turn ?: Turn.PLAYER) else Turn.PLAYER

    fun syncAfter(s: GameState) {
        hudStateState.value = s
        scene.syncWorld(s)
        val modalVisible = s.phase == Phase.TITLE || s.phase == Phase.ROUND_OVER || s.phase == Phase.MATCH_OVER
        // 模态出现时收起侧边面板，避免与中央面板重叠（PICO 空间 UI 同样强调单一焦点）
        scene.setPanelVisible("center", modalVisible)
        scene.setPanelVisible("left", !modalVisible)
        scene.setPanelVisible("right", !modalVisible)
        scene.setPanelVisible("top", !modalVisible)
        logState("sync", s)
    }

    suspend fun playLogs(logs: List<LogLine>, finalSnap: GameState) {
        for (line in logs) {
            Log.i("GRLog", "${line.kind.name}: ${line.text}")
            visibleLogsState.value = (visibleLogsState.value + line).takeLast(6)
            when {
                line.shot != null -> {
                    val shot = line.shot
                    scene.animateShot(shot) {
                        hudStateState.value = finalSnap
                        scene.syncWorld(finalSnap)
                        if (shot.live) {
                            val playerVictim = (shot.byPlayer && shot.atSelf) || (!shot.byPlayer && !shot.atSelf)
                            if (playerVictim) {
                                hitFlashState.value = true
                                buzz(255, 90, 350, both = true)
                            } else {
                                scene.setDealerEyesRed(true)
                            }
                        } else {
                            buzz(120, 220, 45)
                        }
                    }
                    hitFlashState.value = false
                    scene.setDealerEyesRed(false)
                }
                line.itemUsed != null -> {
                    scene.animateItem(line.itemUsed, byPlayer = line.byPlayer) {
                        hudStateState.value = finalSnap
                        scene.syncWorld(finalSnap)
                    }
                    scene.syncWorld(finalSnap)
                    buzz(110, 200, 40)
                }
                line.text.contains("装填") -> {
                    scene.playReloadFx()
                    delay(620)
                }
                line.text.contains("跳过了这个回合") -> {
                    sound.play(SoundManager.Sfx.CUFFS, volume = 0.8f)
                    delay(420)
                }
                else -> delay(110)
            }
        }
    }

    fun playRoundEndSoundIfNeeded(prev: Phase, s: GameState) {
        if (s.phase != Phase.ROUND_OVER && s.phase != Phase.MATCH_OVER) return
        if (prev == Phase.ROUND_OVER || prev == Phase.MATCH_OVER) return
        val playerWon = if (s.mode.isEndless) s.lastWinner == Turn.PLAYER
        else s.winsPlayer > s.winsDealer
        sound.play(if (playerWon) SoundManager.Sfx.WIN else SoundManager.Sfx.LOSE, volume = 0.85f)
    }

    suspend fun runDealerFlowIfNeeded() {
        // 双人同机：第二位玩家由真人操作，庄家 AI 不介入
        if (engine.snapshot().mode.secondPlayerIsHuman) return
        var guard = 0
        while (engine.snapshot().phase == Phase.DEALER_TURN && guard++ < 30) {
            val beforePhase = engine.snapshot().phase
            syncAfter(engine.snapshot())
            delay(680)
            val logs = engine.dealerStep()
            val snap = engine.snapshot()
            if (logs.isEmpty()) break
            playLogs(logs, snap)
            syncAfter(snap)
            playRoundEndSoundIfNeeded(beforePhase, snap)
            delay(380)
        }
    }

    fun playerShoot(atSelf: Boolean) {
        if (busyState.value) return
        val before = engine.snapshot()
        val actor = actorOf(before)
        val expected = if (actor == Turn.PLAYER) Phase.PLAYER_TURN else Phase.DEALER_TURN
        if (before.phase != expected) return
        busyState.value = true
        val prevPhase = before.phase
        val logs = engine.shoot(actor, atSelf)
        val snap = engine.snapshot()
        buzz(160, 150, 60)
        scope.launch {
            playLogs(logs, snap)
            syncAfter(snap)
            playRoundEndSoundIfNeeded(prevPhase, snap)
            runDealerFlowIfNeeded()
            syncAfter(engine.snapshot())
            busyState.value = false
        }
    }

    fun playerUseItem(index: Int) {
        if (busyState.value) return
        val before = engine.snapshot()
        val actor = actorOf(before)
        val expected = if (actor == Turn.PLAYER) Phase.PLAYER_TURN else Phase.DEALER_TURN
        if (before.phase != expected) return
        val logs = engine.useItem(actor, index)
        if (logs.isEmpty()) return
        busyState.value = true
        val prevPhase = engine.snapshot().phase
        val snap = engine.snapshot()
        scope.launch {
            playLogs(logs, snap)
            syncAfter(snap)
            playRoundEndSoundIfNeeded(prevPhase, snap)
            runDealerFlowIfNeeded()
            syncAfter(engine.snapshot())
            busyState.value = false
        }
    }

    fun startOrContinue() {
        if (busyState.value) return
        busyState.value = true
        scope.launch {
            val ph = engine.snapshot().phase
            engine.setMode(modeState.value)
            if (ph == Phase.ROUND_OVER) {
                engine.nextRound()
            } else {
                engine.startMatch()
            }
            val s = engine.snapshot()
            visibleLogsState.value = s.log.takeLast(6)
            for (l in s.log.takeLast(6)) Log.i("GRLog", "${l.kind.name}: ${l.text}")
            syncAfter(s)
            scene.playReloadFx()
            delay(500)
            busyState.value = false
            logState("ready", engine.snapshot())
        }
    }

    fun handle3DAction(actionId: String) {
        when {
            actionId.startsWith("item:") -> actionId.removePrefix("item:").toIntOrNull()?.let { playerUseItem(it) }
            actionId == "shoot_dealer" || actionId == "dealer" -> playerShoot(atSelf = false)
            actionId == "shoot_self" -> playerShoot(atSelf = true)
        }
    }

    // debug 自动化测试入口（release 无接收器）
    val isDebuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    DisposableEffect(isDebuggable) {
        if (isDebuggable) {
            DebugBridge.handler = { cmd ->
                when {
                    cmd == "start" -> startOrContinue()
                    cmd == "shoot_dealer" -> playerShoot(false)
                    cmd == "shoot_self" -> playerShoot(true)
                    cmd == "recenter" -> scene.alignWorldToCamera()
                    cmd == "cam:default" -> scene.alignToDefaultSpot()
                    cmd.startsWith("item:") -> cmd.removePrefix("item:").toIntOrNull()?.let { playerUseItem(it) }
                    cmd.startsWith("mode:") -> cmd.removePrefix("mode:").uppercase().let { name ->
                        GameMode.entries.firstOrNull { it.name == name }?.let {
                            modeState.value = it
                            Log.i("GRState", "debug mode=$it")
                        }
                    }
                }
            }
        }
        onDispose {
            if (isDebuggable) DebugBridge.handler = null
            scene.releaseTracking()
            sound.release()
        }
    }

    // ---- 空间 2D 面板组件（米制尺寸：1m ≈ 1250.dp 内部画布） ----
    val leftPanel = MeterSpatialPanel(0.54f, 0.56f) {
        val s = hudStateState.value
        val versus = s.mode.secondPlayerIsHuman
        val p2Acting = versus && s.turn == Turn.DEALER
        DealerPanelContent(
            state = s,
            busy = busyState.value,
            hitFlash = hitFlashState.value,
            swap = p2Acting,
            opponentName = if (versus) (if (p2Acting) "玩家 1" else "玩家 2") else "庄家",
            shootOpponentLabel = if (p2Acting) "轰向玩家 1" else if (versus) "轰向玩家 2" else "轰向庄家",
            shootOpponentSub = if (s.mode.forcesTurnSwap) "打完必换手" else "实弹换手",
            shootSelfSub = if (s.mode.forcesTurnSwap) "每枪必换手" else "空包保回合",
            waitingPartner = versus && !p2Acting && s.phase == Phase.DEALER_TURN,
            onShootOpponent = { playerShoot(false) },
            onShootSelf = { playerShoot(true) },
            onRecenter = {
                scene.alignWorldToCamera()
                buzz(90, 180, 35)
            },
        )
    }
    val rightPanel = MeterSpatialPanel(0.54f, 0.56f) {
        val s = hudStateState.value
        val versus = s.mode.secondPlayerIsHuman
        val p2Acting = versus && s.turn == Turn.DEALER
        PlayerPanelContent(
            state = s,
            busy = busyState.value,
            swap = p2Acting,
            selfName = if (versus) (if (p2Acting) "玩家 2" else "玩家 1") else "你",
            onUseItem = { idx -> playerUseItem(idx) },
        )
    }
    val topPanel = MeterSpatialPanel(0.90f, 0.28f) {
        LogPanelContent(state = hudStateState.value, logs = visibleLogsState.value)
    }
    val centerPanel = MeterSpatialPanel(0.74f, 0.52f) {
        CenterModalContent(
            state = hudStateState.value,
            selectedMode = modeState.value,
            onSelectMode = { modeState.value = it },
            onStartMatch = { startOrContinue() },
            onNextRound = { startOrContinue() },
        )
    }
    val labelDealerPanel = MeterSpatialPanel(0.19f, 0.055f, material = com.pico.spatial.ui.platform.Material.None, cornerRadiusDp = 0f) {
        val s = hudStateState.value
        val targetName = when {
            s.mode == GameMode.VERSUS && s.turn == Turn.DEALER -> "玩家 1"
            s.mode == GameMode.VERSUS -> "玩家 2"
            else -> "庄家"
        }
        SmallTag("轰向$targetName", color = Color(0xFFFF5A4E), onClick = { playerShoot(false) })
    }
    val labelSelfPanel = MeterSpatialPanel(0.19f, 0.055f, material = com.pico.spatial.ui.platform.Material.None, cornerRadiusDp = 0f) {
        SmallTag("对准自己", color = Color(0xFFE8EAF0), onClick = { playerShoot(true) })
    }
    val wallSignPanel = MeterSpatialPanel(0.98f, 0.26f, material = com.pico.spatial.ui.platform.Material.None, cornerRadiusDp = 0f) {
        WallNeonContent()
    }

    SpatialView(
        modifier = Modifier
            .pointerInput(Unit) {
                detectSpatialTapGesture(
                    context = context,
                    targetedToEntity = TargetEntity.any { (it.getName()?.startsWith("act:")) == true },
                ) { tap ->
                    val actionId = tap.targetEntity?.getName()?.removePrefix("act:").orEmpty()
                    Log.i("GRInput", "3D tap action=$actionId")
                    handle3DAction(actionId)
                }
            },
        initial = { content, _ ->
            scene.build(content)
            scene.bindPanel("left", leftPanel, Vector3(-0.50f, 1.27f, -1.22f), yawDeg = 22f)
            scene.bindPanel("right", rightPanel, Vector3(0.50f, 1.27f, -1.22f), yawDeg = -22f)
            scene.bindPanel("top", topPanel, Vector3(0f, 1.88f, -1.58f), yawDeg = 0f, pitchDeg = 8f)
            scene.bindPanel("center", centerPanel, Vector3(0f, 1.42f, -1.32f), yawDeg = 0f, visible = true)
            scene.bindPanel("btnLabelDealer", labelDealerPanel, Vector3(-0.30f, 0.99f, -0.52f), yawDeg = 16f, pitchDeg = -24f)
            scene.bindPanel("btnLabelSelf", labelSelfPanel, Vector3(0.30f, 0.99f, -0.52f), yawDeg = -16f, pitchDeg = -24f)
            scene.bindPanel("wallSign", wallSignPanel, Vector3(0f, 2.72f, -3.03f))
            scene.syncWorld(hudStateState.value)
            // 标题阶段只保留中央模态，收起侧边面板
            scene.setPanelVisible("center", true)
            scene.setPanelVisible("left", false)
            scene.setPanelVisible("right", false)
            scene.setPanelVisible("top", false)
            scene.alignWorldToCamera()
            visibleLogsState.value = listOf(
                LogLine("欢迎来到地下俱乐部 —— 与庄家来一局三局两胜的轮盘赌。", LogKind.DEALER_TALK)
            )
            Log.i("GRState", "HomeStage initial built")
        },
        update = { _, _ -> },
    )
}
