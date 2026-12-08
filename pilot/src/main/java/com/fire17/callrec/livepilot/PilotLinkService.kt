package com.fire17.callrec.livepilot

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/** NewLive's visible link-service pattern, isolated and owner-started only.
 * No microphone type, boot receiver, sticky restart or automatic capture. */
class PilotLinkService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action != START) {
            PilotLive.stop(); stopService(Intent(this, CaptureService::class.java)); PilotLink.stop()
            stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return START_NOT_STICKY
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            val generation = ListenerEvidence.begin(); ListenerEvidence.failed(generation)
            stopSelf(); return START_NOT_STICKY
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("pilot-link", "חיבור הסוכן — ניסוי", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 20, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 21, Intent(this, PilotLinkService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        val note = Notification.Builder(this, "pilot-link").setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("CallRec Live — חיבור הסוכן פעיל")
            .setContentText("חיבור בלבד, לא מקליט ולא משתף שמע. עצור בכל עת.")
            .setContentIntent(open).setOngoing(true)
            .addAction(Notification.Action.Builder(null, "עצור חיבור ושמע", stop).build()).build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(2, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(2, note)
        running = true
        PilotLink.start(this)
        return START_NOT_STICKY
    }
    override fun onDestroy() { running = false; PilotLive.stop(); stopService(Intent(this, CaptureService::class.java)); PilotLink.stop(); super.onDestroy() }
    companion object {
        private const val START = "pilot.LINK_START"
        private const val STOP = "pilot.LINK_STOP"
        @Volatile var running = false; private set
        fun startFromTap(ctx: Context): Boolean = try {
            ctx.startForegroundService(Intent(ctx, PilotLinkService::class.java).setAction(START)); true
        } catch (_: Exception) {
            val generation = ListenerEvidence.begin(); ListenerEvidence.failed(generation); false
        }
    }
}
