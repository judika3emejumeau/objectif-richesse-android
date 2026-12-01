package com.objectifrichesse.app

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.datastore.preferences.core.first
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

private const val ACTION_RAPPEL = "com.objectifrichesse.app.ACTION_RAPPEL_QUOTIDIEN"
private const val ID_RAPPEL = 1001

object PlanificateurRappels {
    fun programmer(context: Context, heure: Int, minute: Int, sonUri: String?) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) return
        val maintenant = Calendar.getInstance()
        val prochain = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, heure); set(Calendar.MINUTE, minute); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); if (timeInMillis <= maintenant.timeInMillis) add(Calendar.DAY_OF_YEAR, 1) }
        val intent = Intent(context, RappelReceiver::class.java).apply { action = ACTION_RAPPEL; putExtra("heure", heure); putExtra("minute", minute); putExtra("son_rappel_uri", sonUri) }
        val operation = PendingIntent.getBroadcast(context, ID_RAPPEL, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, prochain.timeInMillis, operation)
    }
    fun annuler(context: Context) {
        val intent = Intent(context, RappelReceiver::class.java).apply { action = ACTION_RAPPEL }
        val operation = PendingIntent.getBroadcast(context, ID_RAPPEL, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE) ?: return
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(operation); operation.cancel()
    }
}

class RappelReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_RAPPEL) return
        afficherNotification(context, intent.getStringExtra("son_rappel_uri"))
        try { PlanificateurRappels.programmer(context, intent.getIntExtra("heure", 8), intent.getIntExtra("minute", 0), intent.getStringExtra("son_rappel_uri")) } catch (_: SecurityException) { }
    }
    private fun afficherNotification(context: Context, sonUri: String?) {
        val jour = Calendar.getInstance()
        val index = (jour.get(Calendar.DAY_OF_YEAR) + jour.get(Calendar.YEAR) * 366) % BibliothequeReflexions.toutes.size
        val reflexion = BibliothequeReflexions.toutes[index]
        val son = sonUri?.let(Uri::parse) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val hashSon = son?.toString()?.hashCode()?.toUInt()?.toString(16) ?: "defaut"
        val channelId = "ascension_rappel_$hashSon"
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val audio = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            val canal = NotificationChannel(channelId, "Rappels ASCENSION", NotificationManager.IMPORTANCE_HIGH)
            canal.description = "Son du rappel quotidien de discipline"; canal.setSound(son, audio); manager.createNotificationChannel(canal)
        }
        val details = reflexion.texte + "\n\n" + reflexion.type + " : " + reflexion.source + " — " + reflexion.auteur
        val notification = NotificationCompat.Builder(context, channelId).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("ASCENSION — rappel quotidien").setContentText(reflexion.texte).setStyle(NotificationCompat.BigTextStyle().bigText(details)).setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).build()
        try { NotificationManagerCompat.from(context).notify(ID_RAPPEL, notification) } catch (_: SecurityException) { }
    }
}

class ReprogrammationRappelsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { val prefs = context.dataStore.data.first(); if (prefs[NOTIFICATIONS_KEY] == true) PlanificateurRappels.programmer(context, prefs[HEURE_NOTIFICATION_KEY] ?: 8, prefs[MINUTE_NOTIFICATION_KEY] ?: 0, prefs[SON_RAPPEL_KEY]) }
            catch (_: Exception) { } finally { pending.finish() }
        }
    }
}