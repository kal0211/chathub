package com.workbuddy.chathub

import android.app.Application

class ChatHubApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ChatRepository.init(this)
    }
}
