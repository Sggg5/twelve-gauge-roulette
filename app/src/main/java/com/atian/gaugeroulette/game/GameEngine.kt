package com.atian.gaugeroulette.game

import kotlin.random.Random

/**
 * 《十二号轮盘》规则引擎（纯 Kotlin，无 Android 依赖，可在 JVM 单元测试中直接驱动）。
 *
 * 所有公开动作（玩家开枪 / 玩家用道具 / 庄家回合）都会同步执行并把新增日志行作为返回值交给 UI，
 * UI 只负责按节奏播放这些日志与动画，不参与任何规则判定。
 */
class GameEngine(private val rng: Random = Random.Default) {

    private var phase = Phase.TITLE
    private var roundIndex = 0
    private var winsPlayer = 0
    private var winsDealer = 0
    private var player = Side(hp = 2, maxHp = 2)
    private var dealer = Side(hp = 2, maxHp = 2)
    private val chamber = mutableListOf<ShellType>()
    private var totalLive = 0
    private var totalBlank = 0
    private var turn: Turn? = null
    private var sawedFor: Turn? = null
    private var playerKnown = Knowledge()
    private var dealerKnown = Knowledge()
    private val logLines = mutableListOf<LogLine>()

    /** 当前玩法模式 */
    var mode: GameMode = GameMode.DUEL
        private set

    /** 遥控器：反转一次行动顺序（使用者会再拿到一次行动权） */
    private var orderFlipped = false

    /** 无尽生存：已熬过的补货轮数 */
    private var wavesSurvived = 0

    /** 绝命一发：每重新装填一次追加的实弹数（每局重置） */
    private var suddenExtraLive = 0

    /** 最近一局/整场的胜者（无尽生存没有比分，UI 靠它判断生存成功或失败） */
    private var lastWinner: Turn? = null

    /** 庄家本回合已经用过的道具，避免同一件道具被反复使用 */
    private val dealerUsedThisTurn = mutableSetOf<ItemType>()

    /** 切换玩法（需在开局前调用） */
    fun setMode(newMode: GameMode) {
        mode = newMode
    }

    // ------------------------------------------------------------------ 快照

    fun snapshot(): GameState =
        GameState(
            phase = phase,
            mode = mode,
            roundIndex = roundIndex,
            winsPlayer = winsPlayer,
            winsDealer = winsDealer,
            player = player,
            dealer = dealer,
            chamber = chamber.toList(),
            totalLive = totalLive,
            totalBlank = totalBlank,
            turn = turn,
            sawedFor = sawedFor,
            playerKnown = playerKnown,
            dealerKnown = dealerKnown,
            wavesSurvived = wavesSurvived,
            lastWinner = lastWinner,
            log = logLines.toList(),
        )

    // ------------------------------------------------------------------ 公共动作

    /** 开始整场对决（重置比分与日志） */
    fun startMatch() {
        winsPlayer = 0
        winsDealer = 0
        roundIndex = 0
        wavesSurvived = 0
        suddenExtraLive = 0
        lastWinner = null
        orderFlipped = false
        dealerUsedThisTurn.clear()
        logLines.clear()
        when (mode) {
            GameMode.DUEL ->
                addLog("庄家把一枚枚霰弹压进弹仓，抬眼盯着你：「规则很简单 —— 活着走出去的那个，才算赢。」", LogKind.DEALER_TALK)
            GameMode.VERSUS ->
                addLog("庄家把两支烟推过来：「两个人，一台头显。轮到你的时候，把机器递过去。」", LogKind.DEALER_TALK)
            GameMode.ENDLESS ->
                addLog("弹仓没有尽头 —— 打空了就补货，补货时老板总会塞给你一点「小礼物」。活下来才算赢。", LogKind.DEALER_TALK)
            GameMode.CHAOS ->
                addLog("庄家把四件道具哗啦倒在桌上：「今天不讲规矩了 —— 谁先倒下谁请客。」", LogKind.DEALER_TALK)
            GameMode.SUDDEN ->
                addLog("庄家只压进一发实弹，把枪推过桌面：「听好 —— 打完这一枪，枪就归对方。空包也一样。」", LogKind.DEALER_TALK)
        }
        startRound()
    }

