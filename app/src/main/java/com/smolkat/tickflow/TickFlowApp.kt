package com.smolkat.tickflow

import android.app.Application
import com.smolkat.tickflow.data.TimerEngine
import com.smolkat.tickflow.service.TimerService

class TickFlowApp : Application() {
    override fun onCreate() {
        super.onCreate()
        TimerService.ensureChannels(this)
        TimerEngine.init(this)
    }
}
