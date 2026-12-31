package com.atian.gaugeroulette.game

/** 弹种：实弹 / 空包弹 */
enum class ShellType(val cn: String) {
    LIVE("实弹"),
    BLANK("空包弹");

    fun flip(): ShellType = if (this == LIVE) BLANK else LIVE
}

/** 九种道具 */
enum class ItemType(val cn: String, val desc: String) {
    MAGNIFIER("放大镜", "查看当前这发是实弹还是空包弹"),
    BEER("啤酒", "退出当前这发，不击发"),
    CIGARETTE("香烟", "恢复 1 点生命"),
    HANDSAW("手锯", "本回合下一发实弹造成 2 点伤害"),
    HANDCUFFS("手铐", "跳过对方的下一个回合"),
    INVERTER("逆变器", "把当前这发的弹种反转"),
    EXPIRED_MEDS("过期药", "五五开：恢复 1 点或失去 1 点生命"),
    BURNER_PHONE("一次性电话", "得知从当前数起第 2 发的弹种"),
    ADRENALINE("肾上腺素", "随机偷取对方一件道具并立即使用"),
    REMOTE("遥控器", "打乱行动顺序：你再拿一次行动权"),
}

/**
 * 玩法模式。
 * 原版《Buckshot Roulette》除单人对庄家外还有联机对战（最多 4 人、专属道具「干扰器 / 遥控器」），
 * 这里在 PICO 上做成五种可切换的本地玩法。
 */
enum class GameMode(val cn: String, val tagline: String, val desc: String) {
    DUEL("对决", "经典 · 单人对庄家", "三局两胜，先赢两局获胜。血量与弹仓逐局递增。"),
    VERSUS("双人同机", "本地 · 两人共用头显", "两位玩家轮流扣扳机，各自有生命与道具，三局两胜。"),
    ENDLESS("无尽生存", "生存 · 弹仓无限", "血量锁死不回补，弹仓打空就补货并补给道具，谁先倒下谁输。"),
    CHAOS("道具乱斗", "混乱 · 开局满道具", "双方开局各拿 4 件随机道具（含遥控器），弹仓更凶，三局两胜。"),
    SUDDEN("绝命一发", "压迫 · 每枪必换手", "空包弹也不再保留回合，每开一枪强制换手；弹仓打空后实弹逐次递增，三局两胜。");

    /** 该玩法是否由真人操作第二位玩家（双人同机） */
    val secondPlayerIsHuman: Boolean get() = this == VERSUS

    /** 该玩法是否为无限生存（没有单局结算） */
    val isEndless: Boolean get() = this == ENDLESS

    /** 该玩法是否每一枪都强制换手（空包弹也不保留回合） */
    val forcesTurnSwap: Boolean get() = this == SUDDEN
}

/** 对局双方 */
enum class Turn(val cn: String) {
    PLAYER("你"),
    DEALER("庄家");

    fun opponent(): Turn = if (this == PLAYER) DEALER else PLAYER
}

enum class Phase {
    /** 引擎尚未开局 */
    TITLE,
    PLAYER_TURN,
    DEALER_TURN,
    /** 一局结束，等待进入下一局 */
    ROUND_OVER,
    /** 整场对决结束 */
    MATCH_OVER,
}

/** 一方的公开状态 */
data class Side(
    val hp: Int,
    val maxHp: Int,
    val items: List<ItemType> = emptyList(),
    /** 被手铐铐住：下一个回合将被跳过 */
    val cuffed: Boolean = false,
)

/** 某一方掌握的弹仓情报 */
data class Knowledge(
    /** 当前第 1 发（0-based index 0） */
    val top: ShellType? = null,
    /** 从当前数起第 2 发（0-based index 1） */
    val second: ShellType? = null,
)

enum class LogKind {
    SYSTEM,
    PLAYER_ACTION,
    DEALER_ACTION,
    DEALER_TALK,
    SHOT,
    RESULT,
    GOOD,
    BAD,
}

/** 一次开枪的视觉/音效触发器信息 */
data class ShotInfo(
    val byPlayer: Boolean,
    val atSelf: Boolean,
    val live: Boolean,
    val damage: Int,
)

data class LogLine(
    val text: String,
    val kind: LogKind = LogKind.SYSTEM,
    val shot: ShotInfo? = null,
    val itemUsed: ItemType? = null,
    val byPlayer: Boolean = false,
)

/** 单局配置 */
data class RoundConfig(
    val maxHp: Int,
    val live: Int,
    val blank: Int,
    val itemsPerSide: Int,
)