    /** 进入下一局；整场结束后再次调用等于重新开始 */
    fun nextRound(): Boolean =
        when (phase) {
            Phase.ROUND_OVER -> {
                roundIndex += 1
                startRound()
                true
            }
            Phase.MATCH_OVER -> {
                startMatch()
                true
            }
            else -> false
        }

    /** 玩家开枪：atSelf = true 对准自己，false 对准庄家 */
    fun playerShoot(atSelf: Boolean): List<LogLine> = shoot(Turn.PLAYER, atSelf)

    /** 玩家使用道具栏中第 index 件道具 */
    fun playerUseItem(index: Int): List<LogLine> = useItem(Turn.PLAYER, index)

    /**
     * 指定一方开枪（双人同机模式下，第二位玩家由真人操作，因此需要按 shooter 区分）。
     */
    fun shoot(shooter: Turn, atSelf: Boolean): List<LogLine> {
        val expected = if (shooter == Turn.PLAYER) Phase.PLAYER_TURN else Phase.DEALER_TURN
        if (phase != expected) return emptyList()
        if (turn != null && turn != shooter) return emptyList()
        return record { executeShot(shooter, atSelf) }
    }

    /** 指定一方使用道具栏中第 index 件道具 */
    fun useItem(shooter: Turn, index: Int): List<LogLine> {
        val expected = if (shooter == Turn.PLAYER) Phase.PLAYER_TURN else Phase.DEALER_TURN
        if (phase != expected) return emptyList()
        if (turn != null && turn != shooter) return emptyList()
        val item = sideOf(shooter).items.getOrNull(index) ?: return emptyList()
        return record { applyItem(shooter, item) }
    }

    /**
     * 执行庄家的整个回合：连续使用道具、开枪，直到行动权回到玩家或本局结束。
     * 返回本回合产生的全部日志行（由 UI 按节奏逐条展示）。
     */
    fun dealerTurn(): List<LogLine> {
        if (phase != Phase.DEALER_TURN) return emptyList()
        return record {
            var guard = 0
            while (phase == Phase.DEALER_TURN && guard++ < 64) {
                when (val action = DealerAI.decide(snapshot(), rng, dealerUsedThisTurn)) {
                    is DealerAction.UseItem -> {
                        dealerUsedThisTurn += action.item
                        applyItem(Turn.DEALER, action.item)
                    }
                    is DealerAction.Shoot -> executeShot(Turn.DEALER, action.atSelf)
                    DealerAction.Wait -> break
                }
            }
        }
    }

    /**
     * 庄家的单个动作（供 UI 一步步播放，保证血量/道具/日志与动画同步）。
     */
    fun dealerStep(): List<LogLine> {
        if (phase != Phase.DEALER_TURN) return emptyList()
        return record {
            val action = DealerAI.decide(snapshot(), rng, dealerUsedThisTurn)
            when (action) {
                is DealerAction.UseItem -> {
                    dealerUsedThisTurn += action.item
                    applyItem(Turn.DEALER, action.item)
                }
                is DealerAction.Shoot -> executeShot(Turn.DEALER, action.atSelf)
                DealerAction.Wait -> Unit
            }
        }
    }

    // ------------------------------------------------------------------ 回合流程

