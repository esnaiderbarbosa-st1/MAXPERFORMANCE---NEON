package com.example.utils

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.example.MainActivity

/**
 * Helper para isencao de otimizacao de bateria em aparelhos com gestao agressiva
 * de segundo plano (ex.: Infinix/XOS), garantindo continuidade do GPS com tela apagada.
 */
object BatteryOptimizationHelper {

    private const val PREFS_NAME = "max_performance_prefs"
    const val KEY_BATTERY_OPT_PROMPT_HANDLED = "battery_opt_prompt_handled_v1"

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        return runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
            pm.isIgnoringBatteryOptimizations(context.packageName)
        }.getOrDefault(true)
    }

    fun hasHandledPromptBefore(context: Context): Boolean {
        return runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_BATTERY_OPT_PROMPT_HANDLED, false)
        }.getOrDefault(false)
    }

    fun markPromptHandled(context: Context) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_BATTERY_OPT_PROMPT_HANDLED, true)
                .apply()
        }
    }

    fun shouldShowBatteryOptimizationPrompt(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
        if (isIgnoringBatteryOptimizations(context)) return false
        return !hasHandledPromptBefore(context)
    }

    /**
     * Solicita isencao de otimizacao de bateria de forma defensiva:
     * 1. Marca navegacao externa intencional para nao conflitar com o Pulso Travado.
     * 2. Tenta ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS diretamente para o pacote.
     * 3. Em caso de bloqueio pela ROM, faz fallback seguro para ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS.
     */
    @SuppressLint("BatteryLife")
    fun requestIgnoreBatteryOptimizationsSafely(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
        MainActivity.markIntentionalExternalNavigation(60_000L)

        try {
            val directIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(directIntent)
            return true
        } catch (directError: Throwable) {
            CrashLog.record(directError, "BatteryOptimizationHelper.directIntent", context)
        }

        return try {
            val fallbackIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallbackIntent)
            true
        } catch (fallbackError: Throwable) {
            CrashLog.record(fallbackError, "BatteryOptimizationHelper.fallbackIntent", context)
            false
        }
    }
}
