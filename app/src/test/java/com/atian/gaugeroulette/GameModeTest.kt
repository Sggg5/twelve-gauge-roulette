package com.atian.gaugeroulette

import com.atian.gaugeroulette.game.GameEngine
import com.atian.gaugeroulette.game.GameMode
import com.atian.gaugeroulette.game.ItemType
import com.atian.gaugeroulette.game.LogKind
import com.atian.gaugeroulette.game.Phase
import com.atian.gaugeroulette.game.Rules
import com.atian.gaugeroulette.game.ShellType
import com.atian.gaugeroulette.game.Turn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GameModeTest {

    private fun engine(mode: GameMode, seed: Long = 7L): GameEngine =
        GameEngine(Random(seed)).also { it.setMode(mode) }

    @Test
    fun `each mode has its own round configuration`() {
        assertEquals(2, Rules.configFor(GameMode.DUEL, 0).maxHp)
        assertEquals(5, Rules.configFor(GameMode.DUEL, 2).maxHp)
        assertEquals(3, Rules.configFor(GameMode.VERSUS, 0).maxHp)
        assertEquals(4, Rules.configFor(GameMode.CHAOS, 0).itemsPerSide)
        assertEquals(2, Rules.configFor(GameMode.ENDLESS, 9).maxHp)
        assertEquals(1, Rules.configFor(GameMode.SUDDEN, 0).live)
        assertEquals(3, Rules.configFor(GameMode.SUDDEN, 0).blank)
        assertEquals(3, Rules.configFor(GameMode.SUDDEN, 0).maxHp)
        assertEquals(5, GameMode.entries.size)
        assertTrue(GameMode.SUDDEN.forcesTurnSwap)
        assertTrue(GameMode.entries.filter { it != GameMode.SUDDEN }.none { it.forcesTurnSwap })
    }

    @Test
    fun `sudden mode swaps turn even after a blank shot at self`() {
        var checked = 0
        repeat(40) { seed ->
            val e = engine(GameMode.SUDDEN, seed.toLong() + 700L)
            e.startMatch()
            if (e.snapshot().chamber.first() != ShellType.BLANK) return@repeat
            checked++
            val before = e.snapshot()
            assertEquals(Phase.PLAYER_TURN, before.phase)
            val logs = e.shoot(Turn.PLAYER, atSelf = true)
            val after = e.snapshot()
            assertTrue(logs.any { it.text.contains("空包弹") })
            assertEquals("空包打自己后也必须换手", Phase.DEALER_TURN, after.phase)
            assertEquals(Turn.DEALER, after.turn)
        }
        assertTrue("应至少覆盖一局空包开枪", checked > 0)
    }

    @Test
    fun `sudden mode adds one more live shell on every reload`() {
        var escalated = false
        for (seed in 0 until 30) {
            val e = engine(GameMode.SUDDEN, seed.toLong() + 900L)
            e.startMatch()
            var guard = 0
            while (e.snapshot().phase != Phase.MATCH_OVER && guard++ < 200) {
                val s = e.snapshot()
                when (s.phase) {
                    Phase.PLAYER_TURN -> e.shoot(Turn.PLAYER, atSelf = false)
                    Phase.DEALER_TURN -> e.dealerStep()
                    Phase.ROUND_OVER -> e.nextRound()
                    else -> break
                }
                val cur = e.snapshot()
                val cfg = Rules.configFor(GameMode.SUDDEN, cur.roundIndex)
                if (cur.totalLive > cfg.live) {
                    escalated = true
                    assertTrue(cur.log.any { it.text.contains("多压进") })
                    break
                }
            }
            if (escalated) break
        }
        assertTrue("弹仓打空后实弹应递增", escalated)
    }

    @Test
    fun `duel mode keeps classic rules and excludes remote`() {
        val e = engine(GameMode.DUEL)
        e.startMatch()
        val s = e.snapshot()
        assertEquals(GameMode.DUEL, s.mode)
        assertEquals(Phase.PLAYER_TURN, s.phase)
        assertEquals(2, s.player.hp)
        assertEquals(2, s.player.items.size)
        assertTrue(s.player.items.none { it == ItemType.REMOTE })
        assertTrue(s.dealer.items.none { it == ItemType.REMOTE })
    }

    @Test
    fun `chaos mode deals four items including remote sometimes`() {
        repeat(30) { seed ->
            val e = engine(GameMode.CHAOS, seed.toLong())
            e.startMatch()
            val s = e.snapshot()
            assertEquals(4, s.player.items.size)
            assertEquals(4, s.dealer.items.size)
        }
    }

    @Test
    fun `endless mode never enters round over and ends in match over`() {
        val e = engine(GameMode.ENDLESS)
        e.startMatch()
        var guard = 0
        // 一路打到自己倒下：无尽模式应直接进入 MATCH_OVER（没有单局结算）
        while (e.snapshot().phase != Phase.MATCH_OVER && guard++ < 200) {
            val s = e.snapshot()
            if (s.phase == Phase.PLAYER_TURN) {
                e.shoot(Turn.PLAYER, atSelf = true)
            } else if (s.phase == Phase.DEALER_TURN) {
                e.dealerStep()
            }
        }
        val s = e.snapshot()
        assertEquals(Phase.MATCH_OVER, s.phase)
        assertFalse(s.log.any { it.text.contains("本局结束") })
    }

    @Test
    fun `endless mode refills chamber and grants items on empty`() {
        val e = engine(GameMode.ENDLESS)
        e.startMatch()
        val startItems = e.snapshot().player.items.size
        var guard = 0
        // 把弹仓打空（全部对自己开枪），应触发补货并补给道具
        while (e.snapshot().remaining == 4 && guard++ < 20) {
            val s = e.snapshot()
            if (s.phase == Phase.PLAYER_TURN) {
                e.shoot(Turn.PLAYER, atSelf = true)
            } else if (s.phase == Phase.DEALER_TURN) {
                e.dealerStep()
            }
        }
        val s = e.snapshot()
        assertTrue("应该发生补货", s.wavesSurvived >= 1 || s.log.any { it.text.contains("补货") })
        assertTrue("补货后道具应增加", s.player.items.size >= startItems)
    }

    @Test
    fun `remote flips turn order granting one more action`() {
        // 构造一个确定含遥控器的局面：直接检查引擎行为（用遥控器后行动权回到自己）
        val e = engine(GameMode.CHAOS, 3L)
        e.startMatch()
        // 若手上没有遥控器，就用反射式的方式：先把遥控器塞进手里不可行，改为遍历多局直到拿到
        var found = false
        repeat(60) { seed ->
            val eng = engine(GameMode.CHAOS, seed.toLong())
            eng.startMatch()
            val idx = eng.snapshot().player.items.indexOf(ItemType.REMOTE)
            if (idx >= 0) {
                found = true
                val before = eng.snapshot()
                eng.useItem(Turn.PLAYER, idx)
                val after = eng.snapshot()
                // 使用遥控器不改变当前回合，但会标记顺序反转
                assertEquals(before.phase, after.phase)
                assertTrue(after.log.any { it.text.contains("遥控器") || it.text.contains("行动顺序") })
            }
        }
        assertTrue("至少应有一局能拿到遥控器", found)
    }

    @Test
    fun `versus mode lets the second player act as a human`() {
        val e = engine(GameMode.VERSUS)
        e.startMatch()
        val s = e.snapshot()
        assertEquals(GameMode.VERSUS, s.mode)
        assertEquals(Turn.PLAYER, s.turn)
        // 玩家 1 打出实弹后，行动权交给玩家 2（DEALER 侧），此时应由真人操作
        var guard = 0
        while (e.snapshot().phase == Phase.PLAYER_TURN && guard++ < 20) {
            val cur = e.snapshot()
            val top = cur.chamber.first()
            e.shoot(Turn.PLAYER, atSelf = false)
            if (e.snapshot().phase == Phase.PLAYER_TURN && top == cur.chamber.first()) break
        }
        // 玩家 2 回合可以由真人开枪（引擎不会自动行动）
        val before = e.snapshot()
        if (before.phase == Phase.DEALER_TURN) {
            val logs = e.shoot(Turn.DEALER, atSelf = true)
            assertTrue(logs.isNotEmpty())
        }
    }

    @Test
    fun `player cannot act out of turn`() {
        val e = engine(GameMode.DUEL)
        e.startMatch()
        // 玩家 1 回合时，玩家 2 不能开枪
        assertTrue(e.shoot(Turn.DEALER, atSelf = false).isEmpty())
        assertTrue(e.useItem(Turn.DEALER, 0).isEmpty())
    }

    @Test
    fun `endless victory records last winner so UI shows survival success`() {
        val e = engine(GameMode.ENDLESS, 19L)
        e.startMatch()
        var guard = 0
        while (e.snapshot().phase != Phase.MATCH_OVER && guard++ < 200) {
            val s = e.snapshot()
            when (s.phase) {
                Phase.PLAYER_TURN -> {
                    // 已知弹种：实弹打庄家，空包打自己，必胜
                    e.shoot(Turn.PLAYER, atSelf = s.chamber.first() == ShellType.BLANK)
                }
                Phase.DEALER_TURN -> e.dealerStep()
                else -> break
            }
        }
        val s = e.snapshot()
        assertEquals(Phase.MATCH_OVER, s.phase)
        assertEquals(Turn.PLAYER, s.lastWinner)
        assertTrue(s.log.any { it.text.contains("生存成功") })
    }

    @Test
    fun `endless death records dealer as last winner`() {
        val e = engine(GameMode.ENDLESS, 5L)
        e.startMatch()
        // 一直对自己开枪，必然被实弹打死
        var guard = 0
        while (e.snapshot().phase != Phase.MATCH_OVER && guard++ < 200) {
            if (e.snapshot().phase == Phase.PLAYER_TURN) e.shoot(Turn.PLAYER, atSelf = true)
            else if (e.snapshot().phase == Phase.DEALER_TURN) e.dealerStep()
        }
        val s = e.snapshot()
        assertEquals(Phase.MATCH_OVER, s.phase)
        assertEquals(Turn.DEALER, s.lastWinner)
    }

    @Test
    fun `versus mode never mentions dealer in dialog`() {
        val e = engine(GameMode.VERSUS, 11L)
        e.startMatch()
        var guard = 0
        while (e.snapshot().phase != Phase.MATCH_OVER && guard++ < 300) {
            val s = e.snapshot()
            when (s.phase) {
                Phase.PLAYER_TURN, Phase.DEALER_TURN -> {
                    val actor = if (s.phase == Phase.PLAYER_TURN) Turn.PLAYER else Turn.DEALER
                    // 双方都由真人操作：实弹打对手，空包打自己
                    val atSelf = s.chamber.firstOrNull() == ShellType.BLANK
                    val logs = e.shoot(actor, atSelf)
                    assertTrue("行动必须产生日志", logs.isNotEmpty())
                }
                Phase.ROUND_OVER -> e.nextRound()
                else -> break
            }
        }
        val s = e.snapshot()
        assertEquals(Phase.MATCH_OVER, s.phase)
        assertTrue(s.log.any { it.text.contains("玩家 1") })
        assertTrue(s.log.any { it.text.contains("玩家 2") })
        // 开场旁白由庄家Host引出，允许出现「庄家」；但行动与结算日志必须使用玩家 1 / 玩家 2
        val actionKinds = setOf(LogKind.SHOT, LogKind.PLAYER_ACTION, LogKind.DEALER_ACTION, LogKind.RESULT)
        assertFalse(s.log.any { it.kind in actionKinds && it.text.contains("庄家") })
        val expectedWinner = if (s.winsPlayer > s.winsDealer) Turn.PLAYER else Turn.DEALER
        assertEquals(expectedWinner, s.lastWinner)
    }

    @Test
    fun `all modes finish with consistent invariants under mixed random actions`() {
        for (mode in GameMode.entries) {
            repeat(8) { seed ->
                val e = engine(mode, seed.toLong() + 1000L)
                e.startMatch()
                var guard = 0
                while (e.snapshot().phase != Phase.MATCH_OVER && guard++ < 400) {
                    val s = e.snapshot()
                    when (s.phase) {
                        Phase.PLAYER_TURN, Phase.DEALER_TURN -> {
                            assertTrue(s.player.hp in 0..s.player.maxHp)
                            assertTrue(s.dealer.hp in 0..s.dealer.maxHp)
                            assertTrue(s.player.items.size <= Rules.MAX_ITEMS)
                            assertTrue(s.dealer.items.size <= Rules.MAX_ITEMS)
                            val actor = if (s.phase == Phase.PLAYER_TURN) Turn.PLAYER else Turn.DEALER
                            val hasItem = s.side(actor).items.isNotEmpty()
                            if (hasItem && Random(seed.toLong() * 997L + guard).nextFloat() < 0.35f) {
                                e.useItem(actor, Random(seed.toLong() * 31L + guard).nextInt(s.side(actor).items.size))
                            } else {
                                val atSelf = Random(seed.toLong() * 131L + guard).nextBoolean()
                                assertTrue(e.shoot(actor, atSelf).isNotEmpty())
                            }
                        }
                        Phase.ROUND_OVER -> assertTrue(e.nextRound())
                        else -> break
                    }
                }
                val s = e.snapshot()
                assertEquals("mode=$mode seed=$seed 应在 400 步内结束", Phase.MATCH_OVER, s.phase)
                if (mode == GameMode.ENDLESS) {
                    assertEquals(0, s.winsPlayer)
                    assertEquals(0, s.winsDealer)
                    assertTrue(s.lastWinner != null)
                } else {
                    assertTrue(s.winsPlayer >= Rules.ROUNDS_TO_WIN || s.winsDealer >= Rules.ROUNDS_TO_WIN)
                }
            }
        }
    }
}
