package com.atian.gaugeroulette.game

import kotlin.random.Random

/** 庄家的一次决策 */
sealed class DealerAction {
    data class UseItem(val item: ItemType) : DealerAction()
    data class Shoot(val atSelf: Boolean) : DealerAction()
    data object Wait : DealerAction()
}

/**
 * 庄家 AI：会统计剩余实弹/空包弹、利用放大镜与一次性电话获取情报、
 * 在优势时用手铐和手锯扩大收益，并在劣势时用手铐自保。
 */
object DealerAI {

    fun decide(
        state: GameState,
        rng: Random = Random.Default,
        usedThisTurn: Set<ItemType> = emptySet(),
    ): DealerAction {
        if (state.phase != Phase.DEALER_TURN || state.turn != Turn.DEALER) return DealerAction.Wait
        val me = state.dealer
        val opp = state.player
        val items = me.items.filter { it !in usedThisTurn }.toMutableList()
        fun has(item: ItemType) = items.contains(item)
        // 绝命一发：打自己没有任何收益（空包照样换手，实弹还会自伤），因此永远不对自己开枪
        val forcedSwap = state.mode.forcesTurnSwap

        val knownTop = state.dealerKnown.top
        val liveCount = state.remainingLive
        val blankCount = state.remainingBlank
        val total = state.remaining.coerceAtLeast(1)
        val liveProb = state.dealerKnown.top?.let { if (it == ShellType.LIVE) 1f else 0f }
            ?: if (state.chamber.isEmpty()) 0f else liveCount.toFloat() / total

        // 1. 手铐：优势或准备动手时锁住玩家，防止对方反击
        if (has(ItemType.HANDCUFFS) && !opp.cuffed && me.items.size + opp.items.size > 0) {
            if (knownTop == ShellType.LIVE || (knownTop == null && liveProb >= 0.55f && rng.nextFloat() < 0.65f)) {
                return DealerAction.UseItem(ItemType.HANDCUFFS)
            }
        }

        // 2. 治疗：香烟优先，濒危时过期药也愿意赌
        if (me.hp < me.maxHp) {
            if (has(ItemType.CIGARETTE)) return DealerAction.UseItem(ItemType.CIGARETTE)
            if (has(ItemType.EXPIRED_MEDS) && me.hp <= 1 && liveProb < 0.75f && rng.nextFloat() < 0.45f) {
                return DealerAction.UseItem(ItemType.EXPIRED_MEDS)
            }
        }

        // 3. 情报：未知当前弹时优先放大镜；其次电话看第 2 发
        if (knownTop == null) {
            if (has(ItemType.MAGNIFIER) && (state.remaining > 1 || liveProb < 0.85f)) {
                return DealerAction.UseItem(ItemType.MAGNIFIER)
            }
            if (has(ItemType.BURNER_PHONE) && state.remaining >= 2 && state.dealerKnown.second == null) {
                return DealerAction.UseItem(ItemType.BURNER_PHONE)
            }
        }

        // 4. 已知当前弹种：实弹先锯枪管再打玩家；空包优先用道具化解
        val effectiveKnown = state.dealerKnown.top
        if (effectiveKnown == ShellType.LIVE) {
            if (has(ItemType.HANDSAW) && state.sawedFor != Turn.DEALER) {
                return DealerAction.UseItem(ItemType.HANDSAW)
            }
            return DealerAction.Shoot(atSelf = false)
        }

        if (effectiveKnown == ShellType.BLANK) {
            // 逆变器：把空包弹变成实弹打玩家
            if (has(ItemType.INVERTER)) {
                return DealerAction.UseItem(ItemType.INVERTER)
            }
            // 啤酒：把空包弹退掉，看看下一发（前提是下一发情报不错或弹仓里实弹占比高）
            if (has(ItemType.BEER) && state.remaining > 1) {
                val secondKnown = state.dealerKnown.second
                val nextLooksGood = secondKnown == ShellType.LIVE || (secondKnown == null && liveCount >= blankCount)
                if (nextLooksGood) return DealerAction.UseItem(ItemType.BEER)
            }
            // 遥控器：强制换手模式下，先按下遥控器再打空包，行动权会回到自己手里
            if (forcedSwap && has(ItemType.REMOTE)) {
                return DealerAction.UseItem(ItemType.REMOTE)
            }
            // 经典规则下直接对自己开枪，空包弹不会换手；绝命一发不允许打自己
            return DealerAction.Shoot(atSelf = !forcedSwap)
        }

        // 5. 未知当前弹：肾上腺素偷对方道具制造优势
        if (has(ItemType.ADRENALINE) && opp.items.isNotEmpty() && rng.nextFloat() < 0.7f) {
            return DealerAction.UseItem(ItemType.ADRENALINE)
        }

        // 5.5 遥控器：反转行动顺序 —— 等于多拿一次行动权，实弹概率高时值得赌
        if (has(ItemType.REMOTE) && liveProb >= 0.58f && rng.nextFloat() < 0.45f) {
            return DealerAction.UseItem(ItemType.REMOTE)
        }

        // 过期药补状态（血量不满时小概率尝试）
        if (me.hp < me.maxHp && has(ItemType.EXPIRED_MEDS) && liveProb > 0.55f && rng.nextFloat() < 0.35f) {
            return DealerAction.UseItem(ItemType.EXPIRED_MEDS)
        }

        // 手锯：准备朝玩家开枪且实弹概率高时先锯
        if (has(ItemType.HANDSAW) && state.sawedFor != Turn.DEALER && liveProb >= 0.55f) {
            return DealerAction.UseItem(ItemType.HANDSAW)
        }

        // 手铐：犹豫不决时也值得锁一下对方
        if (has(ItemType.HANDCUFFS) && !opp.cuffed && liveProb >= 0.5f && rng.nextFloat() < 0.5f) {
            return DealerAction.UseItem(ItemType.HANDCUFFS)
        }

        // 6. 概率决策开枪
        return when {
            liveProb >= 0.52f -> DealerAction.Shoot(atSelf = false)
            liveProb <= 0.36f -> DealerAction.Shoot(atSelf = !forcedSwap)
            else -> {
                // 中间概率结合局势：血量领先倾向打对方，落后则保守打自己
                val cautious = me.hp < opp.hp
                val atSelf = if (cautious) rng.nextFloat() < 0.7f else rng.nextFloat() < 0.35f
                DealerAction.Shoot(atSelf = !forcedSwap && atSelf)
            }
        }
    }
}
