package com.fire17.callrec.livepilot

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.os.IBinder

class CaptureService : Service() {
    private val capture = Capture(PilotState.session)
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action != START) { capture.stop(); stopSelf(); return START_NOT_STICKY }
        val mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val notifications = android.os.Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!mic || !notifications) {
            val id = PilotState.session.begin(); PilotState.session.fail(id, if (!mic) "microphone_permission_denied" else "notification_permission_denied")
            stopSelf(); return START_NOT_STICKY
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("capture", "ניסוי קליטת שמע", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 1, Intent(this, CaptureService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val note = Notification.Builder(this, "capture").setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("CallRec Pilot — קליטת שמע פעילה")
            .setContentText("מקומי בלבד · אין שליחת שמע לסוכן").setContentIntent(open)
            .setOngoing(true).addAction(Notification.Action.Builder(null, "עצור", stop).build()).build()
        startForeground(1, note)
        capture.start()
        return START_NOT_STICKY
    }
    override fun onDestroy() { capture.stop(); super.onDestroy() }
    companion object { const val START = "pilot.START"; const val STOP = "pilot.STOP" }
}
