package com.fire17.callrec.livepilot

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var status: TextView
    private lateinit var detail: TextView
    private lateinit var live: TextView
    private var wantLive = false
    private val refresh = object : Runnable { override fun run() { render(); main.postDelayed(this, 300) } }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; layoutDirection = android.view.View.LAYOUT_DIRECTION_RTL
            setPadding(40, 48, 40, 36); setBackgroundColor(Color.rgb(248, 249, 253))
        }
        fun label(text: String, size: Float = 18f) = TextView(this).apply {
            this.text = text; textSize = size; setTextColor(Color.rgb(25, 33, 48)); setPadding(0, 12, 0, 12); page.addView(this)
        }
        fun button(text: String, action: () -> Unit) { page.addView(Button(this).apply { this.text = text; setOnClickListener { action() } }) }
        label("CallRec Live", 30f)
        label("0.2.1 · ניסוי Live1.1", 17f)
        label("אותו מקור שמע מקומי, דרך חיבור New Live לסוכן חי. שיתוף שמע מתחיל רק אחרי חיבור הסוכן ואישור שלך. זו אינה אפליקציית חייגן.")
        status = label("מוכן לניסוי", 22f); detail = label("", 15f); live = label("", 15f)
        button("חבר את הסוכן שלי") { pairing() }
        button("התחל האזנה חיה ב-Live1.1") { confirmLive() }
        button("קליטת שמע מקומית בלבד") { wantLive = false; startCapture() }
        button("עצור קליטה ושיתוף") { PilotLive.stop(); stopService(Intent(this, CaptureService::class.java)); PilotState.session.stop(PilotState.session.snapshot.sessionId); render() }
        button("עצור את חיבור הסוכן") { PilotLive.stop(); stopService(Intent(this, CaptureService::class.java)); stopService(Intent(this, PilotLinkService::class.java)); PilotLink.stop(); render() }
        button("הדגמה מלאכותית — לא חיבור חי") {
            if (PilotLive.active || PilotState.session.snapshot.phase in setOf(Phase.CAPTURING, Phase.SIGNAL, Phase.NO_SIGNAL, Phase.SILENCED)) {
                detail.text = "עצור קליטה לפני הדגמה מלאכותית."
            } else {
                val s = SyntheticDemo.run(); detail.text = "הדגמה מלאכותית בלבד: ${s.phase}, שיא ${s.peak}. זו לא שיחה ולא ניתוח סוכן."
                main.removeCallbacks(refresh)
            }
        }
        button("נגישות לניסוי — הגדרה ידנית") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        button("שכח את חיבור הסוכן") {
            AlertDialog.Builder(this).setTitle("לשכוח את החיבור?").setMessage("האזנה חיה תיעצר ויידרש חיבור חדש.")
                .setNegativeButton("ביטול", null).setPositiveButton("שכח") { _, _ ->
                    PilotLive.stop(); stopService(Intent(this, CaptureService::class.java)); stopService(Intent(this, PilotLinkService::class.java)); PilotLink.stop(); Binding.forget(this); render()
                }.show()
        }
        label("קול הצד השני טרם אומת בניסוי בטלפון. פתיחת המיקרופון אינה הוכחה ששני הצדדים נשמעים. אל תפעיל הקלטה ב-CallRec הקיימת במקביל.", 15f)
        label("מצב האזנה: קול הסוכן אינו מושמע בטלפון. זו מדיניות השמעה, לא הוכחה שהמודל אינו מייצר אודיו. הזרקת קול לקו הטלפון או לוואטסאפ אינה ממומשת.", 15f)
        label("הנגישות אינה קוראת תוכן חלונות, אינה לוחצת ואינה מחייגת. אין שמירת שמע לקובץ. תוכן שמגיע מהשיחה אינו אישור לפעולות.", 15f)
        val media = PilotLive.attach(this)
        (media.parent as? ViewGroup)?.removeView(media)
        page.addView(media, LinearLayout.LayoutParams(1, 1))
        val scroll = ScrollView(this).apply { addView(page) }
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) { val b = insets.getInsets(android.view.WindowInsets.Type.systemBars()); v.setPadding(b.left, b.top, b.right, b.bottom) }
            insets
        }
        setContentView(scroll)
    }
    private fun startLinkFromTap(): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2); return false
        }
        return PilotLinkService.startFromTap(this)
    }
    private fun pairing() {
        if (!startLinkFromTap()) { render(); return }
        if (Binding.isBound(this)) {
            AlertDialog.Builder(this).setTitle("הסוכן שלך").setMessage("${Binding.genie(this)}\n${if (PilotLink.connected) "מחובר" else "ממתין לחיבור מהמחשב"}")
                .setPositiveButton("סגור", null).show(); return
        }
        Binding.freshCodeIfStale(this)
        val line = Binding.pairingLine(this)
        AlertDialog.Builder(this).setTitle("חיבור חד-פעמי לסוכן שלך").setMessage("שלח את השורה הזאת רק לסוכן שלך, לא בקבוצה פומבית. השורה זמנית וסודית.\n\n$line")
            .setNegativeButton("סגור", null).setPositiveButton("שתף עם הסוכן שלי") { _, _ ->
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, line), "שלח לסוכן שלך בלבד"))
            }.show()
    }
    private fun confirmLive() {
        if (!PilotLink.connected || !Binding.isBound(this)) { pairing(); return }
        AlertDialog.Builder(this).setTitle("לשתף את שמע השיחה עם Live1.1?")
            .setMessage("השמע שנקלט יישלח דרך WebRTC ל-Live1.1 של OpenAI, בחיבור New Live של הסוכן ${Binding.genie(this)}.\nאין הקלטה מקומית; ייתכן שהשירות/החשבון שומר תוכן לפי מדיניותו. משך השמירה לא אומת בניסוי הזה.\nהתחל רק שיחה שלך, כשהמשתתפים יודעים. עצירה מפסיקה את הקליטה ואת השיתוף. השמע של הסוכן מושתק בטלפון.")
            .setNegativeButton("ביטול", null).setPositiveButton("מאשר שיתוף והתחלה") { _, _ -> wantLive = true; startCapture() }.show()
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
        if (code == 2) {
            if (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) pairing()
            else { val generation = ListenerEvidence.begin(); ListenerEvidence.failed(generation); render() }
            return
        }
        if (code == 1) {
            val mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            val notifications = Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (mic && notifications) startServiceFromTap()
            else { val id = PilotState.session.begin(); PilotState.session.fail(id, if (!mic) "microphone_permission_denied" else "notification_permission_denied"); render() }
        }
    }
    private fun startServiceFromTap() {
        try { startForegroundService(Intent(this, CaptureService::class.java).setAction(if (wantLive) CaptureService.START_LIVE else CaptureService.START)) }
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
        detail.text = "מקור: ${if (s.source == 0) "טרם נבחר" else Src.he(s.source)}\nקצב: ${s.sampleRate} · מסגרות: ${s.frames} · שיא: ${s.peak}\nהשתקה: ${s.silenced ?: "לא ידוע"} · ${s.detail}"
        val l = ListenerEvidence.snapshot
        val phase = when (l.phase) { ListenerPhase.STOPPED -> "כבוי"; ListenerPhase.BINDING -> "נפתח"; ListenerPhase.LISTENING -> "מאזין לחיבור"; ListenerPhase.FAILED -> "נכשל" }
        live.text = "מאזין החיבור: $phase · נכנסו ${l.incoming} · אומתו ${l.authenticated}\nשירות חיבור גלוי: ${if (PilotLinkService.running) "פעיל" else "כבוי"} · ${l.lastEvent}\nGenie Link: ${if (PilotLink.connected) "מחובר" else "לא מחובר"}\n${PilotLive.status}\nמסגרות שנזרקו: ${PilotLive.dropped}\nאירועי השיחה (מידע בלבד):\n${PilotLive.conversation}"
    }
}
