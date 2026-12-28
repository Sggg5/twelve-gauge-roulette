package com.atian.gaugeroulette.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.atian.gaugeroulette.platform.DebugBridge

/** 仅 debug 变体合并的广播接收器，便于自动化验证：start / shoot_dealer / shoot_self / item:<i> / recenter */
class DebugActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        val action = intent?.getStringExtra("action") ?: return
        DebugBridge.dispatch(action)
    }
}
