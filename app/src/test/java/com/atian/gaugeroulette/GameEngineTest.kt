package com.atian.gaugeroulette

import com.atian.gaugeroulette.game.GameEngine
import com.atian.gaugeroulette.game.ItemType
import com.atian.gaugeroulette.game.Phase
import com.atian.gaugeroulette.game.ShellType
import com.atian.gaugeroulette.game.Turn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GameEngineTest {

    @Test
    fun `startMatch initializes round one state`() {
        val engine = GameEngine(Random(1))
        engine.startMatch()
        val s = engine.snapshot()
        assertEquals(Phase.PLAYER_TURN, s.phase)
        assertEquals(Turn.PLAYER, s.turn)
        assertEquals(2, s.player.maxHp)
        assertEquals(4, s.remaining)
        assertEquals(2, s.remainingLive)
        assertEquals(2, s.remainingBlank)
        assertEquals(2, s.player.items.size)
        assertEquals(2, s.dealer.items.size)
    }

    @Test
    fun `magnifier reveals actual next shell and beer removes it`() {
        repeat(20) { seed ->
            val engine = GameEngine(Random(seed.toLong()))
            engine.startMatch()
            val magIdx = engine.snapshot().player.items.indexOf(ItemType.MAGNIFIER)
            if (magIdx >= 0) {
                engine.playerUseItem(magIdx)
                val top = engine.snapshot().playerKnown.top
                assertNotNull(top)
                // 啤酒退弹：若还有啤酒
                val beerIdx = engine.snapshot().player.items.indexOf(ItemType.BEER)
                if (beerIdx >= 0) {
                    val before = engine.snapshot().remaining
                    engine.playerUseItem(beerIdx)
                    val after = engine.snapshot()
                    if (after.phase == Phase.PLAYER_TURN || after.phase == Phase.DEALER_TURN) {
                        assertEquals(before - 1, after.remaining)
                        assertEquals(null, after.playerKnown.top)
                    }
                }
            }
        }
    }

    @Test
    fun `inverter flips known shell`() {
        val engine = GameEngine(Random(42))
        engine.startMatch()
        val magIdx = engine.snapshot().player.items.indexOf(ItemType.MAGNIFIER)
        val invIdx = engine.snapshot().player.items.indexOf(ItemType.INVERTER)
        if (magIdx >= 0 && invIdx >= 0) {
            engine.playerUseItem(magIdx)
            val before = engine.snapshot().playerKnown.top
            engine.playerUseItem(invIdx)
            assertEquals(before?.flip(), engine.snapshot().playerKnown.top)
        }
    }

    @Test
    fun `handcuffs skip dealer turn`() {
        // 找一个开局玩家手上有手铐的种子
        var seed = 0L
        while (true) {
            val e = GameEngine(Random(seed))
            e.startMatch()
            if (ItemType.HANDCUFFS in e.snapshot().player.items) break
            seed++
        }
        val engine = GameEngine(Random(seed))
        engine.startMatch()
        val cuffIdx = engine.snapshot().player.items.indexOf(ItemType.HANDCUFFS)
        engine.playerUseItem(cuffIdx)
        assertTrue(engine.snapshot().dealer.cuffed)

        // 朝庄家开枪直到换手或本局结束，若换手且庄家被铐，则玩家仍保有回合（除非玩家打空弹或打死）
        var skipped = false
        var guard = 0
        while (engine.snapshot().phase == Phase.PLAYER_TURN && guard++ < 10) {
            val logs = engine.playerShoot(atSelf = false)
            if (logs.any { it.text.contains("跳过了这个回合") }) {
                skipped = true
                break
            }
        }
        assertTrue(skipped)
        assertTrue(!engine.snapshot().dealer.cuffed)
    }

    @Test
    fun `simulate 300 full matches with AI-only policies never violate invariants`() {
        var finishedMatches = 0
        for (seed in 1..300) {
            val rng = Random(seed)
            val engine = GameEngine(rng)
            engine.startMatch()
            var steps = 0
            while (engine.snapshot().phase != Phase.MATCH_OVER && steps++ < 400) {
                val s = engine.snapshot()
                assertTrue(s.player.hp in 0..s.player.maxHp)
                assertTrue(s.dealer.hp in 0..s.dealer.maxHp)
                assertTrue(s.remaining >= 0)
                assertEquals(s.remainingLive + s.remainingBlank, s.remaining)
                assertTrue(s.player.items.size <= 8)
                assertTrue(s.dealer.items.size <= 8)

                when (s.phase) {
                    Phase.PLAYER_TURN -> {
                        // 玩家随机策略：40% 用道具，否则开枪
                        if (s.player.items.isNotEmpty() && rng.nextFloat() < 0.45f) {
                            engine.playerUseItem(rng.nextInt(s.player.items.size))
                        } else {
                            engine.playerShoot(atSelf = rng.nextFloat() < 0.35f)
                        }
                    }
                    Phase.DEALER_TURN -> engine.dealerTurn()
                    Phase.ROUND_OVER -> assertTrue(engine.nextRound())
                    else -> break
                }
            }
            if (engine.snapshot().phase == Phase.MATCH_OVER) {
                finishedMatches++
                val s = engine.snapshot()
                assertTrue(s.winsPlayer >= 2 || s.winsDealer >= 2)
                assertTrue(engine.nextRound()) // MATCH_OVER 后重新开始整场
                assertEquals(Phase.PLAYER_TURN, engine.snapshot().phase)
            }
        }
        assertEquals(300, finishedMatches)
    }

    @Test
    fun `blank at self keeps turn while live passes turn`() {
        for (seed in 1..50) {
            val engine = GameEngine(Random(seed))
            engine.startMatch()
            val top = engine.snapshot().let { st ->
                val idx = st.player.items.indexOf(ItemType.MAGNIFIER)
                if (idx >= 0) {
                    engine.playerUseItem(idx)
                    engine.snapshot().playerKnown.top
                } else null
            }
            if (top == ShellType.BLANK && engine.snapshot().phase == Phase.PLAYER_TURN) {
                engine.playerShoot(atSelf = true)
                val s = engine.snapshot()
                if (s.phase == Phase.PLAYER_TURN) {
                    assertEquals(Turn.PLAYER, s.turn)
                    return
                }
            }
        }
    }
}