    private fun startRound() {
        val cfg = Rules.configFor(mode, roundIndex)
        player = Side(hp = cfg.maxHp, maxHp = cfg.maxHp)
        dealer = Side(hp = cfg.maxHp, maxHp = cfg.maxHp)
        sawedFor = null
        orderFlipped = false
        suddenExtraLive = 0
        dealerUsedThisTurn.clear()
        addLog(
            when (mode) {
                GameMode.DUEL -> "—— 第 ${roundIndex + 1} 局 · 双方 ${cfg.maxHp} 点生命 · 三局两胜 ——"
                GameMode.VERSUS -> "—— 第 ${roundIndex + 1} 局 · 双方 ${cfg.maxHp} 点生命 · 双人对局 ——"
                GameMode.ENDLESS -> "—— 生存开始 · ${cfg.maxHp} 点生命 · 弹仓无限 ——"
                GameMode.CHAOS -> "—— 第 ${roundIndex + 1} 局 · 双方 ${cfg.maxHp} 点生命 · 满道具开局 ——"
                GameMode.SUDDEN -> "—— 第 ${roundIndex + 1} 局 · 双方 ${cfg.maxHp} 点生命 · 每枪必换手 ——"
            },
            LogKind.RESULT,
        )
        dealItems(Turn.PLAYER, cfg.itemsPerSide)
        dealItems(Turn.DEALER, cfg.itemsPerSide)
        loadChamber()
        turn = Turn.PLAYER
        phase = Phase.PLAYER_TURN
        addLog(
            if (mode == GameMode.VERSUS) "第 ${roundIndex + 1} 局开始，玩家 1 先手。"
            else "第 ${roundIndex + 1} 局开始，你先手。",
            LogKind.SYSTEM,
        )
    }

    /** 当前模式的道具池：经典对决不含联机专属的「遥控器」 */
    private fun itemPool(): List<ItemType> =
        if (mode == GameMode.DUEL) ItemType.entries.filter { it != ItemType.REMOTE } else ItemType.entries

    private fun dealItems(who: Turn, count: Int) {
        val pool = itemPool()
        val got = mutableListOf<ItemType>()
        repeat(count) { got += pool.random(rng) }
        if (who == Turn.PLAYER) {
            player = player.copy(items = (player.items + got).take(Rules.MAX_ITEMS))
            addLog("${nameOf(Turn.PLAYER)}拿到道具：${got.joinToString("、") { it.cn }}。", LogKind.GOOD, byPlayer = true)
        } else {
            dealer = dealer.copy(items = (dealer.items + got).take(Rules.MAX_ITEMS))
            addLog("${nameOf(Turn.DEALER)}拿到道具：${got.joinToString("、") { it.cn }}。", LogKind.SYSTEM)
        }
    }

    private fun loadChamber() {
        val cfg = Rules.configFor(mode, roundIndex)
        val liveCount = cfg.live + if (mode == GameMode.SUDDEN) suddenExtraLive else 0
        val shells = (MutableList(liveCount) { ShellType.LIVE } + MutableList(cfg.blank) { ShellType.BLANK }).toMutableList()
        shells.shuffle(rng)
        chamber.clear()
        chamber.addAll(shells)
        totalLive = liveCount
        totalBlank = cfg.blank
        playerKnown = Knowledge()
        dealerKnown = Knowledge()
        sawedFor = null
        addLog("${nameOf(Turn.DEALER)}装填了 $liveCount 发实弹、${cfg.blank} 发空包弹 —— 顺序只有装填者知道。", LogKind.SYSTEM)
    }

    private fun reloadIfEmpty() {
        if (chamber.isEmpty() && (phase == Phase.PLAYER_TURN || phase == Phase.DEALER_TURN)) {
            when {
                mode.isEndless -> {
                    wavesSurvived += 1
                    val bonus = Rules.configFor(mode, 0).itemsPerSide
                    addLog("弹仓见底 —— 第 $wavesSurvived 次补货，老板又塞给你们一人 $bonus 件「小礼物」。", LogKind.SYSTEM)
                    dealItems(Turn.PLAYER, bonus)
                    dealItems(Turn.DEALER, bonus)
                }
                mode == GameMode.SUDDEN -> {
                    suddenExtraLive = (suddenExtraLive + 1).coerceAtMost(Rules.SUDDEN_MAX_EXTRA_LIVE)
                    addLog("弹仓空了，庄家重新装填 —— 这一批多压进了 $suddenExtraLive 发实弹。", LogKind.SYSTEM)
                }
                else -> addLog("弹仓空了，${nameOf(Turn.DEALER)}重新装填。", LogKind.SYSTEM)
            }
            loadChamber()
        }
    }

