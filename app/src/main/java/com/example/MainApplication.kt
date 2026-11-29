package com.example

import android.app.Application
import android.os.Build
import android.util.Log
import com.example.utils.CrashLog
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainApplication : Application() {
    override fun onCreate() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                CrashLog.recordUncaught(thread, throwable, this)
            } catch (e: Exception) {
                Log.w("MainApplication", "Error writing crash log", e)
            } finally {
                defaultHandler?.uncaughtException(thread, throwable)
            }
        }
        super.onCreate()
        CrashLog.init(this)
        runCatching {
            com.example.services.telemetry.Telemetry.initialize(this)
        }
    }
}
