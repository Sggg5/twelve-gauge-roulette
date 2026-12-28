package com.atian.gaugeroulette.platform

/** 调试构建专用的动作桥（仅注册在 HomeStage 存活期间，release 不挂接收器） */
object DebugBridge {
    @Volatile
    var handler: ((String) -> Unit)? = null

    fun dispatch(action: String) {
        handler?.invoke(action)
    }
}