    /** 行动权交接（若对方被手铐铐住则跳过一次） */
    private fun passTurn() {
        val current = turn ?: return
        if (orderFlipped) {
            // 遥控器生效：行动顺序反转，使用者再拿一次行动权
            orderFlipped = false
            addLog(
                "行动顺序被反转 —— 枪又回到${nameOf(current)}手里！",
                LogKind.GOOD,
                byPlayer = current == Turn.PLAYER,
            )
            return
        }
        val next = current.opponent()
        if (sideOf(next).cuffed) {
            setCuffed(next, false)
            addLog("${nameOf(next)}被手铐锁住，跳过了这个回合 —— 枪还握在${nameOf(current)}手里。", LogKind.SYSTEM)
        } else {
            sawedFor = null
            turn = next
            phase = if (next == Turn.PLAYER) Phase.PLAYER_TURN else Phase.DEALER_TURN
            if (next == Turn.DEALER) dealerUsedThisTurn.clear()
            addLog("—— 轮到${nameOf(next)} ——", LogKind.SYSTEM)
        }
    }

    private fun roundOver(winner: Turn) {
        turn = null
        sawedFor = null
        orderFlipped = false
        lastWinner = winner
        if (mode.isEndless) {
            phase = Phase.MATCH_OVER
            val survived = wavesSurvived
            if (winner == Turn.PLAYER) {
                addLog("你撑过了 $survived 次补货，庄家先倒下了 —— 生存成功。", LogKind.RESULT, byPlayer = true)
            } else {
                addLog("你在第 $survived 次补货后倒下了 —— 生存结束。", LogKind.RESULT)
            }
            return
        }
        val playerName = nameOf(Turn.PLAYER)
        val dealerName = nameOf(Turn.DEALER)
        if (winner == Turn.PLAYER) {
            winsPlayer += 1
            addLog("第 ${roundIndex + 1} 局结束 —— ${playerName}赢了这一局！", LogKind.RESULT, byPlayer = true)
        } else {
            winsDealer += 1
            addLog("第 ${roundIndex + 1} 局结束 —— ${dealerName}赢了这一局。", LogKind.RESULT)
        }
        if (winsPlayer >= Rules.ROUNDS_TO_WIN || winsDealer >= Rules.ROUNDS_TO_WIN) {
            phase = Phase.MATCH_OVER
            if (winsPlayer > winsDealer) {
                addLog(
                    if (mode == GameMode.VERSUS) "枪声停了 —— ${playerName}赢得了整场对局！"
                    else "枪声停了。你活着走出了这间屋子 —— 你赢得了整场对决！",
                    LogKind.RESULT,
                    byPlayer = true,
                )
            } else {
                addLog(
                    if (mode == GameMode.VERSUS) "灯亮了 —— ${dealerName}赢得了整场对局！"
                    else "灯灭了。庄家收起了枪 —— 你输掉了整场对决。",
                    LogKind.RESULT,
                )
            }
        } else {
            phase = Phase.ROUND_OVER
            addLog("当前比分：$playerName $winsPlayer : $winsDealer $dealerName。", LogKind.SYSTEM)
        }
    }

    // ------------------------------------------------------------------ 开枪

    private fun executeShot(shooter: Turn, atSelf: Boolean) {
        val shell = chamber.first()
        val isLive = shell == ShellType.LIVE
        val target = if (atSelf) shooter else shooter.opponent()
        val byPlayer = shooter == Turn.PLAYER
        val shooterName = nameOf(shooter)
        val sawed = sawedFor == shooter
        val damage = if (isLive) (if (sawed) 2 else 1) else 0

        chamber.removeAt(0)
        shiftKnowledgeAfterRemoval()

        val aimText =
            when {
                atSelf -> "把枪口对准自己"
                else -> "把枪口对准${nameOf(shooter.opponent())}"
            }

        if (isLive) {
            sawedFor = null
            damageSide(target, damage)
            val targetName = nameOf(target)
            val sawText = if (sawed) "（锯短的枪管造成了双倍伤害）" else ""
            addLog(
                "${shooterName}${aimText}扣下扳机 —— 砰！！是【实弹】，${targetName}失去了 $damage 点生命。$sawText",
                LogKind.SHOT,
                shot = ShotInfo(byPlayer = byPlayer, atSelf = atSelf, live = true, damage = damage),
                byPlayer = byPlayer,
            )
            if (hpOf(target) <= 0) {
                roundOver(target.opponent())
                return
            }
            passTurn()
        } else {
            addLog(
                "${shooterName}${aimText}扣下扳机 —— 咔哒，是【空包弹】。",
                LogKind.SHOT,
                shot = ShotInfo(byPlayer = byPlayer, atSelf = atSelf, live = false, damage = 0),
                byPlayer = byPlayer,
            )
            if (mode.forcesTurnSwap || !atSelf) passTurn()
        }
        reloadIfEmpty()
    }

