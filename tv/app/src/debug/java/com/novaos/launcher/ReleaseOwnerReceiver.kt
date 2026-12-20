package com.novaos.launcher

import android.app.admin.DevicePolicyManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/** Debug builds only: gives up Device Owner without a factory reset, so the emulator can be reused. */
class ReleaseOwnerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        if (!dpm.isDeviceOwnerApp(context.packageName)) return
        dpm.clearPackagePersistentPreferredActivities(adminComponent(context), context.packageName)
        lockReset(context, linked = false)
        @Suppress("DEPRECATION") // for testing only, which is what this is
        dpm.clearDeviceOwnerApp(context.packageName)
        Log.i("NovaOS", "Device Owner released: " + !dpm.isDeviceOwnerApp(context.packageName))
    }
}
