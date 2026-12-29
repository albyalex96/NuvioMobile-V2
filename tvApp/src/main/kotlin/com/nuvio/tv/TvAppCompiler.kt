package com.nuvio.tv

import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.profileinstaller.ProfileInstaller
import co.touchlab.kermit.Logger

/**
 * After an install or an update Android runs the app without compiled code until its nightly
 * maintenance, which many TVs in standby rarely reach: on slow boxes everything stutters meanwhile.
 *
 * Up to Android 11 the system accepts the request to compile the app from the app itself, so it is
 * sent once per installed version, when the app leaves the screen. It uses the Baseline Profile
 * packaged in the APK. Newer systems may refuse it: nothing changes then, the maintenance does it.
 */
internal object TvAppCompiler {
    private val log = Logger.withTag("TvCompiler")
    private const val PREFERENCES_NAME = "nuvio_tv_compiler"
    private const val INSTALL_KEY = "install_time"
    private const val ATTEMPTS_KEY = "attempts"
    private const val DONE_KEY = "done"
    private const val MAX_ATTEMPTS = 3

    @Volatile
    private var running = false

    fun onAppHidden(context: Context) {
        if (running || Build.VERSION.SDK_INT !in Build.VERSION_CODES.N..Build.VERSION_CODES.R) return
        running = true
        val appContext = context.applicationContext
        Thread({
            try {
                compileOnce(appContext)
            } catch (error: Exception) {
                log.w(error) { "App compilation request failed" }
            } finally {
                running = false
            }
        }, "TvAppCompiler").start()
    }

    private fun compileOnce(context: Context) {
        val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
        val installTime = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        val sameInstall = preferences.getLong(INSTALL_KEY, 0L) == installTime
        val attempts = if (sameInstall) preferences.getInt(ATTEMPTS_KEY, 0) else 0
        if (sameInstall && (preferences.getBoolean(DONE_KEY, false) || attempts >= MAX_ATTEMPTS)) return
        preferences.edit()
            .putLong(INSTALL_KEY, installTime)
            .putInt(ATTEMPTS_KEY, attempts + 1)
            .putBoolean(DONE_KEY, false)
            .apply()

        // Makes sure the packaged profile is in place: it is what tells the system what to compile.
        ProfileInstaller.writeProfile(context)
        log.i { "App compilation requested (attempt ${attempts + 1})" }
        val start = SystemClock.elapsedRealtime()
        val process = ProcessBuilder(
            "cmd", "package", "compile", "-m", "speed-profile", "-f", context.packageName,
        ).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
        process.waitFor()
        val done = output.startsWith("Success")
        preferences.edit().putBoolean(DONE_KEY, done).apply()
        val seconds = (SystemClock.elapsedRealtime() - start) / 1_000L
        log.i { "App compilation ${if (done) "completed" else "refused"} in $seconds s: ${output.take(200)}" }
    }
}