    // ------------------------------------------------------------------ 道具

    /**
     * 使用道具。consume = false 表示这是通过肾上腺素偷来的道具：不在自己的背包里扣除。
     */
    private fun applyItem(user: Turn, item: ItemType, consume: Boolean = true) {
        val isPlayer = user == Turn.PLAYER
        val opp = user.opponent()
        val blocked = blockReason(user, item)
        if (blocked != null) {
            if (consume) {
                addLog(blocked, LogKind.SYSTEM)
            } else {
                addLog("偷来的【${item.cn}】没能派上用场：$blocked", LogKind.SYSTEM)
            }
            return
        }
        if (consume) removeItem(user, item)
        val kind = if (isPlayer) LogKind.PLAYER_ACTION else LogKind.DEALER_ACTION

        when (item) {
            ItemType.MAGNIFIER -> {
                val top = chamber.first()
                if (isPlayer) {
                    playerKnown = playerKnown.copy(top = top)
                    addLog("你举起放大镜凑近枪膛 —— 当前这发是【${top.cn}】。", kind, itemUsed = item, byPlayer = true)
                } else {
                    dealerKnown = dealerKnown.copy(top = top)
                    addLog("${nameOf(Turn.DEALER)}拿起放大镜，对着枪膛端详了片刻。", kind, itemUsed = item)
                }
            }

            ItemType.BEER -> {
                val ejected = chamber.removeAt(0)
                shiftKnowledgeAfterRemoval()
                if (isPlayer) {
                    addLog("你拉开啤酒罐，撬开弹仓退出了一发【${ejected.cn}】。", kind, itemUsed = item, byPlayer = true)
                } else {
                    addLog("${nameOf(Turn.DEALER)}喝干一罐啤酒，退出一发【${ejected.cn}】。", kind, itemUsed = item)
                }
                reloadIfEmpty()
            }

            ItemType.CIGARETTE -> {
                if (isPlayer) {
                    player = player.copy(hp = (player.hp + 1).coerceAtMost(player.maxHp))
                    addLog("你点了根烟，深深吸了一口 —— 恢复 1 点生命（${player.hp}/${player.maxHp}）。", kind, itemUsed = item, byPlayer = true)
                } else {
                    dealer = dealer.copy(hp = (dealer.hp + 1).coerceAtMost(dealer.maxHp))
                    addLog("${nameOf(Turn.DEALER)}点上一根烟，慢条斯理地吐了个烟圈 —— 恢复 1 点生命。", kind, itemUsed = item)
                }
            }

            ItemType.HANDSAW -> {
                sawedFor = user
                if (isPlayer) {
                    addLog("你抄起手锯，把枪管锯短了一截 —— 本回合下一发实弹将造成 2 点伤害。", kind, itemUsed = item, byPlayer = true)
                } else {
                    addLog("${nameOf(Turn.DEALER)}拿起手锯，把枪管锯短了一截 —— 本回合的下一发实弹将造成 2 点伤害。", kind, itemUsed = item)
                }
            }

            ItemType.HANDCUFFS -> {
                setCuffed(opp, true)
                if (isPlayer) {
                    addLog("${nameOf(user)}「咔哒」一声给${nameOf(opp)}扣上手铐 —— ${nameOf(opp)}将跳过下一个回合。", kind, itemUsed = item, byPlayer = true)
                } else {
                    addLog("${nameOf(user)}给${nameOf(opp)}扣上了手铐 —— ${nameOf(opp)}的下一个回合将被跳过。", kind, itemUsed = item)
                }
            }

            ItemType.INVERTER -> {
                val flipped = chamber[0].flip()
                chamber[0] = flipped
                playerKnown = playerKnown.copy(top = playerKnown.top?.flip())
                dealerKnown = dealerKnown.copy(top = dealerKnown.top?.flip())
                if (isPlayer) {
                    addLog("你拨动逆变器，一阵电流窜过枪膛 —— 当前这发变成了【${flipped.cn}】。", kind, itemUsed = item, byPlayer = true)
                } else {
                    addLog("${nameOf(Turn.DEALER)}拨动逆变器，枪膛里闪过一道蓝光 —— 当前这发变成了【${flipped.cn}】。", kind, itemUsed = item)
                }
            }

            ItemType.EXPIRED_MEDS -> {
                val heal = rng.nextBoolean()
                if (isPlayer) {
                    if (heal) {
                        player = player.copy(hp = (player.hp + 1).coerceAtMost(player.maxHp))
                        addLog("你吞下几片过期药……居然还有效，恢复了 1 点生命。", kind, itemUsed = item, byPlayer = true)
                    } else {
                        player = player.copy(hp = (player.hp - 1).coerceAtLeast(0))
                        addLog("你吞下几片过期药……胃里一阵翻江倒海，失去了 1 点生命。", LogKind.BAD, itemUsed = item, byPlayer = true)
                    }
                } else {
                    if (heal) {
                        dealer = dealer.copy(hp = (dealer.hp + 1).coerceAtMost(dealer.maxHp))
                        addLog("${nameOf(Turn.DEALER)}吞下几片过期药，脸色好了一些 —— 恢复了 1 点生命。", kind, itemUsed = item)
                    } else {
                        dealer = dealer.copy(hp = (dealer.hp - 1).coerceAtLeast(0))
                        addLog("${nameOf(Turn.DEALER)}吞下几片过期药，脸色发青 —— 失去了 1 点生命。", LogKind.BAD, itemUsed = item)
                    }
                }
                checkDeathFromItem(user)
            }

            ItemType.BURNER_PHONE -> {
                if (chamber.size >= 2) {
                    val second = chamber[1]
                    if (isPlayer) {
                        playerKnown = playerKnown.copy(second = second)
                        addLog("你拨通一次性电话，听筒里沙哑的声音说：从当前数起第 2 发是【${second.cn}】。", kind, itemUsed = item, byPlayer = true)
                    } else {
                        dealerKnown = dealerKnown.copy(second = second)
                        addLog("${nameOf(Turn.DEALER)}拨通一次性电话，听筒里传来几句低语。", kind, itemUsed = item)
                    }
                } else {
                    val top = chamber.first()
                    if (isPlayer) {
                        playerKnown = playerKnown.copy(top = top)
                        addLog("你拨通一次性电话，听筒里沙哑的声音说：当前这发是【${top.cn}】。", kind, itemUsed = item, byPlayer = true)
                    } else {
                        dealerKnown = dealerKnown.copy(top = top)
                        addLog("${nameOf(Turn.DEALER)}拨通一次性电话，听筒里传来几句低语。", kind, itemUsed = item)
                    }
                }
            }

            ItemType.ADRENALINE -> {
                val stolen = sideOf(opp).items.random(rng)
                removeItem(opp, stolen)
                if (isPlayer) {
                    addLog("${nameOf(user)}扎下一针肾上腺素，从${nameOf(opp)}手里抢过【${stolen.cn}】，立刻就用！", kind, itemUsed = item, byPlayer = true)
                } else {
                    addLog("${nameOf(user)}扎下一针肾上腺素，从${nameOf(opp)}手里抢走了【${stolen.cn}】！", kind, itemUsed = item)
                }
                if (stolen == ItemType.ADRENALINE) {
                    addLog("可惜也是一针肾上腺素 —— 来不及再用了。", LogKind.SYSTEM)
                } else {
                    applyItem(user, stolen, consume = false)
                }
            }
            ItemType.REMOTE -> {
                orderFlipped = true
                if (isPlayer) {
                    addLog("你按下遥控器，行动顺序被反转 —— 换手之后枪还在你手里！", kind, itemUsed = item, byPlayer = true)
                } else {
                    addLog("${nameOf(user)}按下遥控器，行动顺序被反转 —— 换手之后枪还在${nameOf(user)}手里。", kind, itemUsed = item)
                }
            }
        }
    }
    /** 道具无法使用的原因；null 表示可以使用 */
    private fun blockReason(user: Turn, item: ItemType): String? {
        val opp = user.opponent()
        return when (item) {
            ItemType.CIGARETTE ->
                if (sideOf(user).hp >= sideOf(user).maxHp) "${nameOf(user)}的生命值已满，香烟先留着吧。" else null
            ItemType.HANDCUFFS ->
                if (sideOf(opp).cuffed) "${nameOf(opp)}已经被手铐铐住了。" else null
            ItemType.ADRENALINE ->
                if (sideOf(opp).items.isEmpty()) "${nameOf(opp)}没有可以偷的道具。" else null
            ItemType.MAGNIFIER, ItemType.BEER, ItemType.INVERTER, ItemType.BURNER_PHONE ->
                if (chamber.isEmpty()) "弹仓是空的。" else null
            else -> null
        }
    }