object Rules {
    /** 第 1 / 2 / 3 局配置：生命、每次装填的实弹、空包弹、开局每人道具数 */
    val configs = listOf(
        RoundConfig(maxHp = 2, live = 2, blank = 2, itemsPerSide = 2),
        RoundConfig(maxHp = 4, live = 2, blank = 3, itemsPerSide = 3),
        RoundConfig(maxHp = 5, live = 3, blank = 3, itemsPerSide = 4),
    )

    /** 双人同机：双方都由真人操作，生命略高、道具更多 */
    val versusConfigs = listOf(
        RoundConfig(maxHp = 3, live = 2, blank = 2, itemsPerSide = 3),
        RoundConfig(maxHp = 4, live = 2, blank = 3, itemsPerSide = 3),
        RoundConfig(maxHp = 5, live = 3, blank = 3, itemsPerSide = 4),
    )

    /** 无尽生存：每轮固定 2 血、2+2 弹仓、补给 1 件道具 */
    val endlessConfig = RoundConfig(maxHp = 2, live = 2, blank = 2, itemsPerSide = 1)

    /** 道具乱斗：生命曲线同对决，但每人开局 4 件随机道具（含遥控器） */
    val chaosConfigs = listOf(
        RoundConfig(maxHp = 2, live = 2, blank = 2, itemsPerSide = 4),
        RoundConfig(maxHp = 4, live = 2, blank = 3, itemsPerSide = 4),
        RoundConfig(maxHp = 5, live = 3, blank = 3, itemsPerSide = 4),
    )

    /** 绝命一发：开局实弹极少，血量中等，每次重新装填都会再加一发实弹 */
    val suddenConfigs = listOf(
        RoundConfig(maxHp = 3, live = 1, blank = 3, itemsPerSide = 2),
        RoundConfig(maxHp = 3, live = 1, blank = 2, itemsPerSide = 2),
        RoundConfig(maxHp = 4, live = 2, blank = 3, itemsPerSide = 3),
    )

    /** 绝命一发：重新装填时实弹增量上限 */
    const val SUDDEN_MAX_EXTRA_LIVE = 3

    const val ROUNDS_TO_WIN = 2
    const val MAX_ITEMS = 8
    const val TOTAL_ROUNDS = 3

    fun config(roundIndex: Int): RoundConfig =
        configs[roundIndex.coerceIn(0, configs.lastIndex)]

    /** 按玩法与局数取规则配置 */
    fun configFor(mode: GameMode, roundIndex: Int): RoundConfig = when (mode) {
        GameMode.DUEL -> config(roundIndex)
        GameMode.VERSUS -> versusConfigs[roundIndex.coerceIn(0, versusConfigs.lastIndex)]
        GameMode.ENDLESS -> endlessConfig
        GameMode.CHAOS -> chaosConfigs[roundIndex.coerceIn(0, chaosConfigs.lastIndex)]
        GameMode.SUDDEN -> suddenConfigs[roundIndex.coerceIn(0, suddenConfigs.lastIndex)]
    }
}

/** 对局完整快照（不可变） */
data class GameState(
    val phase: Phase = Phase.TITLE,
    val mode: GameMode = GameMode.DUEL,
    val roundIndex: Int = 0,
    val winsPlayer: Int = 0,
    val winsDealer: Int = 0,
    val player: Side = Side(hp = 2, maxHp = 2),
    val dealer: Side = Side(hp = 2, maxHp = 2),
    /** 弹仓：index 0 为下一发将要击发的弹 */
    val chamber: List<ShellType> = emptyList(),
    val totalLive: Int = 0,
    val totalBlank: Int = 0,
    val turn: Turn? = null,
    /** 手锯生效方：其本回合下一发实弹造成 2 点伤害 */
    val sawedFor: Turn? = null,
    val playerKnown: Knowledge = Knowledge(),
    val dealerKnown: Knowledge = Knowledge(),
    /** 无尽生存：已熬过的补货轮数 */
    val wavesSurvived: Int = 0,
    /** 最近一局/整场的胜者（无尽生存没有比分，UI 靠它判断生存成功或失败） */
    val lastWinner: Turn? = null,
    val log: List<LogLine> = emptyList(),
) {
    val remaining: Int get() = chamber.size
    val remainingLive: Int get() = chamber.count { it == ShellType.LIVE }
    val remainingBlank: Int get() = chamber.count { it == ShellType.BLANK }
    val roundNumber: Int get() = roundIndex + 1

    /** 当前第 1 发是实弹的概率（用于显示提示与 AI 决策） */
    val liveProbability: Float
        get() {
            playerKnown.top?.let { return if (it == ShellType.LIVE) 1f else 0f }
            return if (chamber.isEmpty()) 0f else remainingLive.toFloat() / chamber.size
        }

    fun side(turn: Turn): Side = if (turn == Turn.PLAYER) player else dealer
}
