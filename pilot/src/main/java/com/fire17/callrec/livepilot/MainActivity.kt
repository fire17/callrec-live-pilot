package com.fire17.callrec.livepilot

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var status: TextView
    private lateinit var detail: TextView
    private val refresh = object : Runnable { override fun run() { render(); main.postDelayed(this, 300) } }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; layoutDirection = android.view.View.LAYOUT_DIRECTION_RTL
            setPadding(40, 48, 40, 36); setBackgroundColor(Color.rgb(248, 249, 253))
        }
        fun label(text: String, size: Float = 18f) = TextView(this).apply {
            this.text = text; textSize = size; setTextColor(Color.rgb(25, 33, 48)); setPadding(0, 12, 0, 12)
            page.addView(this)
        }
        fun button(text: String, action: () -> Unit) { page.addView(Button(this).apply { this.text = text; setOnClickListener { action() } }) }
        label("CallRec Pilot", 30f)
        label("0.1.0 · ניסוי קליטה בלבד", 17f)
        label("קליטת שמע חיה, ביוזמתך. לא מנהל שיחות ולא מחליף את החייגן. אין עדיין סוכן מחובר או תמלול חי.")
        status = label("מוכן לניסוי", 24f)
        detail = label("", 15f)
        button("התחל קליטת שמע מקומית") { startCapture() }
        button("עצור קליטה") { stopService(Intent(this, CaptureService::class.java)); PilotState.session.stop(PilotState.session.snapshot.sessionId); render() }
        button("בדיקת הדגמה — שמע מלאכותי") {
            val s = SyntheticDemo.run()
            detail.text = "הדגמה מלאכותית בלבד: ${s.phase}, שיא ${s.peak}. זו לא שיחה ולא ניתוח של סוכן."
            main.removeCallbacks(refresh)
        }
        button("נגישות לניסוי — הגדרה ידנית") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        label("לפני שינוי נגישות, קרא: זו הרשאה רגישה. הניסוי לא קורא תוכן חלונות, לא לוחץ ולא מחייג. ההרשאה עשויה לאפשר שיתוף מיקרופון בזמן שיחה; אינה מבטיחה שהצד השני יישמע.", 15f)
        label("חשוב: אל תפעיל במקביל את ההקלטה באפליקציית CallRec הקיימת. נבדוק שיחות רק בניסוי מתואם עם תמי, כשהמשתתפים יודעים.", 15f)
        label("הוכחות נפרדות", 22f)
        label("מיקרופון מקומי: נמדד כאן\nקול הצד השני: טרם אומת\nחיבור לסוכן: לא מחובר\nדיבור לסוכן/לצד השני: לא ממומש\nשליחה באינטרנט: חסומה — אין הרשאת אינטרנט", 16f)
        label("אין שמירת שמע לקובץ ואין שליחת שמע. המידע המוצג הוא עוצמת אות ומצב קליטה בלבד, לא זיהוי דיבור או זיהוי אדם.", 15f)
        val scroll = ScrollView(this).apply { addView(page) }
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(android.view.WindowInsets.Type.systemBars())
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            }
            insets
        }
        setContentView(scroll)
    }
    override fun onResume() { super.onResume(); main.removeCallbacks(refresh); main.post(refresh) }
    override fun onPause() { main.removeCallbacks(refresh); super.onPause() }
    private fun startCapture() {
        main.removeCallbacks(refresh); main.post(refresh)
        val permissions = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) permissions += Manifest.permission.POST_NOTIFICATIONS
        val missing = permissions.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), 1) else startServiceFromTap()
    }
    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code == 1) {
            val mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            val notifications = Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (mic && notifications) startServiceFromTap()
            else { val id = PilotState.session.begin(); PilotState.session.fail(id, if (!mic) "microphone_permission_denied" else "notification_permission_denied"); render() }
        }
    }
    private fun startServiceFromTap() {
        try { startForegroundService(Intent(this, CaptureService::class.java).setAction(CaptureService.START)) }
        catch (_: Exception) { val id = PilotState.session.begin(); PilotState.session.fail(id, "foreground_start_refused"); render() }
    }
    private fun render() {
        val s = PilotState.session.snapshot
        status.text = when (s.phase) {
            Phase.IDLE -> "מוכן לניסוי"
            Phase.CAPTURING -> "פותח מקור שמע"
            Phase.SIGNAL -> "יש אות שמע — לא הוכחה לשני הצדדים"
            Phase.NO_SIGNAL -> "אין אות כרגע — לא ידוע אם זו שתיקה"
            Phase.SILENCED -> "אנדרואיד משתיקה את הקליטה"
            Phase.ERROR -> "הקליטה נכשלה"
            Phase.STOPPED -> "הקליטה נעצרה"
        }
        detail.text = "מקור: ${if (s.source == 0) "טרם נבחר" else Src.he(s.source)}\nקצב: ${s.sampleRate} · מסגרות: ${s.frames} · שיא: ${s.peak}\nמצב השתקה: ${s.silenced ?: "לא ידוע"}\nאבחון: ${s.detail}"
    }
}
