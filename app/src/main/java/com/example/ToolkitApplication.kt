package com.example

import android.app.Application
import com.example.core.engine.RealPythonBridge

class ToolkitApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        RealPythonBridge.init(this)
    }
}
