package com.workbuddy.chathub

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

class ChatNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        ChatRepository.setListenerConnected(true)
        Log.d("ChatHub", "notification listener connected")
        if (ChatRepository.settings.value.guardEnabled) {
            try {
                GuardService.start(this)
            } catch (e: Exception) {
                Log.w("ChatHub", "guard start skipped: ${e.message}")
            }
        }
    }

    override fun onListenerDisconnected() {
        ChatRepository.setListenerConnected(false)
        super.onListenerDisconnected()
        Log.d("ChatHub", "notification listener disconnected")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        super.onNotificationPosted(sbn)
        try {
            ChatRepository.onNotificationPosted(sbn)
        } catch (e: Exception) {
            Log.e("ChatHub", "parse notification failed", e)
        }
    }
}
