package ai.nima.realestate

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.time.OffsetDateTime

class LocalActions(private val context: Context) {
    private val prefs = context.getSharedPreferences("nima_actions", Context.MODE_PRIVATE)
    fun notes(): JSONArray = JSONArray(prefs.getString("notes", "[]"))
    fun saveNote(text: String): JSONObject {
        require(text.isNotBlank() && text.length <= 20000) { "متن یادداشت خالی یا بیش از حد طولانی است." }
        val notes = notes()
        require(notes.length() < 500) { "ظرفیت یادداشت‌ها پر است." }
        notes.put(JSONObject().put("text", text).put("created_at", System.currentTimeMillis()))
        check(prefs.edit().putString("notes", notes.toString()).commit()) { "ذخیرهٔ یادداشت ناموفق بود." }
        return JSONObject().put("saved", true).put("text", text)
    }
    fun reminders(): JSONArray = JSONArray(prefs.getString("reminders", "[]"))
    fun schedule(title: String, at: String): JSONObject {
        val timestamp = OffsetDateTime.parse(at).toInstant().toEpochMilli()
        require(timestamp > System.currentTimeMillis()) { "زمان یادآوری باید در آینده باشد." }
        require(title.isNotBlank() && title.length <= 200) { "عنوان یادآوری معتبر نیست." }
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return JSONObject().put("scheduled", false).put("error", "اجازهٔ اعلان داده نشده است.")
        val reminders = reminders()
        require(reminders.length() < 200) { "ظرفیت یادآوری‌ها پر است." }
        val id = prefs.getInt("next_id", 100)
        val row = JSONObject().put("id", id).put("title", title).put("at", at).put("timestamp", timestamp)
        scheduleAlarm(context, row)
        reminders.put(row)
        if (!prefs.edit().putInt("next_id", id + 1).putString("reminders", reminders.toString()).commit()) {
            val alarm = context.getSystemService(AlarmManager::class.java)
            alarm.cancel(pending(context, row))
            error("ذخیرهٔ یادآوری ناموفق بود.")
        }
        return JSONObject().put("scheduled", true).put("title", title).put("at", at).put("timing", "approximate")
    }
    fun markDelivered(id: Int) {
        val remaining = JSONArray()
        val rows = reminders()
        for (i in 0 until rows.length()) if (rows.getJSONObject(i).getInt("id") != id) remaining.put(rows.getJSONObject(i))
        prefs.edit().putString("reminders", remaining.toString()).commit()
    }
    companion object {
        fun pending(context: Context, row: JSONObject): PendingIntent = PendingIntent.getBroadcast(context, row.getInt("id"), Intent(context, ReminderReceiver::class.java).putExtra("id", row.getInt("id")).putExtra("title", row.getString("title")), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        fun scheduleAlarm(context: Context, row: JSONObject) {
            context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, row.getLong("timestamp"), pending(context, row))
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val actions = LocalActions(context)
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val rows = actions.reminders()
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                if (row.getLong("timestamp") > System.currentTimeMillis()) runCatching { LocalActions.scheduleAlarm(context, row) }
                else deliver(context, row.getInt("id"), row.getString("title"))
            }
        } else {
            // Use the persisted reminder as authority, not arbitrary intent extras.
            val id = intent.getIntExtra("id", -1)
            val rows = actions.reminders()
            for (i in 0 until rows.length()) if (rows.getJSONObject(i).getInt("id") == id) deliver(context, id, rows.getJSONObject(i).getString("title"))
        }
    }
    private fun deliver(context: Context, id: Int, title: String) {
        val notifications = context.getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(NotificationChannel("nima_reminders", "یادآوری‌های نیما", NotificationManager.IMPORTANCE_HIGH))
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(context, id, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        notifications.notify(id, Notification.Builder(context, "nima_reminders").setSmallIcon(R.drawable.ic_notification).setContentTitle("نیما · یادآوری").setContentText(title).setStyle(Notification.BigTextStyle().bigText(title)).setContentIntent(open).setAutoCancel(true).build())
        LocalActions(context).markDelivered(id)
    }
}