    private fun checkDeathFromItem(user: Turn) {
        if (hpOf(user) <= 0 && (phase == Phase.PLAYER_TURN || phase == Phase.DEALER_TURN)) {
            addLog("${nameOf(user)}倒下了。", LogKind.RESULT)
            roundOver(user.opponent())
        }
    }

    // ------------------------------------------------------------------ 小工具

    private fun nameOf(t: Turn): String = when {
        mode == GameMode.VERSUS -> if (t == Turn.PLAYER) "玩家 1" else "玩家 2"
        t == Turn.PLAYER -> "你"
        else -> "庄家"
    }

    private fun sideOf(t: Turn): Side = if (t == Turn.PLAYER) player else dealer

    private fun hpOf(t: Turn): Int = sideOf(t).hp

    private fun damageSide(t: Turn, amount: Int) {
        if (t == Turn.PLAYER) {
            player = player.copy(hp = (player.hp - amount).coerceAtLeast(0))
        } else {
            dealer = dealer.copy(hp = (dealer.hp - amount).coerceAtLeast(0))
        }
    }

    private fun setCuffed(t: Turn, cuffed: Boolean) {
        if (t == Turn.PLAYER) {
            player = player.copy(cuffed = cuffed)
        } else {
            dealer = dealer.copy(cuffed = cuffed)
        }
    }

    private fun removeItem(who: Turn, item: ItemType) {
        if (who == Turn.PLAYER) {
            player = player.copy(items = player.items.toMutableList().also { it.remove(item) }.toList())
        } else {
            dealer = dealer.copy(items = dealer.items.toMutableList().also { it.remove(item) }.toList())
        }
    }

    /** 弹仓顶部的弹被消耗（击发或退出）后，双方的情报整体前移一位 */
    private fun shiftKnowledgeAfterRemoval() {
        playerKnown = Knowledge(top = playerKnown.second, second = null)
        dealerKnown = Knowledge(top = dealerKnown.second, second = null)
    }

    private inline fun record(block: () -> Unit): List<LogLine> {
        val start = logLines.size
        block()
        return if (logLines.size > start) logLines.subList(start, logLines.size).toList() else emptyList()
    }

    private fun addLog(
        text: String,
        kind: LogKind = LogKind.SYSTEM,
        shot: ShotInfo? = null,
        itemUsed: ItemType? = null,
        byPlayer: Boolean = false,
    ) {
        logLines += LogLine(text = text, kind = kind, shot = shot, itemUsed = itemUsed, byPlayer = byPlayer)
    }
}
