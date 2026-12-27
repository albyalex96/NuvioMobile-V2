package com.nuvio.app.features.tvremote

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import co.touchlab.kermit.Logger

/** The TV is detected with the app closed (settings -> TV remote): starts waiting for it. */
internal val PhoneTvRemoteUiState.shouldAutoDetect: Boolean
    get() = autoDetect && backgroundControls && pairedTv != null && connection != PhoneTvRemoteConnection.Revoked

/** Resumes the automatic TV detection after a reboot or an app update. */
class PhoneTvRemoteBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        TvRemoteBootstrap.initialize(context.applicationContext)
        val state = PhoneTvRemote.activeClient?.state?.value ?: return
        if (!state.shouldAutoDetect || PhoneTvRemoteService.isRunning) return
        Logger.withTag("PhoneTvRemote").i { "Waiting for the TV after ${intent.action}" }
        PhoneTvRemoteService.start(context.applicationContext)
    }
}
