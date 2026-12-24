package com.workbuddy.chathub

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            ChatRepository.init(context)
            if (ChatRepository.settings.value.guardEnabled) {
                try {
                    GuardService.start(context)
                } catch (e: Exception) {
                    Log.w("ChatHub", "boot guard start skipped: ${e.message}")
                }
            }
        }
    }
}
