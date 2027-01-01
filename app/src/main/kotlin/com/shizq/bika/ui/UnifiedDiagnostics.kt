package com.shizq.bika.ui

import android.content.Context
import android.os.Build
import com.shizq.bika.BuildConfig
import java.util.Locale

/**
 * Privacy-safe diagnostics for GitHub issue reports. Deliberately contains
 * only build/device facts and the selected public route hosts — never tokens,
 * cookies, account names, history, downloads or browsing content.
 */
internal object UnifiedDiagnostics {
    fun build(context: Context): String = buildString {
        appendLine("三原色诊断信息")
        appendLine("应用版本：$SANYUANSE_VERSION")
        appendLine(
            "构建版本：versionCode ${BuildConfig.VERSION_CODE} / versionName ${BuildConfig.VERSION_NAME}" +
                "（${if (BuildConfig.DEBUG) "debug" else "release"}）",
        )
        appendLine("应用包名：${context.packageName}")
        appendLine("设备：${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("系统：Android ${Build.VERSION.RELEASE}（API ${Build.VERSION.SDK_INT}）")
        appendLine("ABI：${Build.SUPPORTED_ABIS.joinToString(", ")}")
        appendLine("语言：${Locale.getDefault().toLanguageTag()}")
        appendLine("JM 线路：${UnifiedRouting.selectedJmHost ?: "自动"}")
        append("Pixiv 节点：${UnifiedRouting.selectedPixivBase ?: "自动"}")
    }
}
