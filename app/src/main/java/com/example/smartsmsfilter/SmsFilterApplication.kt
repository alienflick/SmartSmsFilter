package com.example.smartsmsfilter

import android.app.Application
import com.example.smartsmsfilter.data.FilterPreferences
import com.example.smartsmsfilter.data.MlRepository
import com.example.smartsmsfilter.data.ThreadCache
import com.example.smartsmsfilter.notify.MessageNotifier

class SmsFilterApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        FilterPreferences.init(this)
        MlRepository.init(this)
        MessageNotifier.createChannels(this)
        ThreadCache.init(this)
    }
}
