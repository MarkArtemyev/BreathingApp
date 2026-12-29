package com.example.breathingapp

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import java.util.Calendar

/** Wall-clock reminder. Recalculate each occurrence across DST, time zone changes and reboot. */
class DailyReminder : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val journal = PracticeJournal(context)
        if (!journal.reminder) return
        schedule(context)
        if (intent.action != ACTION || !permitted(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(
            NotificationChannel(CHANNEL,"Напоминания о практике",NotificationManager.IMPORTANCE_DEFAULT))
        val launch = PendingIntent.getActivity(context, 23,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP), FLAGS)
        manager.notify(71,NotificationCompat.Builder(context,CHANNEL)
            .setSmallIcon(R.drawable.ic_breath).setContentTitle("Время для передышки")
            .setContentText("Открыть свою дыхательную практику").setAutoCancel(true)
            .setContentIntent(launch).build())
    }
    companion object {
        private const val CHANNEL = "daily-practice"
        private const val ACTION = "com.example.breathingapp.DAILY"
        private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        fun permitted(c: Context) = Build.VERSION.SDK_INT < 33 ||
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        fun schedule(context: Context) {
            val prefs = PracticeJournal(context)
            val alarm = context.getSystemService(AlarmManager::class.java)
            val target = PendingIntent.getBroadcast(context,24,Intent(context,DailyReminder::class.java).setAction(ACTION),FLAGS)
            if (!prefs.reminder) { alarm.cancel(target); return }
            val next = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY,prefs.minute/60)
                set(Calendar.MINUTE,prefs.minute%60)
                set(Calendar.SECOND,0)
                set(Calendar.MILLISECOND,0)
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR,1)
            }
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next.timeInMillis,target)
        }
    }
}
